package com.lantz.postermaker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;

class PosterControllerTest {

  private static final byte[] PHOTO = Pictures.png(8, 8);
  private static final byte[] ART = Pictures.png(200, 300);

  @TempDir Path dir;

  private final PosterJobs jobs = mock(PosterJobs.class);
  private PosterStore store;
  private PosterController controller;

  @BeforeEach
  void setUp() {
    store = new PosterStore(dir);
    controller =
        new PosterController(
            jobs,
            store,
            Pictures.props("http://x", dir.toString()),
            Clock.fixed(Pictures.NOW, ZoneOffset.UTC));
  }

  private static MockMultipartFile photo(final byte[] bytes) {
    return new MockMultipartFile("photo", "us.png", "image/png", bytes);
  }

  private ResponseEntity<Map<String, String>> make(
      final MockMultipartFile photo, final String style, final String title) throws Exception {
    return controller.make(photo, style, 2, null, title, " A tagline ", null, "On a\tboat");
  }

  private static void assertProblem(
      final ResponseEntity<Map<String, String>> res, final String say) {
    assertThat(res.getStatusCode().value()).isEqualTo(400);
    assertThat(res.getBody()).isEqualTo(Map.of("error", say));
  }

  private void keep(final String id, final String title) throws Exception {
    final Poster poster =
        new Poster(id, "action", title, "Tag", "Credit", 1, false, "", Pictures.NOW);
    store.save(poster, ART, Lettering.letter(ART, Catalog.style("action").orElseThrow(), poster));
  }

  @Test
  @SuppressWarnings("unchecked")
  void offersTheStylesAndLimits() {
    final Map<String, Object> choices = controller.choices();
    assertThat(choices).containsOnlyKeys("styles", "limits");
    assertThat((List<Object>) choices.get("styles"))
        .hasSize(10)
        .contains(Map.of("id", "western", "label", "Western", "emoji", "🤠"));
    assertThat(choices.get("limits"))
        .isEqualTo(
            Map.of("title", 60, "tagline", 120, "credit", 80, "about", 400, "photoBytes", 4096));
  }

  @Test
  void startsAPosterFromAPhotoAndWords() throws Exception {
    final ResponseEntity<Map<String, String>> res = make(photo(PHOTO), "western", "  My\nTitle ");
    assertThat(res.getStatusCode().value()).isEqualTo(202);
    final String id = res.getBody().get("id");
    assertThat(id).matches("[0-9a-f-]{36}");
    final ArgumentCaptor<Poster> poster = ArgumentCaptor.forClass(Poster.class);
    verify(jobs).submit(poster.capture(), eq(Catalog.style("western").orElseThrow()), eq(PHOTO));
    assertThat(poster.getValue())
        .isEqualTo(
            new Poster(
                id, "western", "My Title", "A tagline", "", 2, false, "On a boat", Pictures.NOW));
  }

  @Test
  void theRealClockStampsAPoster() throws Exception {
    final PosterController real =
        new PosterController(jobs, store, Pictures.props("http://x", dir.toString()));
    assertThat(
            real.make(photo(PHOTO), "action", 1, null, "T", null, null, null)
                .getStatusCode()
                .value())
        .isEqualTo(202);
    final ArgumentCaptor<Poster> poster = ArgumentCaptor.forClass(Poster.class);
    verify(jobs).submit(poster.capture(), any(), any());
    assertThat(poster.getValue().created()).isAfter(Pictures.NOW);
    assertThat(poster.getValue().tagline()).isEmpty();
    assertThat(poster.getValue().about()).isEmpty();
    assertThat(poster.getValue().hats()).isFalse();
  }

  @Test
  void longWordsAreCut() throws Exception {
    controller.make(
        photo(PHOTO),
        "action",
        5,
        true,
        "t".repeat(70),
        "g".repeat(130),
        "c".repeat(90),
        "a".repeat(410));
    final ArgumentCaptor<Poster> poster = ArgumentCaptor.forClass(Poster.class);
    verify(jobs).submit(poster.capture(), any(), any());
    assertThat(poster.getValue().title()).hasSize(60);
    assertThat(poster.getValue().tagline()).hasSize(120);
    assertThat(poster.getValue().credit()).hasSize(80);
    assertThat(poster.getValue().about()).hasSize(400);
  }

