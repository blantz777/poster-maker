package com.lantz.postermaker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PosterJobsTest {

  private static final String SECOND = "1f8fad5b-d9cb-469f-a165-70867728950e";
  private static final byte[] PHOTO = {7};
  private static final byte[] ART = Pictures.png(200, 300);

  @TempDir Path dir;

  private final ArtClient art = mock(ArtClient.class);
  private final Style style = Catalog.style("action").orElseThrow();

  /** Keeps what is submitted until told to run it. */
  private static final class Held extends DirectExecutorService {
    private final List<Runnable> tasks = new ArrayList<>();

    @Override
    public void execute(final Runnable command) {
      tasks.add(command);
    }

    void runNext() {
      tasks.remove(0).run();
    }
  }

  @Test
  void paintsLettersAndKeepsAPoster() throws Exception {
    final PosterStore store = new PosterStore(dir);
    final Held held = new Held();
    final PosterJobs jobs = new PosterJobs(art, store, held);
    final Poster poster =
        new Poster(
            Pictures.ID,
            "action",
            "The Title",
            "",
            "",
            2,
            "",
            0,
            false,
            0,
            "On a boat",
            Pictures.NOW);
    when(art.paint(any(), any(), anyBoolean())).thenReturn(ART);

    jobs.submit(poster, style, PHOTO);
    assertThat(jobs.get(Pictures.ID)).contains(new PosterJobs.Job(PosterJobs.Stage.WAITING, null));
    assertThat(jobs.waiting()).isEqualTo(1);
    assertThat(store.find(Pictures.ID)).isEmpty();

    held.runNext();
    verify(art).paint(Catalog.prompt(style, 2, false, "On a boat"), PHOTO, false);
    assertThat(jobs.get(Pictures.ID)).isEmpty();
    assertThat(jobs.waiting()).isZero();
    assertThat(store.find(Pictures.ID)).contains(poster);
    assertThat(store.art(Pictures.ID)).hasValue(ART);
    assertThat(store.sheet(Pictures.ID).orElseThrow()).isNotEqualTo(ART);
    assertThat(Pictures.read(store.sheet(Pictures.ID).orElseThrow()).getWidth()).isEqualTo(200);
  }

  @Test
  void countsWhoIsAhead() throws Exception {
    final Held held = new Held();
    final PosterJobs jobs = new PosterJobs(art, new PosterStore(dir), held);
    when(art.paint(any(), any(), anyBoolean())).thenThrow(new IOException("down"));
    jobs.submit(Pictures.poster("One", "", ""), style, PHOTO);
    jobs.submit(
        new Poster(SECOND, "action", "Two", "", "", 1, "", 0, false, 0, "", Pictures.NOW),
        style,
        PHOTO);
    jobs.submit(
        new Poster("third", "action", "Three", "", "", 1, "", 0, false, 0, "", Pictures.NOW),
        style,
        PHOTO);
    assertThat(jobs.waiting()).isEqualTo(3);
    assertThat(jobs.unfinished()).containsExactlyInAnyOrder(Pictures.ID, SECOND, "third");
    assertThat(jobs.ahead(SECOND)).isEqualTo(2);
    assertThat(jobs.ahead("unknown")).isZero();

    held.runNext();
    // The first failed: it no longer counts, and is not waiting itself.
    assertThat(jobs.get(Pictures.ID))
        .contains(new PosterJobs.Job(PosterJobs.Stage.FAILED, PosterJobs.FAILED));
    assertThat(jobs.waiting()).isEqualTo(2);
    assertThat(jobs.unfinished()).containsExactlyInAnyOrder(SECOND, "third");
    assertThat(jobs.ahead(SECOND)).isEqualTo(1);
    // Others still wait, but a poster that is not waiting has nobody ahead of it.
    assertThat(jobs.ahead(Pictures.ID)).isZero();
  }

  @Test
  void isPaintingWhileTheRouterWorks() throws Exception {
    final PosterJobs jobs = new PosterJobs(art, new PosterStore(dir), new DirectExecutorService());
    final List<PosterJobs.Job> seen = new ArrayList<>();
    when(art.paint(any(), any(), anyBoolean()))
        .thenAnswer(
            call -> {
              seen.add(jobs.get(Pictures.ID).orElseThrow());
              seen.add(
                  new PosterJobs.Job(
                      PosterJobs.Stage.DONE, String.valueOf(jobs.ahead(Pictures.ID))));
              return ART;
            });
    jobs.submit(Pictures.poster("T", "", ""), style, PHOTO);
    assertThat(seen)
        .containsExactly(
            new PosterJobs.Job(PosterJobs.Stage.PAINTING, null),
            new PosterJobs.Job(PosterJobs.Stage.DONE, "0"));
  }

  @Test
  void aFailureOfAnyKindIsSaidAndTheLineMovesOn() throws Exception {
    final PosterStore store = new PosterStore(dir);
    final PosterJobs jobs = new PosterJobs(art, store, new DirectExecutorService());
    when(art.paint(any(), any(), anyBoolean()))
        .thenThrow(new IllegalStateException("odd"))
        .thenReturn(new byte[] {1, 2})
        .thenThrow(new InterruptedException("stop"))
        .thenReturn(ART);
    final PosterJobs.Job failed = new PosterJobs.Job(PosterJobs.Stage.FAILED, PosterJobs.FAILED);

    jobs.submit(Pictures.poster("T", "", ""), style, PHOTO);
    assertThat(jobs.get(Pictures.ID)).contains(failed);
    // A picture that can't be read fails in the lettering.
    jobs.submit(Pictures.poster("T", "", ""), style, PHOTO);
    assertThat(jobs.get(Pictures.ID)).contains(failed);
    jobs.submit(Pictures.poster("T", "", ""), style, PHOTO);
    assertThat(jobs.get(Pictures.ID)).contains(failed);
    assertThat(Thread.interrupted()).isTrue();
    assertThat(store.all()).isEmpty();

    jobs.submit(Pictures.poster("T", "", ""), style, PHOTO);
    assertThat(jobs.get(Pictures.ID)).isEmpty();
    assertThat(store.all()).hasSize(1);
  }

  @Test
  void stoppingEndsTheWorker() {
    final ExecutorService worker = mock(ExecutorService.class);
    new PosterJobs(art, new PosterStore(dir), worker).stop();
    verify(worker).shutdownNow();
    // The real worker starts and stops too.
    new PosterJobs(art, new PosterStore(dir)).stop();
  }

  @Test
  void whatTheAppMakesItselfIsMadeAtOnceWithoutThePainter() throws Exception {
    final PosterStore store = new PosterStore(dir);
    final Held held = new Held();
    final PosterJobs jobs = new PosterJobs(art, store, held);
    when(art.longSide()).thenReturn(40);
    final byte[] photo = Pictures.png(80, 60);
    final Poster poster =
        new Poster(Pictures.ID, "bw", "", "", "", 0, "", 0, false, 0, "", Pictures.NOW);
    jobs.submit(poster, Catalog.style("bw").orElseThrow(), photo);
    // Nothing waits: it is kept already, made smaller, and the painter was never asked.
    assertThat(held.tasks).isEmpty();
    assertThat(jobs.get(Pictures.ID)).isEmpty();
    assertThat(store.find(Pictures.ID)).contains(poster);
    assertThat(Pictures.read(store.art(Pictures.ID).orElseThrow()).getWidth()).isEqualTo(40);
    verify(art, org.mockito.Mockito.never()).paint(any(), any(), anyBoolean());

    // A photo that can't be read fails like a painting does.
    jobs.submit(
        new Poster(SECOND, "puzzle", "", "", "", 0, "", 0, false, 0, "", Pictures.NOW),
        Catalog.style("puzzle").orElseThrow(),
        PHOTO);
    assertThat(jobs.get(SECOND))
        .contains(new PosterJobs.Job(PosterJobs.Stage.FAILED, PosterJobs.FAILED));
  }

  @Test
  void aPostcardIsPaintedWideAndAnAgeIsAskedFor() throws Exception {
    final PosterJobs jobs = new PosterJobs(art, new PosterStore(dir), new DirectExecutorService());
    when(art.paint(any(), any(), anyBoolean())).thenReturn(ART);
    final Style postcard = Catalog.style("postcard").orElseThrow();
    jobs.submit(
        new Poster(Pictures.ID, "postcard", "", "", "", 1, "dog", 2, true, 0, "Hi", Pictures.NOW),
        postcard,
        PHOTO);
    verify(art).paint(Catalog.prompt(postcard, 1, "dog", 2, true, "Hi", 0), PHOTO, true);
    final Style age = Catalog.style("age").orElseThrow();
    jobs.submit(
        new Poster(SECOND, "age", "", "", "", 1, "", 0, false, 85, "", Pictures.NOW), age, PHOTO);
    verify(art).paint(Catalog.prompt(age, 1, "", 0, false, "", 85), PHOTO, false);
    assertThat(Catalog.prompt(age, 1, "", 0, false, "", 85)).contains("about 85 years old");
  }
}
