/*
 * Copyright (C) 2026 Brian Lantz
 *
 * This program is free software: you can redistribute it and/or modify it under
 * the terms of the GNU General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later
 * version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY
 * WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A
 * PARTICULAR PURPOSE. See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <https://www.gnu.org/licenses/>.
 */
package net.blantz.postermaker;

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
import net.blantz.appcommons.testing.DirectExecutorService;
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
    new PosterJobs(art, new PosterStore(dir), Pictures.safety(new PosterStore(dir), dir)).stop();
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

  @Test
  void aStripIsFourSmallPaintingsOneForEachFace() throws Exception {
    final PosterStore store = new PosterStore(dir);
    final PosterJobs jobs = new PosterJobs(art, store, new DirectExecutorService());
    final int[] colours = {0xC81E1E, 0x1EC81E, 0x1E1EC8, 0xC8C81E};
    for (int k = 0; k < 4; k++) {
      when(art.paint(Catalog.booth(2, "dog", 1, true, "Hi", Catalog.FACES.get(k)), PHOTO, 640, 640))
          .thenReturn(MontageTest.file(MontageTest.plain(640, 640, colours[k])));
    }
    jobs.submit(
        new Poster(Pictures.ID, "strip", "", "", "", 2, "dog", 1, true, 0, "Hi", Pictures.NOW),
        Catalog.style("strip").orElseThrow(),
        PHOTO);
    assertThat(jobs.get(Pictures.ID)).isEmpty();
    final java.awt.image.BufferedImage strip =
        Pictures.read(store.sheet(Pictures.ID).orElseThrow());
    assertThat(strip.getWidth()).isEqualTo(576);
    for (int k = 0; k < 4; k++) {
      assertThat(strip.getRGB(288, 32 + 256 + k * 544) & 0xFFFFFF).isEqualTo(colours[k]);
    }
    assertThat(PosterJobs.FRAME_SIDE).isEqualTo(640);
  }

  @Test
  void aSheetOfAgesIsThePhotoAndThreeOlderPaintings() throws Exception {
    final PosterStore store = new PosterStore(dir);
    final PosterJobs jobs = new PosterJobs(art, store, new DirectExecutorService());
    final byte[] photo = MontageTest.file(MontageTest.plain(300, 450, 0xC81E1E));
    final int[] colours = {0x1EC81E, 0x1E1EC8, 0xC8C81E};
    final int[] ages = {58, 77, 95};
    when(art.longSide()).thenReturn(1504);
    for (int k = 0; k < 3; k++) {
      when(art.paint(Catalog.aged(1, "cat", 2, ages[k], "Hi"), photo, 704, 1024))
          .thenReturn(MontageTest.file(MontageTest.plain(704, 1024, colours[k])));
    }
    jobs.submit(
        new Poster(Pictures.ID, "ages", "", "", "", 1, "cat", 2, false, 40, "Hi", Pictures.NOW),
        Catalog.style("ages").orElseThrow(),
        photo);
    assertThat(jobs.get(Pictures.ID)).isEmpty();
    final java.awt.image.BufferedImage sheet =
        Pictures.read(store.sheet(Pictures.ID).orElseThrow());
    assertThat(sheet.getWidth()).isEqualTo(1096);
    // The photo first, then the paintings in order of age.
    assertThat(sheet.getRGB(280, 400) & 0xFFFFFF).isEqualTo(0xC81E1E);
    assertThat(sheet.getRGB(816, 400) & 0xFFFFFF).isEqualTo(colours[0]);
    assertThat(sheet.getRGB(280, 1220) & 0xFFFFFF).isEqualTo(colours[1]);
    assertThat(sheet.getRGB(816, 1220) & 0xFFFFFF).isEqualTo(colours[2]);
    // Each has its line under it: "Now" is shorter than "About 58".
    assertThat(light(sheet, 24, 768)).isBetween(40, light(sheet, 560, 768) - 1);
    assertThat(light(sheet, 24, 1592)).isGreaterThan(light(sheet, 24, 768));
    assertThat(PosterJobs.PANEL_WIDTH).isEqualTo(704);
    assertThat(PosterJobs.PANEL_HEIGHT).isEqualTo(1024);
  }

  /** How many light pixels are in the room under a picture of a sheet of ages. */
  private static int light(final java.awt.image.BufferedImage sheet, final int x, final int y) {
    int count = 0;
    for (int dy = 0; dy < 56; dy++) {
      for (int dx = 0; dx < 512; dx++) {
        if ((sheet.getRGB(x + dx, y + dy) & 0xFF) > 0xA0) count++;
      }
    }
    return count;
  }

  @Test
  void aStripThatLosesAFrameFails() throws Exception {
    final PosterJobs jobs = new PosterJobs(art, new PosterStore(dir), new DirectExecutorService());
    when(art.paint(
            any(),
            any(),
            org.mockito.ArgumentMatchers.anyInt(),
            org.mockito.ArgumentMatchers.anyInt()))
        .thenThrow(new IOException("art error"));
    jobs.submit(
        new Poster(Pictures.ID, "strip", "", "", "", 1, "", 0, false, 0, "", Pictures.NOW),
        Catalog.style("strip").orElseThrow(),
        PHOTO);
    assertThat(jobs.get(Pictures.ID))
        .contains(new PosterJobs.Job(PosterJobs.Stage.FAILED, PosterJobs.FAILED));
  }

  @Test
  void postersArePaintedOnAThreadOfTheirOwn() throws Exception {
    final java.util.concurrent.CompletableFuture<String> painter =
        new java.util.concurrent.CompletableFuture<>();
    when(art.paint(any(), any(), anyBoolean()))
        .thenAnswer(
            call -> {
              painter.complete(Thread.currentThread().getName());
              return ART;
            });
    final PosterJobs jobs =
        new PosterJobs(art, new PosterStore(dir), Pictures.safety(new PosterStore(dir), dir));
    try {
      jobs.submit(Pictures.poster("T", "", ""), style, PHOTO);
      assertThat(painter.get(20, java.util.concurrent.TimeUnit.SECONDS))
          .isEqualTo("poster-painter");
    } finally {
      jobs.stop();
    }
  }

  // -- Checked pictures: a visitor's from outside (cluster-build#51) ------------------------------

  private final Safety safety = mock(Safety.class);

  private PosterJobs checking(
      final PosterStore store, final java.util.concurrent.ExecutorService worker) {
    return new PosterJobs(art, store, safety, worker);
  }

  @Test
  void aCheckedPhotoIsLookedAtBeforeAnythingIsPaintedAndTheResultBeforeItIsKept() throws Exception {
    final PosterStore store = new PosterStore(dir);
    when(art.paint(any(), any(), anyBoolean())).thenReturn(ART);
    final PosterJobs jobs = checking(store, new DirectExecutorService());
    jobs.submit(Pictures.poster("T", "", ""), style, PHOTO, true);
    final org.mockito.InOrder order = org.mockito.Mockito.inOrder(safety, art);
    order.verify(safety).photo(PHOTO);
    order.verify(art).paint(any(), any(), anyBoolean());
    order.verify(safety).result(ART);
    assertThat(store.find(Pictures.ID)).isPresent();
    assertThat(jobs.get(Pictures.ID)).isEmpty();
  }

  @Test
  void aRefusedPhotoIsNeverPainted() throws Exception {
    final PosterStore store = new PosterStore(dir);
    org.mockito.Mockito.doThrow(new Safety.Refused(Safety.PHOTO_REFUSED)).when(safety).photo(any());
    final PosterJobs jobs = checking(store, new DirectExecutorService());
    jobs.submit(Pictures.poster("T", "", ""), style, PHOTO, true);
    assertThat(jobs.get(Pictures.ID))
        .contains(new PosterJobs.Job(PosterJobs.Stage.FAILED, Safety.PHOTO_REFUSED));
    verify(art, org.mockito.Mockito.never()).paint(any(), any(), anyBoolean());
    assertThat(store.find(Pictures.ID)).isEmpty();
    // A refused one no longer counts as waiting.
    assertThat(jobs.waiting()).isZero();
  }

  @Test
  void aRefusedResultIsNotKept() throws Exception {
    final PosterStore store = new PosterStore(dir);
    when(art.paint(any(), any(), anyBoolean())).thenReturn(ART);
    org.mockito.Mockito.doThrow(new Safety.Refused(Safety.RESULT_REFUSED))
        .when(safety)
        .result(any());
    final PosterJobs jobs = checking(store, new DirectExecutorService());
    jobs.submit(Pictures.poster("T", "", ""), style, PHOTO, true);
    assertThat(jobs.get(Pictures.ID))
        .contains(new PosterJobs.Job(PosterJobs.Stage.FAILED, Safety.RESULT_REFUSED));
    assertThat(store.find(Pictures.ID)).isEmpty();
    assertThat(store.all()).isEmpty();
  }

  @Test
  void anUncheckedPictureIsNotLookedAtEvenWhereSafetyIs() throws Exception {
    final PosterStore store = new PosterStore(dir);
    when(art.paint(any(), any(), anyBoolean())).thenReturn(ART);
    final PosterJobs jobs = checking(store, new DirectExecutorService());
    jobs.submit(Pictures.poster("T", "", ""), style, PHOTO, false);
    jobs.submit(
        new Poster(SECOND, "action", "T", "", "", 1, "", 0, false, 0, "", Pictures.NOW),
        style,
        PHOTO);
    org.mockito.Mockito.verifyNoInteractions(safety);
    assertThat(store.all()).hasSize(2);
  }

  @Test
  void aCheckedEffectWaitsInLineAndOnlyItsPhotoIsLookedAt() throws Exception {
    final PosterStore store = new PosterStore(dir);
    final Held held = new Held();
    final PosterJobs jobs = checking(store, held);
    when(art.longSide()).thenReturn(40);
    final byte[] photo = Pictures.png(64, 48);
    final Style bw = Catalog.style("bw").orElseThrow();
    jobs.submit(Pictures.poster("T", "", ""), bw, photo, true);
    // A look can take a while: the request doesn't wait for it.
    assertThat(jobs.get(Pictures.ID)).contains(new PosterJobs.Job(PosterJobs.Stage.WAITING, null));
    org.mockito.Mockito.verifyNoInteractions(safety);
    held.runNext();
    verify(safety).photo(photo);
    verify(safety, org.mockito.Mockito.never()).result(any());
    assertThat(store.find(Pictures.ID)).isPresent();
    // Unchecked, the same kind is made before submit returns.
    jobs.submit(
        new Poster(SECOND, "bw", "T", "", "", 1, "", 0, false, 0, "", Pictures.NOW), bw, photo);
    assertThat(store.find(SECOND)).isPresent();
    // Asked to check where there is no safety, it is made as an unchecked one.
    final PosterJobs bare = new PosterJobs(art, new PosterStore(dir.resolve("bare")), held);
    bare.submit(Pictures.poster("T", "", ""), bw, photo, true);
    assertThat(bare.get(Pictures.ID)).isEmpty();
  }

  @Test
  void everyFrameOfACheckedStripAndEveryAgeIsLookedAt() throws Exception {
    final PosterStore store = new PosterStore(dir);
    final byte[] frame = Pictures.png(64, 64);
    when(art.paint(
            any(),
            any(),
            org.mockito.ArgumentMatchers.anyInt(),
            org.mockito.ArgumentMatchers.anyInt()))
        .thenReturn(frame);
    when(art.longSide()).thenReturn(64);
    final PosterJobs jobs = checking(store, new DirectExecutorService());
    final byte[] photo = Pictures.png(64, 48);
    jobs.submit(
        new Poster(Pictures.ID, "strip", "", "", "", 1, "", 0, false, 0, "", Pictures.NOW),
        Catalog.style("strip").orElseThrow(),
        photo,
        true);
    assertThat(store.find(Pictures.ID)).isPresent();
    verify(safety, org.mockito.Mockito.times(Catalog.FACES.size())).result(frame);
    jobs.submit(
        new Poster(SECOND, "ages", "", "", "", 1, "", 0, false, 30, "", Pictures.NOW),
        Catalog.style("ages").orElseThrow(),
        photo,
        true);
    assertThat(store.find(SECOND)).isPresent();
    verify(safety, org.mockito.Mockito.times(Catalog.FACES.size() + Catalog.later(30).size()))
        .result(frame);
    verify(safety, org.mockito.Mockito.times(2)).photo(photo);
  }
}