  @Test
  void saysWhatIsMissing() throws Exception {
    assertProblem(make(photo(PHOTO), "opera", "T"), "Please choose a kind of poster.");
    assertProblem(make(photo(PHOTO), null, "T"), "Please choose a kind of poster.");
    final String count = "Please say how many people are in the photo.";
    assertProblem(
        controller.make(photo(PHOTO), "action", null, null, "T", null, null, null), count);
    assertProblem(controller.make(photo(PHOTO), "action", 0, null, "T", null, null, null), count);
    assertProblem(controller.make(photo(PHOTO), "action", 6, null, "T", null, null, null), count);
    assertProblem(make(photo(PHOTO), "action", " "), "Please give the poster a title.");
    assertProblem(make(photo(PHOTO), "action", null), "Please give the poster a title.");
    assertProblem(make(null, "action", "T"), "Please choose a photo.");
    assertProblem(make(photo(new byte[0]), "action", "T"), "Please choose a photo.");
    assertProblem(
        make(photo(new byte[4097]), "action", "T"),
        "That photo is too large. Please use one under 0 MB.");
    assertProblem(
        make(
            photo("not a picture".getBytes(java.nio.charset.StandardCharsets.UTF_8)),
            "action",
            "T"),
        "That file isn't a photo this can read. Please use a JPEG or PNG.");
    verify(jobs, never()).submit(any(), any(), any());
  }

  @Test
  void aPhotoAtTheLimitIsTaken() throws Exception {
    final byte[] padded = new byte[4096];
    System.arraycopy(PHOTO, 0, padded, 0, PHOTO.length);
    assertThat(make(photo(padded), "action", "T").getStatusCode().value()).isEqualTo(202);
  }

  @Test
  void refusesWhenTheWallOrTheLineIsFull() throws Exception {
    when(jobs.waiting()).thenReturn(2L);
    assertProblem(
        make(photo(PHOTO), "action", "T"),
        "Too many posters are waiting to be painted. Please try again in a while.");
    when(jobs.waiting()).thenReturn(1L);
    assertThat(make(photo(PHOTO), "action", "T").getStatusCode().value()).isEqualTo(202);

    keep("1f8fad5b-d9cb-469f-a165-70867728950e", "One");
    keep("2f8fad5b-d9cb-469f-a165-70867728950e", "Two");
    assertThat(make(photo(PHOTO), "action", "T").getStatusCode().value()).isEqualTo(202);
    keep("3f8fad5b-d9cb-469f-a165-70867728950e", "Three");
    assertProblem(
        make(photo(PHOTO), "action", "T"),
        "The poster wall is full. Please delete a poster to make room.");
  }

  @Test
  void saysWhereAPosterIs() throws Exception {
    when(jobs.get("w")).thenReturn(Optional.of(new PosterJobs.Job(PosterJobs.Stage.WAITING, null)));
    when(jobs.ahead("w")).thenReturn(2L);
    assertThat(controller.poster("w").getBody())
        .containsExactly(
            Map.entry("id", "w"),
            Map.entry("stage", PosterJobs.Stage.WAITING),
            Map.entry("ahead", 2L));
    when(jobs.get("p"))
        .thenReturn(Optional.of(new PosterJobs.Job(PosterJobs.Stage.PAINTING, null)));
    assertThat(controller.poster("p").getBody())
        .containsExactly(Map.entry("id", "p"), Map.entry("stage", PosterJobs.Stage.PAINTING));
    when(jobs.get("f"))
        .thenReturn(Optional.of(new PosterJobs.Job(PosterJobs.Stage.FAILED, "Sorry.")));
    assertThat(controller.poster("f").getBody())
        .containsExactly(
            Map.entry("id", "f"),
            Map.entry("stage", PosterJobs.Stage.FAILED),
            Map.entry("error", "Sorry."));

    when(jobs.get(Pictures.ID)).thenReturn(Optional.empty());
    assertThat(controller.poster(Pictures.ID).getStatusCode().value()).isEqualTo(404);
    keep(Pictures.ID, "Kept");
    assertThat(controller.poster(Pictures.ID).getBody())
        .containsExactly(
            Map.entry("id", Pictures.ID),
            Map.entry("stage", PosterJobs.Stage.DONE),
            Map.entry("style", "action"),
            Map.entry("title", "Kept"),
            Map.entry("tagline", "Tag"),
            Map.entry("credit", "Credit"),
            Map.entry("created", "2026-12-13T12:00:00Z"));
  }

