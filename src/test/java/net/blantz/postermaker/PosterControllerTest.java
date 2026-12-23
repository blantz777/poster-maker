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
import static org.assertj.core.api.Assertions.tuple;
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
import java.util.concurrent.atomic.AtomicReference;
import net.blantz.appcommons.GuardedFetcher;
import net.blantz.appcommons.Makers;
import net.blantz.appcommons.SafetyCheck;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;

class PosterControllerTest {

  private static final byte[] PHOTO = Pictures.png(8, 8);
  private static final byte[] ART = Pictures.png(200, 300);

  private static final Makers.Visitor HOME = new Makers.Visitor("", "", true);
  private static final Makers.Visitor ANN =
      new Makers.Visitor("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "Ann", false);
  private static final Makers.Visitor BOB =
      new Makers.Visitor("bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", "Bob", false);

  @TempDir Path dir;
  @TempDir Path makersDir;

  private final PosterJobs jobs = mock(PosterJobs.class);
  private final GuardedFetcher fetcher = mock(GuardedFetcher.class);
  // The home network unless a test says otherwise: it may change anything.
  private final AtomicReference<Makers.Visitor> who = new AtomicReference<>(HOME);
  private final AtomicReference<String> from = new AtomicReference<>("203.0.113.7");
  private PosterStore store;
  private Makers makers;
  private PosterController controller;
  // What reads a visitor's words: fine with everything unless a test says otherwise.
  private final SafetyCheck reader = mock(SafetyCheck.class);
  private Safety safety;

  @BeforeEach
  void setUp() throws Exception {
    store = new PosterStore(dir);
    makers = new Makers(makersDir, 2, who::get);
    when(reader.words(any(String[].class)))
        .thenReturn(new SafetyCheck.Verdict(SafetyCheck.State.OK, List.of(), ""));
    safety = Pictures.safety(reader, store, makersDir.resolve("safety"));
    controller =
        new PosterController(
            jobs,
            store,
            Pictures.props("http://x", dir.toString()),
            makers,
            fetcher,
            Pictures.shelf(store, makers),
            Pictures.demo(),
            safety,
            Clock.fixed(Pictures.NOW, ZoneOffset.UTC),
            from::get);
  }

  private static MockMultipartFile photo(final byte[] bytes) {
    return new MockMultipartFile("photo", "us.png", "image/png", bytes);
  }

  private ResponseEntity<Map<String, String>> make(
      final MockMultipartFile photo, final String style, final String title) throws Exception {
    return controller.make(
        photo,
        null,
        style,
        null,
        2,
        null,
        null,
        null,
        title,
        " A tagline ",
        null,
        "On a\tboat",
        null);
  }

  private static void assertProblem(
      final ResponseEntity<Map<String, String>> res, final String say) {
    assertThat(res.getStatusCode().value()).isEqualTo(400);
    assertThat(res.getBody()).isEqualTo(Map.of("error", say));
  }

  private void keep(final String id, final String title) throws Exception {
    final Poster poster =
        new Poster(id, "action", title, "Tag", "Credit", 1, "", 0, false, 0, "", Pictures.NOW);
    store.save(poster, ART, Lettering.letter(ART, Catalog.style("action").orElseThrow(), poster));
  }

  @Test
  @SuppressWarnings("unchecked")
  void offersTheStylesAndLimits() {
    final Map<String, Object> choices = controller.choices();
    assertThat(choices).containsOnlyKeys("kinds", "styles", "limits");
    // A visitor from outside is also told how long what they make is kept.
    who.set(ANN);
    assertThat(controller.choices())
        .containsOnlyKeys("kinds", "styles", "limits", "keeping", "demo");
    assertThat(controller.choices().get("keeping")).isEqualTo(Map.of("hours", 24));
    assertThat(controller.choices().get("demo"))
        .isEqualTo(Map.of("open", true, "link", "../demo/posters/", "left", Integer.MAX_VALUE));
    assertThat(controller.proof()).containsOnlyKeys("challenge", "bits").containsEntry("bits", 0);
    who.set(HOME);
    assertThat((List<Object>) choices.get("kinds"))
        .hasSize(13)
        .startsWith(
            Map.of("id", "poster", "label", "Poster", "emoji", "🎬", "painted", true, "hint", ""))
        .contains(
            Map.of(
                "id",
                "negative",
                "label",
                "Negative",
                "emoji",
                "🎞️",
                "painted",
                false,
                "hint",
                "Made from the photo itself, at once: light and dark, and every colour,"
                    + " swapped."));
    assertThat((List<Object>) choices.get("styles"))
        .hasSize(10)
        .contains(Map.of("id", "western", "label", "Western", "emoji", "🤠"));
    assertThat(choices.get("limits"))
        .isEqualTo(
            Map.of(
                "title",
                60,
                "tagline",
                120,
                "credit",
                80,
                "about",
                400,
                "ageMin",
                5,
                "ageMax",
                100,
                "nowMax",
                85,
                "photoBytes",
                4096));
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
                id,
                "western",
                "My Title",
                "A tagline",
                "",
                2,
                "",
                0,
                false,
                0,
                "On a boat",
                Pictures.NOW));
  }

  @Test
  void theRealClockStampsAPoster() throws Exception {
    final PosterController real =
        new PosterController(
            jobs,
            store,
            Pictures.props("http://x", dir.toString()),
            makers,
            fetcher,
            Pictures.shelf(store, makers),
            Pictures.demo(),
            safety);
    assertThat(
            real.make(
                    photo(PHOTO),
                    null,
                    "action",
                    null,
                    1,
                    null,
                    null,
                    null,
                    "T",
                    null,
                    null,
                    null,
                    null)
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
        null,
        "action",
        null,
        5,
        null,
        null,
        true,
        "t".repeat(70),
        "g".repeat(130),
        "c".repeat(90),
        "a".repeat(410),
        null);
    final ArgumentCaptor<Poster> poster = ArgumentCaptor.forClass(Poster.class);
    verify(jobs).submit(poster.capture(), any(), any());
    assertThat(poster.getValue().title()).hasSize(60);
    assertThat(poster.getValue().tagline()).hasSize(120);
    assertThat(poster.getValue().credit()).hasSize(80);
    assertThat(poster.getValue().about()).hasSize(400);
  }

  @Test
  void saysWhatIsMissing() throws Exception {
    assertProblem(make(photo(PHOTO), "opera", "T"), "Please choose a kind of picture.");
    assertProblem(make(photo(PHOTO), null, "T"), "Please choose a kind of picture.");
    final String count = "Please say how many people are in the photo.";
    assertProblem(
        controller.make(
            photo(PHOTO),
            null,
            "action",
            null,
            null,
            null,
            null,
            null,
            "T",
            null,
            null,
            null,
            null),
        count);
    assertProblem(
        controller.make(
            photo(PHOTO), null, "action", null, -1, null, null, null, "T", null, null, null, null),
        count);
    assertProblem(
        controller.make(
            photo(PHOTO), null, "action", null, 6, null, null, null, "T", null, null, null, null),
        count);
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
  void takesAnimalsWithOrWithoutPeople() throws Exception {
    final ArgumentCaptor<Poster> poster = ArgumentCaptor.forClass(Poster.class);
    assertThat(
            controller
                .make(
                    photo(PHOTO),
                    null,
                    "action",
                    null,
                    1,
                    " dog ",
                    null,
                    null,
                    "T",
                    null,
                    null,
                    null,
                    null)
                .getStatusCode()
                .value())
        .isEqualTo(202);
    assertThat(
            controller
                .make(
                    photo(PHOTO),
                    null,
                    "action",
                    null,
                    0,
                    "cat",
                    2,
                    null,
                    "T",
                    null,
                    null,
                    null,
                    null)
                .getStatusCode()
                .value())
        .isEqualTo(202);
    controller.make(
        photo(PHOTO), null, "action", null, 0, "bird", 9, null, "T", null, null, null, null);
    controller.make(
        photo(PHOTO), null, "action", null, 0, "pet", 0, null, "T", null, null, null, null);
    // No animal: a count sent anyway means nothing.
    controller.make(
        photo(PHOTO), null, "action", null, 1, "", 2, null, "T", null, null, null, null);
    verify(jobs, org.mockito.Mockito.times(5)).submit(poster.capture(), any(), any());
    assertThat(poster.getAllValues())
        .extracting(Poster::people, Poster::pet, Poster::animals)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(1, "dog", 1),
            org.assertj.core.groups.Tuple.tuple(0, "cat", 2),
            org.assertj.core.groups.Tuple.tuple(0, "bird", 3),
            org.assertj.core.groups.Tuple.tuple(0, "pet", 1),
            org.assertj.core.groups.Tuple.tuple(1, "", 0));

    assertProblem(
        controller.make(
            photo(PHOTO), null, "action", null, 1, "dragon", 1, null, "T", null, null, null, null),
        "Please say what kind of animal is in the photo.");
    assertProblem(
        controller.make(
            photo(PHOTO), null, "action", null, 0, null, null, null, "T", null, null, null, null),
        "Please say who is in the photo: at least one person or an animal.");
    assertProblem(
        controller.make(
            photo(PHOTO), null, "action", null, -1, "dog", 1, null, "T", null, null, null, null),
        "Please say how many people are in the photo.");
  }

  @Test
  void aPhotoThatDeclaresTooManyPixelsIsRefusedBeforeItIsDecoded() throws Exception {
    final PosterController strict =
        new PosterController(
            jobs,
            store,
            new PosterMakerProperties(
                "http://x", 5, 320, 480, dir.toString(), 3, 2, 1, 3, 1 << 20, 2_000_000),
            makers,
            fetcher,
            Pictures.shelf(store, makers),
            Pictures.demo(),
            safety);
    // 2,001,000 pixels in a file of a few kilobytes.
    final ResponseEntity<Map<String, String>> big =
        strict.make(
            photo(Pictures.png(2001, 1000)),
            null,
            "action",
            null,
            1,
            null,
            null,
            null,
            "T",
            null,
            null,
            null,
            null);
    assertProblem(big, "That photo has too many pixels. Please use one under 2 megapixels.");
    verify(jobs, never()).submit(any(), any(), any());
    // Exactly the limit is taken.
    assertThat(
            strict
                .make(
                    photo(Pictures.png(2000, 1000)),
                    null,
                    "action",
                    null,
                    1,
                    null,
                    null,
                    null,
                    "T",
                    null,
                    null,
                    null,
                    null)
                .getStatusCode()
                .value())
        .isEqualTo(202);
  }

  @Test
  void aVisitorWithoutAKeyMakesNothingUnlessFromTheHomeNetwork() throws Exception {
    who.set(new Makers.Visitor("", "Nobody", false));
    assertProblem(
        make(photo(PHOTO), "action", "T"),
        "This browser didn't say who it is. Please reload the page and try again.");
    verify(jobs, never()).submit(any(), any(), any());
    who.set(HOME);
    assertThat(make(photo(PHOTO), "action", "T").getStatusCode().value()).isEqualTo(202);
  }

  @Test
  void oneAddressStartsOnlySoManyAnHourWhateverKeysItSends() throws Exception {
    final AtomicReference<java.time.Instant> now = new AtomicReference<>(Pictures.NOW);
    final Clock ticking = mock(Clock.class);
    when(ticking.instant()).thenAnswer(i -> now.get());
    when(ticking.millis()).thenAnswer(i -> now.get().toEpochMilli());
    final PosterController limited =
        new PosterController(
            jobs,
            store,
            Pictures.props("http://x", dir.toString()),
            makers,
            fetcher,
            Pictures.shelf(store, makers),
            Pictures.demo(),
            safety,
            ticking,
            from::get);
    final String tooMany =
        "That's a lot of pictures from one place. Please try again in an hour or so.";
    who.set(ANN);
    // A poster refused for another reason is not counted.
    assertProblem(start(limited, " "), "Please give the poster a title.");
    for (int i = 0; i < 3; i++) {
      assertThat(start(limited, "T").getStatusCode().value()).isEqualTo(202);
    }
    assertProblem(start(limited, "T"), tooMany);
    // Another key from the same address is the same address.
    who.set(BOB);
    assertProblem(start(limited, "T"), tooMany);
    // Another address has its own count, and the home network has none.
    from.set("198.51.100.9");
    assertThat(start(limited, "T").getStatusCode().value()).isEqualTo(202);
    from.set("203.0.113.7");
    who.set(HOME);
    assertThat(start(limited, "T").getStatusCode().value()).isEqualTo(202);
    // An hour on, the address may again.
    who.set(BOB);
    now.set(Pictures.NOW.plusSeconds(3601));
    assertThat(start(limited, "T").getStatusCode().value()).isEqualTo(202);
    // Five from outside, checked; one from home, not.
    verify(jobs, org.mockito.Mockito.times(5)).submit(any(), any(), any(), eq(true));
    verify(jobs, org.mockito.Mockito.times(1)).submit(any(), any(), any());
  }

  private ResponseEntity<Map<String, String>> start(final PosterController with, final String title)
      throws Exception {
    return with.make(
        photo(PHOTO), null, "action", null, 1, null, null, null, title, null, null, null, null);
  }

  @Test
  void theAddressIsTheOneTheProxySawAndNoneOutsideARequest() {
    assertThat(PosterController.caller()).isEmpty();
    final org.springframework.mock.web.MockHttpServletRequest request =
        new org.springframework.mock.web.MockHttpServletRequest();
    request.addHeader("X-Forwarded-For", "10.9.9.9, 203.0.113.7");
    org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
        new org.springframework.web.context.request.ServletRequestAttributes(request));
    try {
      assertThat(PosterController.caller()).isEqualTo("203.0.113.7");
    } finally {
      org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
    }
  }

  @Test
  void theLimitIsSaidInMegabytes() throws Exception {
    final PosterController roomy =
        new PosterController(
            jobs,
            store,
            new PosterMakerProperties(
                "http://x", 5, 320, 480, dir.toString(), 3, 2, 1, 3, 3 << 20, 1_000_000),
            makers,
            fetcher,
            Pictures.shelf(store, makers),
            Pictures.demo(),
            safety);
    assertProblem(
        roomy.make(
            photo(new byte[(3 << 20) + 1]),
            null,
            "action",
            null,
            1,
            null,
            null,
            null,
            "T",
            null,
            null,
            null,
            null),
        "That photo is too large. Please use one under 3 MB.");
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
        "The poster wall is full. Please try again another day.");
  }

  @Test
  void aMakerHasOnlySoManyInLineAndKeepsOnlySoMany() throws Exception {
    final String first = "1f8fad5b-d9cb-469f-a165-70867728950e";
    final String second = "2f8fad5b-d9cb-469f-a165-70867728950e";
    final String bobs = "3f8fad5b-d9cb-469f-a165-70867728950e";
    who.set(ANN);
    makers.claim(first);
    // One of Ann's is still being painted: she waits (the limit here is one), Bob does not.
    when(jobs.unfinished()).thenReturn(List.of(first));
    assertProblem(
        make(photo(PHOTO), "action", "T"),
        "Your posters are still being painted. Please wait for one to finish.");
    who.set(BOB);
    assertThat(make(photo(PHOTO), "action", "T").getStatusCode().value()).isEqualTo(202);
    // Nor does the home network, even for a poster of its own key.
    who.set(new Makers.Visitor(ANN.key(), "Ann", true));
    assertThat(make(photo(PHOTO), "action", "T").getStatusCode().value()).isEqualTo(202);

    // Ann keeps two: with two kept, her third drops her oldest, and never Bob's.
    when(jobs.unfinished()).thenReturn(List.of());
    who.set(ANN);
    store.save(
        new Poster(first, "action", "Old", "", "", 1, "", 0, false, 0, "", Pictures.NOW), ART, ART);
    store.save(
        new Poster(
            second, "action", "New", "", "", 1, "", 0, false, 0, "", Pictures.NOW.plusSeconds(9)),
        ART,
        ART);
    makers.claim(second);
    who.set(BOB);
    store.save(
        new Poster(
            bobs, "action", "Bob's", "", "", 1, "", 0, false, 0, "", Pictures.NOW.minusSeconds(9)),
        ART,
        ART);
    makers.claim(bobs);
    who.set(ANN);
    final ResponseEntity<Map<String, String>> made = make(photo(PHOTO), "action", "T");
    assertThat(made.getStatusCode().value()).isEqualTo(202);
    assertThat(store.all().stream().map(Poster::id)).containsExactly(second, bobs);
    assertThat(makers.by(first)).isEmpty();
    // The new one is hers from the moment it is started.
    assertThat(makers.own(made.getBody().get("id"))).isTrue();
    assertThat(makers.by(made.getBody().get("id"))).isEqualTo("Ann");
  }

  @Test
  void onlyItsMakerOrTheHomeNetworkChangesAPoster() throws Exception {
    who.set(ANN);
    keep(Pictures.ID, "Kept");
    makers.claim(Pictures.ID);
    assertThat(controller.posters().get(0)).containsEntry("by", "Ann").containsEntry("mine", true);

    who.set(BOB);
    assertThat(controller.posters().get(0)).containsEntry("by", "Ann").containsEntry("mine", false);
    assertThat(controller.poster(Pictures.ID).getBody()).containsEntry("mine", false);
    final PosterController.Words words = new PosterController.Words("Bob was here", "", "");
    assertThat(controller.reword(Pictures.ID, words).getStatusCode().value()).isEqualTo(403);
    assertThat(controller.delete(Pictures.ID).getStatusCode().value()).isEqualTo(403);
    assertThat(store.find(Pictures.ID).orElseThrow().title()).isEqualTo("Kept");
    // Everyone still sees it.
    assertThat(controller.image(Pictures.ID).getStatusCode().value()).isEqualTo(200);

    who.set(ANN);
    assertThat(controller.reword(Pictures.ID, words).getBody())
        .containsEntry("title", "Bob was here")
        .containsEntry("mine", true);
    who.set(HOME);
    assertThat(controller.delete(Pictures.ID).getStatusCode().value()).isEqualTo(204);
    assertThat(makers.by(Pictures.ID)).isEmpty();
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
            Map.entry("label", "Action thriller"),
            Map.entry("title", "Kept"),
            Map.entry("tagline", "Tag"),
            Map.entry("credit", "Credit"),
            Map.entry("created", "2026-12-13T12:00:00Z"),
            Map.entry("by", ""),
            Map.entry("mine", true),
            Map.entry("unlisted", false));
  }

  @Test
  void aPosterKeptOffTheWallIsListedToItsMakerOnlyButOpensByItsAddress() throws Exception {
    who.set(ANN);
    final ResponseEntity<Map<String, String>> res =
        controller.make(
            photo(PHOTO),
            null,
            "western",
            null,
            1,
            null,
            null,
            null,
            "Ours",
            null,
            null,
            null,
            true);
    assertThat(res.getStatusCode().value()).isEqualTo(202);
    final ArgumentCaptor<Poster> made = ArgumentCaptor.forClass(Poster.class);
    verify(jobs).submit(made.capture(), any(), any(), eq(true));
    assertThat(made.getValue().unlisted()).isTrue();
    final String id = made.getValue().id();
    store.save(made.getValue(), ART, ART);
    keep(Pictures.ID, "Open");

    // Its maker sees both, and which one is off the wall.
    assertThat(controller.posters())
        .extracting(v -> v.get("title"), v -> v.get("unlisted"))
        .containsExactlyInAnyOrder(tuple("Ours", true), tuple("Open", false));
    // Someone else sees only the open one; the home network sees both.
    who.set(BOB);
    assertThat(controller.posters()).extracting(v -> v.get("title")).containsExactly("Open");
    who.set(HOME);
    assertThat(controller.posters()).hasSize(2);
    // Whoever was given its address can still open it and its picture.
    who.set(BOB);
    assertThat(controller.poster(id).getBody())
        .containsEntry("title", "Ours")
        .containsEntry("unlisted", true)
        .containsEntry("mine", false);
    assertThat(controller.image(id).getStatusCode().value()).isEqualTo(200);
    // Changing the words leaves it off the wall.
    assertThat(made.getValue().worded("New", "", "").unlisted()).isTrue();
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
                "label", "Action thriller",
                "title", "Kept",
                "tagline", "Tag",
                "credit", "Credit",
                "created", "2026-12-13T12:00:00Z",
                "by", "",
                "mine", true,
                "unlisted", false));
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
    store.save(
        new Poster(odd, "opera", "T", "", "", 1, "", 0, false, 0, "", Pictures.NOW), ART, ART);
    assertThat(controller.reword(odd, words).getStatusCode().value()).isEqualTo(404);
  }

  @Test
  void deletesAPoster() throws Exception {
    keep(Pictures.ID, "Kept");
    assertThat(controller.delete(Pictures.ID).getStatusCode().value()).isEqualTo(204);
    assertThat(store.all()).isEmpty();
    assertThat(controller.delete(Pictures.ID).getStatusCode().value()).isEqualTo(404);
  }

  private ResponseEntity<Map<String, String>> kind(
      final String style, final Integer age, final Integer people, final String title)
      throws Exception {
    return controller.make(
        photo(PHOTO), null, style, age, people, null, null, null, title, null, null, null, null);
  }

  private Poster submitted() {
    final ArgumentCaptor<Poster> poster = ArgumentCaptor.forClass(Poster.class);
    verify(jobs, org.mockito.Mockito.atLeastOnce()).submit(poster.capture(), any(), any());
    return poster.getValue();
  }

  @Test
  void onlyAPosterNeedsATitle() throws Exception {
    assertProblem(kind("western", null, 1, "  "), "Please give the poster a title.");
    assertThat(kind("portrait", 44, 1, null).getStatusCode().value()).isEqualTo(202);
    final Poster made = submitted();
    assertThat(made.style()).isEqualTo("portrait");
    assertThat(made.title()).isEmpty();
    // An age means something to "another age" only.
    assertThat(made.age()).isZero();
    verify(jobs).submit(any(), eq(Catalog.style("portrait").orElseThrow()), eq(PHOTO));
  }

  @Test
  void whatTheAppMakesItselfNeedsNoCountOfPeople() throws Exception {
    assertThat(kind("bw", null, null, null).getStatusCode().value()).isEqualTo(202);
    assertThat(submitted().people()).isZero();
    assertThat(kind("puzzle", null, 0, "Us").getStatusCode().value()).isEqualTo(202);
    assertThat(kind("negative", null, 9, "Us").getStatusCode().value()).isEqualTo(202);
    assertThat(submitted().people()).isEqualTo(9);
    // The animal is still checked, and a painted kind still needs the count.
    assertProblem(
        controller.make(
            photo(PHOTO),
            null,
            "bw",
            null,
            null,
            "dragon",
            null,
            null,
            null,
            null,
            null,
            null,
            null),
        "Please say what kind of animal is in the photo.");
    assertProblem(
        kind("portrait", null, null, null), "Please say how many people are in the photo.");
    assertProblem(
        kind("mugshot", null, 0, null),
        "Please say who is in the photo: at least one person or an animal.");
  }

  @Test
  void aSheetOfAgesNeedsAPersonAndHowOldTheyAreNow() throws Exception {
    assertProblem(
        controller.make(
            photo(PHOTO), null, "ages", 50, 0, "dog", null, null, null, null, null, null, null),
        "Through the years needs at least one person in the photo.");
    assertProblem(
        controller.make(
            photo(PHOTO), null, "ages", 50, null, "dog", null, null, null, null, null, null, null),
        "Please say how many people are in the photo.");
    final String range = "Please say how old they are now, from 5 to 85.";
    assertProblem(kind("ages", null, 1, null), range);
    assertProblem(kind("ages", 4, 1, null), range);
    assertProblem(kind("ages", 86, 1, null), range);
    assertThat(kind("ages", 5, 1, null).getStatusCode().value()).isEqualTo(202);
    assertThat(submitted().age()).isEqualTo(5);
    assertThat(kind("ages", 85, 2, null).getStatusCode().value()).isEqualTo(202);
    assertThat(submitted().age()).isEqualTo(85);
    assertThat(submitted().style()).isEqualTo("ages");
    // A strip asks for no age, and keeps none.
    assertThat(kind("strip", 40, 1, null).getStatusCode().value()).isEqualTo(202);
    assertThat(submitted().age()).isZero();
    assertThat(submitted().style()).isEqualTo("strip");
  }

  @Test
  void anotherAgeNeedsAPersonAndAnAge() throws Exception {
    final String person = "Another age needs at least one person in the photo.";
    assertProblem(
        controller.make(
            photo(PHOTO), null, "age", 50, 0, "dog", null, null, null, null, null, null, null),
        person);
    final String range = "Please give an age from 5 to 100.";
    assertProblem(kind("age", null, 1, null), range);
    assertProblem(kind("age", 4, 1, null), range);
    assertProblem(kind("age", 101, 1, null), range);
    assertThat(kind("age", 5, 1, null).getStatusCode().value()).isEqualTo(202);
    assertThat(submitted().age()).isEqualTo(5);
    assertThat(kind("age", 100, 2, null).getStatusCode().value()).isEqualTo(202);
    assertThat(submitted().age()).isEqualTo(100);
  }

  @Test
  void aPhotoMayComeFromALink() throws Exception {
    when(fetcher.bytes("https://example.com/us.png")).thenReturn(PHOTO);
    assertThat(
            controller
                .make(
                    null,
                    " https://example.com/us.png ",
                    "portrait",
                    null,
                    1,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null)
                .getStatusCode()
                .value())
        .isEqualTo(202);
    verify(jobs).submit(any(), any(), eq(PHOTO));
    // An empty upload beside a link is no upload.
    assertThat(
            controller
                .make(
                    photo(new byte[0]),
                    "https://example.com/us.png",
                    "bw",
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null)
                .getStatusCode()
                .value())
        .isEqualTo(202);
    verify(fetcher, org.mockito.Mockito.times(2)).bytes("https://example.com/us.png");

    // What the link gave isn't a picture.
    when(fetcher.bytes("https://example.com/page")).thenReturn(new byte[] {1, 2, 3});
    assertProblem(
        controller.make(
            null,
            "https://example.com/page",
            "bw",
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null),
        "That link isn't a photo this can read. Please use a link to a JPEG or PNG.");
    // The fetcher's own sentence is passed on.
    when(fetcher.bytes("http://10.0.0.1/x"))
        .thenThrow(new GuardedFetcher.Refused("That link isn’t on the public internet."));
    assertProblem(
        controller.make(
            null,
            "http://10.0.0.1/x",
            "bw",
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null),
        "That link isn’t on the public internet.");
    // Neither a photo nor a link.
    assertProblem(
        controller.make(
            null, "  ", "bw", null, null, null, null, null, null, null, null, null, null),
        "Please choose a photo.");
    assertProblem(
        controller.make(
            photo(new byte[] {1, 2, 3}),
            null,
            "bw",
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null),
        "That file isn't a photo this can read. Please use a JPEG or PNG.");
  }

  @Test
  void anUploadedPhotoWinsOverALink() throws Exception {
    assertThat(
            controller
                .make(
                    photo(PHOTO),
                    "https://example.com/us.png",
                    "bw",
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null)
                .getStatusCode()
                .value())
        .isEqualTo(202);
    verify(fetcher, never()).bytes(any());
  }

  @Test
  void aPictureThatIsNoPosterMayLoseItsTitle() throws Exception {
    final Poster portrait =
        new Poster(Pictures.ID, "portrait", "Gran", "", "", 1, "", 0, false, 0, "", Pictures.NOW);
    store.save(portrait, ART, ART);
    final ResponseEntity<Map<String, Object>> res =
        controller.reword(Pictures.ID, new PosterController.Words(" ", "At 80", null));
    assertThat(res.getStatusCode().value()).isEqualTo(200);
    assertThat(res.getBody()).containsEntry("title", "").containsEntry("label", "Painted portrait");
    assertThat(store.find(Pictures.ID).orElseThrow().tagline()).isEqualTo("At 80");
    // A kept picture of a kind no longer offered has no label.
    final String odd = "4f8fad5b-d9cb-469f-a165-70867728950e";
    store.save(
        new Poster(odd, "opera", "T", "", "", 1, "", 0, false, 0, "", Pictures.NOW), ART, ART);
    assertThat(controller.poster(odd).getBody()).containsEntry("label", "");
  }

  @Test
  void onAFullWallAnOutsidePicturePastItsDayGivesWayOldestFirst() throws Exception {
    // Room for three. Bob made three from outside: one an hour ago, two more than a day ago.
    final String fresh = "1f8fad5b-d9cb-469f-a165-70867728950e";
    final String day = "2f8fad5b-d9cb-469f-a165-70867728950e";
    final String older = "3f8fad5b-d9cb-469f-a165-70867728950e";
    final long[] hours = {1, 25, 50};
    final String[] ids = {fresh, day, older};
    who.set(BOB);
    for (int i = 0; i < 3; i++) {
      store.save(
          new Poster(
              ids[i],
              "action",
              "T",
              "",
              "",
              1,
              "",
              0,
              false,
              0,
              "",
              Pictures.NOW.minusSeconds(hours[i] * 3600)),
          ART,
          ART);
      makers.claim(ids[i]);
    }
    // Ann's new one takes the place of the oldest, and only of that one.
    who.set(ANN);
    assertThat(make(photo(PHOTO), "action", "T").getStatusCode().value()).isEqualTo(202);
    assertThat(store.find(older)).isEmpty();
    assertThat(store.find(day)).isPresent();
    assertThat(store.find(fresh)).isPresent();
    who.set(BOB);
    assertThat(makers.own(older)).isFalse();
    assertThat(makers.own(day)).isTrue();
  }

  @Test
  void aWallFullOfHomeAndNewPicturesStaysFull() throws Exception {
    who.set(BOB);
    keep("1f8fad5b-d9cb-469f-a165-70867728950e", "One");
    makers.claim("1f8fad5b-d9cb-469f-a165-70867728950e");
    // The other two were made at home, long ago.
    for (final String id :
        List.of("2f8fad5b-d9cb-469f-a165-70867728950e", "3f8fad5b-d9cb-469f-a165-70867728950e")) {
      store.save(
          new Poster(
              id,
              "action",
              "T",
              "",
              "",
              1,
              "",
              0,
              false,
              0,
              "",
              Pictures.NOW.minusSeconds(900_000)),
          ART,
          ART);
    }
    who.set(ANN);
    assertProblem(
        make(photo(PHOTO), "action", "T"),
        "The poster wall is full. Please try again another day.");
    assertThat(store.all()).hasSize(3);
  }

  /** A controller behind a demo gate of the test's own. */
  private PosterController behind(final DemoGate gate) {
    return new PosterController(
        jobs,
        store,
        Pictures.props("http://x", dir.toString()),
        makers,
        fetcher,
        Pictures.shelf(store, makers),
        gate,
        safety,
        Clock.fixed(Pictures.NOW, ZoneOffset.UTC),
        from::get);
  }

  private static DemoGate gate(
      final int perDay, final int bits, final boolean marked, final String answer) {
    return new DemoGate(
        new DemoUse(perDay, bits, "../demo/posters/"),
        new net.blantz.appcommons.DailyBudget(null, perDay, Clock.systemUTC()),
        new net.blantz.appcommons.ProofOfWork(
            bits, java.time.Duration.ofMinutes(10), Clock.systemUTC()),
        () -> marked,
        () -> answer);
  }

  @Test
  void fromOutsideAPictureIsMadeOnlyThroughTheDemoAddress() throws Exception {
    controller = behind(gate(5, 0, false, null));
    who.set(ANN);
    assertProblem(make(photo(PHOTO), "action", "T"), DemoGate.DEMO_ONLY);
    // The home network makes one wherever it asks.
    who.set(HOME);
    assertThat(make(photo(PHOTO), "action", "T").getStatusCode().value()).isEqualTo(202);
  }

  @Test
  void allVisitorsFromOutsideTogetherMakeOnlySoManyADay() throws Exception {
    controller = behind(gate(2, 0, true, null));
    who.set(ANN);
    // One refused for another reason takes nothing from the day.
    assertProblem(
        make(photo(new byte[] {1, 2, 3}), "action", "T"),
        "That file isn't a photo this can read. Please use a JPEG or PNG.");
    assertThat(make(photo(PHOTO), "action", "T").getStatusCode().value()).isEqualTo(202);
    who.set(BOB);
    from.set("198.51.100.9");
    assertThat(make(photo(PHOTO), "action", "T").getStatusCode().value()).isEqualTo(202);
    from.set("192.0.2.1");
    assertProblem(make(photo(PHOTO), "action", "T"), DemoGate.TODAY);
    who.set(HOME);
    assertThat(make(photo(PHOTO), "action", "T").getStatusCode().value()).isEqualTo(202);
  }

  @Test
  void aPictureFromOutsideCostsTheBrowserAMomentOfWork() throws Exception {
    controller = behind(gate(5, 4, true, "not-an-answer"));
    who.set(ANN);
    assertProblem(make(photo(PHOTO), "action", "T"), DemoGate.NO_PROOF);
    // Refused before the address's share is counted: with work asked for none, the three an
    // hour are all still there.
    controller = behind(gate(5, 0, true, null));
    for (int i = 0; i < 3; i++) {
      when(jobs.unfinished()).thenReturn(List.of());
      assertThat(make(photo(PHOTO), "action", "T").getStatusCode().value()).isEqualTo(202);
    }
    who.set(HOME);
    controller = behind(gate(5, 4, true, null));
    assertThat(make(photo(PHOTO), "action", "T").getStatusCode().value()).isEqualTo(202);
  }

  @Test
  void onAFullWallOneSparePictureIsEnoughForOneNewOne() throws Exception {
    // Room for three. Bob made three from outside: two within the day, one long before.
    final String older = "3f8fad5b-d9cb-469f-a165-70867728950e";
    final String[] ids = {
      "1f8fad5b-d9cb-469f-a165-70867728950e", "2f8fad5b-d9cb-469f-a165-70867728950e", older
    };
    final long[] hours = {1, 2, 50};
    who.set(BOB);
    for (int i = 0; i < 3; i++) {
      store.save(
          new Poster(
              ids[i],
              "action",
              "T",
              "",
              "",
              1,
              "",
              0,
              false,
              0,
              "",
              Pictures.NOW.minusSeconds(hours[i] * 3600)),
          ART,
          ART);
      makers.claim(ids[i]);
    }
    who.set(ANN);
    assertThat(make(photo(PHOTO), "action", "T").getStatusCode().value()).isEqualTo(202);
    assertThat(store.find(older)).isEmpty();
    assertThat(store.all()).hasSize(2);
  }

  @Test
  void aDayThatRanOutWhileTheVisitorWasAskingRefusesThePicture() throws Exception {
    final DemoGate gate = mock(DemoGate.class);
    when(gate.take()).thenReturn("No more today.");
    final PosterController late =
        new PosterController(
            jobs,
            store,
            Pictures.props("http://x", dir.toString()),
            makers,
            fetcher,
            Pictures.shelf(store, makers),
            gate,
            safety,
            Clock.fixed(Pictures.NOW, ZoneOffset.UTC),
            from::get);
    who.set(ANN);
    assertProblem(
        late.make(
            photo(PHOTO), null, "action", null, 2, null, null, null, "T", null, null, null, null),
        "No more today.");
    verify(jobs, org.mockito.Mockito.never()).submit(any(), any(), any());
    // From home nothing is taken from the day.
    who.set(HOME);
    assertThat(
            late.make(
                    photo(PHOTO),
                    null,
                    "action",
                    null,
                    2,
                    null,
                    null,
                    null,
                    "T",
                    null,
                    null,
                    null,
                    null)
                .getStatusCode()
                .value())
        .isEqualTo(202);
    verify(gate, org.mockito.Mockito.times(1)).take();
  }

  // -- Safety (cluster-build#51) ------------------------------------------------------------------

  private static SafetyCheck.Verdict verdict(final SafetyCheck.State state, final String... found) {
    return new SafetyCheck.Verdict(state, List.of(found), "note");
  }

  @Test
  void aVisitorsWordsAreReadBeforeAnythingIsMadeOfThem() throws Exception {
    who.set(ANN);
    assertThat(make(photo(PHOTO), "action", " The Title ").getStatusCode().value()).isEqualTo(202);
    // The words as they will be used: trimmed, in the order title, tagline, credit, wish.
    verify(reader).words("The Title", "A tagline", "", "On a boat");
    // The photo and what is painted from it are looked at in the job.
    verify(jobs).submit(any(), eq(Catalog.style("action").orElseThrow()), eq(PHOTO), eq(true));
    verify(jobs, never()).submit(any(), any(), any());
  }

  @Test
  void wordsThatCantBeUsedStartNothingAndCostNoneOfTheDay() throws Exception {
    final DemoGate gate = mock(DemoGate.class);
    final PosterController guarded = behind(gate);
    who.set(ANN);
    when(reader.words(any(String[].class)))
        .thenReturn(verdict(SafetyCheck.State.REFUSED, "sexual"));
    assertProblem(
        guarded.make(
            photo(PHOTO), null, "action", null, 2, null, null, null, "T", null, null, "x", null),
        Safety.WORDS_REFUSED);
    when(reader.words(any(String[].class))).thenReturn(verdict(SafetyCheck.State.UNKNOWN));
    assertProblem(
        guarded.make(
            photo(PHOTO), null, "action", null, 2, null, null, null, "T", null, null, "x", null),
        Safety.WORDS_UNCHECKED);
    verify(jobs, never()).submit(any(), any(), any());
    verify(jobs, never()).submit(any(), any(), any(), org.mockito.ArgumentMatchers.anyBoolean());
    verify(gate, never()).take();
    assertThat(store.all()).isEmpty();
    assertThat(safety.record(Pictures.ID)).isEmpty();
  }

  @Test
  void theHomeNetworksWordsAndPicturesAreNotChecked() throws Exception {
    when(reader.words(any(String[].class))).thenReturn(verdict(SafetyCheck.State.REFUSED, "hate"));
    assertThat(make(photo(PHOTO), "action", "T").getStatusCode().value()).isEqualTo(202);
    verify(reader, never()).words(any(String[].class));
    verify(jobs).submit(any(), any(), eq(PHOTO));
    verify(jobs, never()).submit(any(), any(), any(), org.mockito.ArgumentMatchers.anyBoolean());
    // Its words change unread too.
    keep(Pictures.ID, "Kept");
    assertThat(
            controller
                .reword(Pictures.ID, new PosterController.Words("New", "", ""))
                .getStatusCode()
                .value())
        .isEqualTo(200);
    verify(reader, never()).words(any(String[].class));
  }

  @Test
  void whoAskedForAPictureIsRecorded() throws Exception {
    who.set(ANN);
    final String id = make(photo(PHOTO), "western", "T").getBody().get("id");
    final net.blantz.appcommons.MakerRecords.Entry entry = safety.record(id).orElseThrow();
    assertThat(entry.address()).isEqualTo("203.0.113.7");
    assertThat(entry.maker()).isEqualTo(Makers.hash(ANN.key()));
    assertThat(entry.what()).isEqualTo("western");
    assertThat(entry.when()).isEqualTo(Pictures.NOW);
    // Nothing of it is shown, to anyone.
    keep(id, "T");
    assertThat(controller.poster(id).getBody().toString())
        .doesNotContain("203.0.113.7")
        .doesNotContain(Makers.hash(ANN.key()));
  }

  @Test
  void aVisitorsNewWordsAreReadToo() throws Exception {
    who.set(ANN);
    keep(Pictures.ID, "Kept");
    makers.claim(Pictures.ID);
    when(reader.words(any(String[].class))).thenReturn(verdict(SafetyCheck.State.REFUSED, "hate"));
    final ResponseEntity<Map<String, Object>> refused =
        controller.reword(Pictures.ID, new PosterController.Words(" New ", " tag ", " by "));
    assertThat(refused.getStatusCode().value()).isEqualTo(400);
    assertThat(refused.getBody()).isEqualTo(Map.of("error", Safety.WORDS_REFUSED));
    verify(reader).words("New", "tag", "by");
    assertThat(store.find(Pictures.ID).orElseThrow().title()).isEqualTo("Kept");
    when(reader.words(any(String[].class))).thenReturn(verdict(SafetyCheck.State.OK));
    assertThat(
            controller
                .reword(Pictures.ID, new PosterController.Words("New", "", ""))
                .getStatusCode()
                .value())
        .isEqualTo(200);
    assertThat(store.find(Pictures.ID).orElseThrow().title()).isEqualTo("New");
  }

  @Test
  void aReportedPictureIsHiddenAtOnceFromEveryoneButTheOwner() throws Exception {
    keep(Pictures.ID, "Kept");
    who.set(BOB);
    makers.claim(Pictures.ID);
    who.set(ANN);
    assertThat(controller.report("nope", null).getStatusCode().value()).isEqualTo(404);
    final ResponseEntity<Map<String, String>> done =
        controller.report(Pictures.ID, new PosterController.Complaint(" that is \n me "));
    assertThat(done.getStatusCode().value()).isEqualTo(204);
    assertThat(safety.reports())
        .extracting("id", "address", "reason", "when")
        .containsExactly(tuple(Pictures.ID, "203.0.113.7", "that is me", Pictures.NOW));

    // Gone for the visitor who reported it, and for its maker.
    for (final Makers.Visitor visitor : List.of(ANN, BOB)) {
      who.set(visitor);
      assertThat(controller.posters()).isEmpty();
      assertThat(controller.poster(Pictures.ID).getStatusCode().value()).isEqualTo(404);
      assertThat(controller.image(Pictures.ID).getStatusCode().value()).isEqualTo(404);
      assertThat(
              controller
                  .reword(Pictures.ID, new PosterController.Words("New", "", ""))
                  .getStatusCode()
                  .value())
          .isEqualTo(404);
      // Reporting what is already hidden finds nothing.
      assertThat(controller.report(Pictures.ID, null).getStatusCode().value()).isEqualTo(404);
    }
    // The owner still sees it, marked.
    who.set(HOME);
    assertThat(controller.posters()).hasSize(1);
    assertThat(controller.posters().get(0)).containsEntry("reported", true);
    assertThat(controller.poster(Pictures.ID).getBody()).containsEntry("reported", true);
    assertThat(controller.image(Pictures.ID).getStatusCode().value()).isEqualTo(200);
  }

  @Test
  void aPictureNobodyReportedCarriesNoMark() throws Exception {
    keep(Pictures.ID, "Kept");
    assertThat(controller.posters().get(0)).doesNotContainKey("reported");
  }

  @Test
  void aReportNeedsNoReasonAndOneAddressReportsOnlySoMany() throws Exception {
    final String second = "1f8fad5b-d9cb-469f-a165-70867728950e";
    final String third = "2f8fad5b-d9cb-469f-a165-70867728950e";
    keep(Pictures.ID, "One");
    keep(second, "Two");
    keep(third, "Three");
    who.set(ANN);
    assertThat(controller.report(Pictures.ID, null).getStatusCode().value()).isEqualTo(204);
    assertThat(
            controller.report(second, new PosterController.Complaint(null)).getStatusCode().value())
        .isEqualTo(204);
    assertThat(safety.reports()).extracting("reason").containsOnly("");
    final ResponseEntity<Map<String, String>> tooMany = controller.report(third, null);
    assertThat(tooMany.getStatusCode().value()).isEqualTo(429);
    assertThat(tooMany.getBody())
        .isEqualTo(
            Map.of("error", "That's a lot of reports from one place. Please try again later."));
    assertThat(safety.hidden(third)).isFalse();
    // Another address still may; the owner is held to no limit.
    from.set("198.51.100.9");
    assertThat(controller.report(third, null).getStatusCode().value()).isEqualTo(204);
    assertThat(safety.hidden(third)).isTrue();
    who.set(HOME);
    from.set("203.0.113.7");
    for (int i = 3; i < 8; i++) {
      final String id = i + "f8fad5b-d9cb-469f-a165-70867728950e";
      keep(id, "More");
      assertThat(controller.report(id, null).getStatusCode().value()).isEqualTo(204);
    }
    // A long reason is cut.
    final String last = "9f8fad5b-d9cb-469f-a165-70867728950e";
    keep(last, "Last");
    controller.report(last, new PosterController.Complaint("r".repeat(400)));
    assertThat(
            safety.reports().stream()
                .filter(r -> r.id().equals(last))
                .findFirst()
                .orElseThrow()
                .reason())
        .isEqualTo("r".repeat(300));
  }

  @Test
  void onlyTheOwnerSeesTheReportsAndPutsAPictureBack() throws Exception {
    who.set(BOB);
    final String id = make(photo(PHOTO), "action", "Bob's").getBody().get("id");
    keep(id, "Bob's");
    from.set("198.51.100.9");
    who.set(ANN);
    controller.report(id, new PosterController.Complaint("mine"));
    assertThat(controller.reports().getStatusCode().value()).isEqualTo(403);
    assertThat(controller.reports().getBody()).isNull();
    assertThat(controller.restore(id).getStatusCode().value()).isEqualTo(403);
    assertThat(safety.hidden(id)).isTrue();

    who.set(HOME);
    final ResponseEntity<List<Map<String, Object>>> listed = controller.reports();
    assertThat(listed.getStatusCode().value()).isEqualTo(200);
    final Map<String, Object> expected = new java.util.LinkedHashMap<>();
    expected.put("id", id);
    expected.put("reported", Pictures.NOW.toString());
    expected.put("from", "198.51.100.9");
    expected.put("reason", "mine");
    expected.put("title", "Bob's");
    expected.put("madeFrom", "203.0.113.7");
    expected.put("madeAt", Pictures.NOW.toString());
    expected.put("maker", Makers.hash(BOB.key()));
    assertThat(listed.getBody()).containsExactly(expected);

    assertThat(controller.restore(id).getStatusCode().value()).isEqualTo(204);
    assertThat(safety.hidden(id)).isFalse();
    assertThat(controller.restore(id).getStatusCode().value()).isEqualTo(404);
    who.set(ANN);
    assertThat(controller.posters()).hasSize(1);
  }

  @Test
  void aReportOfAPictureWithoutARecordOrSinceDeletedIsStillListed() throws Exception {
    keep(Pictures.ID, "Kept");
    who.set(ANN);
    controller.report(Pictures.ID, null);
    store.delete(Pictures.ID);
    who.set(HOME);
    final Map<String, Object> only = controller.reports().getBody().get(0);
    assertThat(only).containsEntry("title", "").doesNotContainKeys("madeFrom", "madeAt", "maker");
  }

  @Test
  void deletingAReportedPictureForgetsItsReport() throws Exception {
    keep(Pictures.ID, "Kept");
    who.set(ANN);
    controller.report(Pictures.ID, null);
    who.set(HOME);
    assertThat(controller.delete(Pictures.ID).getStatusCode().value()).isEqualTo(204);
    assertThat(safety.reports()).isEmpty();
    assertThat(safety.hidden(Pictures.ID)).isFalse();
  }
}