  @Test
  void listsThePostersAndServesTheirPictures() throws Exception {
    assertThat(controller.posters()).isEmpty();
    keep(Pictures.ID, "Kept");
    assertThat(controller.posters())
        .containsExactly(
            Map.of(
                "id", Pictures.ID,
                "style", "action",
                "title", "Kept",
                "tagline", "Tag",
                "credit", "Credit",
                "created", "2026-12-13T12:00:00Z"));
    final ResponseEntity<byte[]> image = controller.image(Pictures.ID);
    assertThat(image.getStatusCode().value()).isEqualTo(200);
    assertThat(image.getHeaders().getContentType()).hasToString("image/png");
    assertThat(image.getHeaders().getCacheControl()).isEqualTo("no-cache");
    assertThat(image.getBody()).isEqualTo(store.sheet(Pictures.ID).orElseThrow());
    assertThat(controller.image("nope").getStatusCode().value()).isEqualTo(404);
  }

  @Test
  void changesTheWordsOnTheSamePicture() throws Exception {
    keep(Pictures.ID, "Kept");
    final byte[] before = store.sheet(Pictures.ID).orElseThrow();
    final ResponseEntity<Map<String, Object>> res =
        controller.reword(
            Pictures.ID, new PosterController.Words(" New title ", null, "c".repeat(90)));
    assertThat(res.getStatusCode().value()).isEqualTo(200);
    assertThat(res.getBody())
        .containsEntry("title", "New title")
        .containsEntry("tagline", "")
        .containsEntry("credit", "c".repeat(80));
    assertThat(store.find(Pictures.ID).orElseThrow().title()).isEqualTo("New title");
    assertThat(store.art(Pictures.ID)).hasValue(ART);
    assertThat(store.sheet(Pictures.ID).orElseThrow()).isNotEqualTo(before);
    final ResponseEntity<Map<String, Object>> tagged =
        controller.reword(Pictures.ID, new PosterController.Words("T", "g".repeat(130), null));
    assertThat(tagged.getBody()).containsEntry("tagline", "g".repeat(120));
  }

  @Test
  void rewordingNeedsATitleAndAKeptPoster() throws Exception {
    final PosterController.Words words = new PosterController.Words("T", "", "");
    assertThat(controller.reword(Pictures.ID, words).getStatusCode().value()).isEqualTo(404);
    keep(Pictures.ID, "Kept");
    final ResponseEntity<Map<String, Object>> none =
        controller.reword(Pictures.ID, new PosterController.Words(" ", "x", "y"));
    assertThat(none.getStatusCode().value()).isEqualTo(400);
    assertThat(none.getBody()).isEqualTo(Map.of("error", "Please give the poster a title."));
    assertThat(store.find(Pictures.ID).orElseThrow().title()).isEqualTo("Kept");

    // Its painted picture gone, or its style no longer offered: nothing to letter on.
    java.nio.file.Files.delete(dir.resolve(Pictures.ID).resolve("art.png"));
    assertThat(controller.reword(Pictures.ID, words).getStatusCode().value()).isEqualTo(404);
    final String odd = "4f8fad5b-d9cb-469f-a165-70867728950e";
    store.save(new Poster(odd, "opera", "T", "", "", 1, false, "", Pictures.NOW), ART, ART);
    assertThat(controller.reword(odd, words).getStatusCode().value()).isEqualTo(404);
  }

  @Test
  void deletesAPoster() throws Exception {
    keep(Pictures.ID, "Kept");
    assertThat(controller.delete(Pictures.ID).getStatusCode().value()).isEqualTo(204);
    assertThat(store.all()).isEmpty();
    assertThat(controller.delete(Pictures.ID).getStatusCode().value()).isEqualTo(404);
  }
}
