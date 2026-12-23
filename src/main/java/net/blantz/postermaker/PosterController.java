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

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.blantz.appcommons.AddressLimiter;
import net.blantz.appcommons.GuardedFetcher;
import net.blantz.appcommons.HomeNetwork;
import net.blantz.appcommons.Makers;
import net.blantz.appcommons.Uploads;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

/** The page's API: the styles on offer, making a poster, the posters made. */
@RestController
@RequestMapping("/api")
public class PosterController {

  static final int TITLE_MAX = 60;
  static final int TAGLINE_MAX = 120;
  static final int CREDIT_MAX = 80;
  static final int ABOUT_MAX = 400;
  static final int LINK_MAX = 2000;

  private final PosterJobs jobs;
  private final PosterStore store;
  private final PosterMakerProperties props;
  private final Makers makers;
  private final GuardedFetcher fetcher;
  private final Shelf shelf;
  private final DemoGate demo;
  private final Safety safety;
  private final Clock clock;
  private final AddressLimiter perAddress;
  private final Supplier<String> address;

  @Autowired
  public PosterController(
      final PosterJobs jobs,
      final PosterStore store,
      final PosterMakerProperties props,
      final Makers makers,
      final GuardedFetcher fetcher,
      final Shelf shelf,
      final DemoGate demo,
      final Safety safety) {
    this(
        jobs,
        store,
        props,
        makers,
        fetcher,
        shelf,
        demo,
        safety,
        Clock.systemUTC(),
        PosterController::caller);
  }

  PosterController(
      final PosterJobs jobs,
      final PosterStore store,
      final PosterMakerProperties props,
      final Makers makers,
      final GuardedFetcher fetcher,
      final Shelf shelf,
      final DemoGate demo,
      final Safety safety,
      final Clock clock,
      final Supplier<String> address) {
    this.perAddress =
        new AddressLimiter(props.maxPerAddressPerHour(), Duration.ofHours(1), clock::millis);
    this.address = address;
    this.jobs = jobs;
    this.store = store;
    this.props = props;
    this.makers = makers;
    this.fetcher = fetcher;
    this.shelf = shelf;
    this.demo = demo;
    this.safety = safety;
    this.clock = clock;
  }

  /** The address the current request came from; empty outside a request. */
  static String caller() {
    return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes web
        ? HomeNetwork.address(web.getRequest())
        : "";
  }

  /**
   * The words of a poster, as sent to change them.
   *
   * @param title the big words
   * @param tagline the line with them; may be missing
   * @param credit the small line at the foot; may be missing
   */
  public record Words(@Nullable String title, @Nullable String tagline, @Nullable String credit) {}

  /** What the page offers: the kinds of picture, the poster styles and its fields' limits. */
  @GetMapping("/choices")
  public Map<String, Object> choices() {
    final Map<String, Object> view = new LinkedHashMap<>();
    view.put(
        "kinds",
        Catalog.kinds().stream()
            .map(
                k ->
                    Map.of(
                        "id", k.id(),
                        "label", k.label(),
                        "emoji", k.emoji(),
                        "painted", k.painted(),
                        "hint", k.hint()))
            .toList());
    view.put(
        "styles",
        Catalog.styles().stream()
            .map(s -> Map.of("id", s.id(), "label", s.label(), "emoji", s.emoji()))
            .toList());
    view.put(
        "limits",
        Map.of(
            "title",
            TITLE_MAX,
            "tagline",
            TAGLINE_MAX,
            "credit",
            CREDIT_MAX,
            "about",
            ABOUT_MAX,
            "ageMin",
            Catalog.AGE_MIN,
            "ageMax",
            Catalog.AGE_MAX,
            "nowMax",
            Catalog.NOW_MAX,
            "photoBytes",
            props.maxPhotoBytes()));
    // A visitor from outside is told how long what they make is kept; at home it is kept.
    if (makers.visiting()) {
      view.put("keeping", Map.of("hours", shelf.safeHours()));
      view.put("demo", demo.view());
    }
    return view;
  }

  /**
   * Starts a poster.
   *
   * @param photo a photo of whoever the poster shows (JPEG, PNG, or anything else Java reads)
   * @param photoUrl instead of {@code photo}: a public web link to one
   * @param style the kind of picture ({@link Kind#id()}), or for a poster its style
   * @param age the age to show the people at, for the kind "another age"
   * @param people how many people the photo shows, 0 to 5 (5 for more); 0 only beside an animal
   * @param animal the kind of animal in the photo: dog, cat, bird or pet (any other); empty or
   *     missing for none
   * @param animals how many of them, 1 to 3 (3 for more); 1 when missing
   * @param hats whether someone in the photo wears a hat that should stay on
   * @param title the big words; required on a poster only
   * @param tagline the line with them (optional)
   * @param credit the small line at the foot (optional)
   * @param about what the picture should bring out (optional)
   * @param unlisted true to keep it off the wall: only its maker sees it listed (optional)
   * @return 202 with the poster's id, or 400 with a sentence saying what is wrong
   */
  @PostMapping("/posters")
  public ResponseEntity<Map<String, String>> make(
      @RequestParam(required = false) final @Nullable MultipartFile photo,
      @RequestParam(required = false) final @Nullable String photoUrl,
      @RequestParam(required = false) final @Nullable String style,
      @RequestParam(required = false) final @Nullable Integer age,
      @RequestParam(required = false) final @Nullable Integer people,
      @RequestParam(required = false) final @Nullable String animal,
      @RequestParam(required = false) final @Nullable Integer animals,
      @RequestParam(required = false) final @Nullable Boolean hats,
      @RequestParam(required = false) final @Nullable String title,
      @RequestParam(required = false) final @Nullable String tagline,
      @RequestParam(required = false) final @Nullable String credit,
      @RequestParam(required = false) final @Nullable String about,
      @RequestParam(required = false) final @Nullable Boolean unlisted)
      throws IOException {
    final Optional<Style> chosen = Catalog.style(clean(style, TITLE_MAX));
    if (chosen.isEmpty()) return problem("Please choose a kind of picture.");
    // Without a key a poster would have no maker: no limit per maker would hold its sender, and
    // only the owner could ever delete it (#2). The page always sends one.
    if (!makers.admin() && !makers.keyed()) {
      return problem("This browser didn't say who it is. Please reload the page and try again.");
    }
    // From outside, only through the demo address, and only while the day has some left.
    final String closed = makers.visiting() ? demo.refusal() : null;
    if (closed != null) return problem(closed);
    final Kind kind = Catalog.kind(chosen.get());
    final String pet = clean(animal, TITLE_MAX);
    if (!pet.isEmpty() && !Catalog.ANIMALS.contains(pet)) {
      return problem("Please say what kind of animal is in the photo.");
    }
    // How many are in the photo matters to the painter only: the app's own kinds keep it whole.
    if (kind.painted()) {
      if (people == null || people < 0 || people > Catalog.MAX_PEOPLE) {
        return problem("Please say how many people are in the photo.");
      }
      if (people == 0 && pet.isEmpty()) {
        return problem("Please say who is in the photo: at least one person or an animal.");
      }
    }
    final boolean ages = Kind.AGES.equals(kind.id());
    final boolean aged = ages || Kind.AGE.equals(kind.id());
    if (aged && (people == null || people < 1)) {
      return problem(kind.label() + " needs at least one person in the photo.");
    }
    final int years = aged && age != null ? age : 0;
    final int oldest = ages ? Catalog.NOW_MAX : Catalog.AGE_MAX;
    if (aged && (years < Catalog.AGE_MIN || years > oldest)) {
      return problem(
          (ages ? "Please say how old they are now, from " : "Please give an age from ")
              + Catalog.AGE_MIN
              + " to "
              + oldest
              + ".");
    }
    final int pets =
        pet.isEmpty() ? 0 : Math.clamp(animals == null ? 1 : animals, 1, Catalog.MAX_ANIMALS);
    final String heading = clean(title, TITLE_MAX);
    if (kind.poster() && heading.isEmpty()) return problem("Please give the poster a title.");
    final String link = clean(photoUrl, LINK_MAX);
    final MultipartFile file = photo != null && !photo.isEmpty() ? photo : null;
    final boolean uploaded = file != null;
    if (file == null && link.isEmpty()) return problem("Please choose a photo.");
    if (file != null && file.getSize() > props.maxPhotoBytes()) {
      return problem(
          "That photo is too large. Please use one under "
              + props.maxPhotoBytes() / (1024 * 1024)
              + " MB.");
    }
    final byte[] bytes;
    try {
      bytes = file != null ? file.getBytes() : fetcher.bytes(link);
    } catch (GuardedFetcher.Refused e) {
      return problem(String.valueOf(e.getMessage()));
    }
    if (!Uploads.picture(bytes)) {
      return problem(
          uploaded
              ? "That file isn't a photo this can read. Please use a JPEG or PNG."
              : "That link isn't a photo this can read. Please use a link to a JPEG or PNG.");
    }
    if (Uploads.pixels(bytes) > props.maxPhotoPixels()) {
      return problem(
          "That photo has too many pixels. Please use one under "
              + props.maxPhotoPixels() / 1_000_000
              + " megapixels.");
    }
    if (jobs.waiting() >= props.maxWaiting()) {
      return problem("Too many posters are waiting to be painted. Please try again in a while.");
    }
    if (!makers.admin()
        && jobs.unfinished().stream().filter(makers::own).count() >= props.maxWaitingPerMaker()) {
      return problem("Your posters are still being painted. Please wait for one to finish.");
    }
    // A key is the browser's own word, so a new key for every poster would slip past the limits
    // per maker; the address the proxy saw is not the sender's to choose. Counted last, so that a
    // poster refused for another reason costs nothing.
    // The browser's moment of work is used up only once nothing above refuses.
    final String unproved = makers.visiting() ? demo.proved() : null;
    if (unproved != null) return problem(unproved);
    if (!makers.admin() && !perAddress.allow(address.get())) {
      return problem("That's a lot of pictures from one place. Please try again in an hour or so.");
    }
    // What a visitor from outside typed is read before anything is made of it (cluster-build#51).
    // After the limits above, so that asking the model costs a moment of work and counts per
    // address; before the day's share, so that refused words use none of it.
    final String line = clean(tagline, TAGLINE_MAX);
    final String foot = clean(credit, CREDIT_MAX);
    final String wish = clean(about, ABOUT_MAX);
    final boolean checked = makers.visiting();
    final String unfit = checked ? safety.words(heading, line, foot, wish) : null;
    if (unfit != null) return problem(unfit);
    // A maker keeps only so many: their oldest make room, never someone else's.
    for (final String old : makers.past(store.all().stream().map(Poster::id).toList())) {
      shelf.drop(old);
    }
    // Past that, an outside picture past its guaranteed time gives way when the wall is full.
    final int over = store.all().size() - props.maxPosters() + 1;
    if (over > 0) {
      final List<String> spare = shelf.spare();
      if (spare.size() < over) {
        return problem("The poster wall is full. Please try again another day.");
      }
      for (final String old : spare.subList(0, over)) shelf.drop(old);
    }
    final String spent = makers.visiting() ? demo.take() : null;
    if (spent != null) return problem(spent);
    final Poster poster =
        new Poster(
            UUID.randomUUID().toString(),
            chosen.get().id(),
            heading,
            line,
            foot,
            people == null ? 0 : people,
            pet,
            pets,
            Boolean.TRUE.equals(hats),
            years,
            wish,
            clock.instant(),
            Boolean.TRUE.equals(unlisted));
    makers.claim(poster.id());
    // Who asked for it, kept for the owner alone and longer than the picture itself.
    safety.record(poster.id(), address.get(), makers.keyOf(poster.id()), chosen.get().id());
    // A visitor's photo and what is painted from it are looked at in the job, before it is kept.
    if (checked) jobs.submit(poster, chosen.get(), bytes, true);
    else jobs.submit(poster, chosen.get(), bytes);
    return ResponseEntity.accepted().body(Map.of("id", poster.id()));
  }

  /**
   * A challenge the page answers before it starts a picture from outside.
   *
   * @return the challenge and how much work its answer takes
   */
  @GetMapping("/proof")
  public Map<String, Object> proof() {
    return demo.challenge();
  }

  /**
   * Where a poster is: waiting (with how many are ahead), painting, done (with its words), failed.
   */
  @GetMapping("/posters/{id}")
  public ResponseEntity<Map<String, Object>> poster(@PathVariable final String id) {
    final Optional<PosterJobs.Job> job = jobs.get(id);
    final Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", id);
    if (job.isPresent()) {
      view.put("stage", job.get().stage());
      if (job.get().error() != null) view.put("error", job.get().error());
      if (job.get().stage() == PosterJobs.Stage.WAITING) view.put("ahead", jobs.ahead(id));
      return ResponseEntity.ok(view);
    }
    final Optional<Poster> kept = store.find(id).filter(p -> shown(p.id()));
    if (kept.isEmpty()) return ResponseEntity.notFound().build();
    view.put("stage", PosterJobs.Stage.DONE);
    view.putAll(view(kept.get()));
    return ResponseEntity.ok(view);
  }

  /**
   * The wall: the posters made so far, newest first. One kept off the wall is listed to its maker
   * and the owner only; its own address still answers anyone who was given it.
   */
  @GetMapping("/posters")
  public List<Map<String, Object>> posters() {
    return store.all().stream()
        .filter(p -> !p.unlisted() || makers.may(p.id()))
        .filter(p -> shown(p.id()))
        .map(this::view)
        .toList();
  }

  /** A finished poster's PNG. */
  @GetMapping("/posters/{id}/image")
  public ResponseEntity<byte[]> image(@PathVariable final String id) {
    return store
        .sheet(id)
        .filter(png -> shown(id))
        .map(
            png ->
                ResponseEntity.ok()
                    .contentType(MediaType.IMAGE_PNG)
                    // The words can change, and with them the picture.
                    .cacheControl(CacheControl.noCache())
                    .body(png))
        .orElseGet(() -> ResponseEntity.notFound().build());
  }

  /**
   * Changes a finished poster's words and letters them again on the same picture. Its maker and the
   * owner may; anyone else gets 403.
   */
  @PutMapping("/posters/{id}/words")
  public ResponseEntity<Map<String, Object>> reword(
      @PathVariable final String id, @RequestBody final Words words) throws IOException {
    final Optional<Poster> kept = store.find(id).filter(p -> shown(p.id()));
    final Optional<byte[]> art = store.art(id);
    final Optional<Style> style = kept.flatMap(p -> Catalog.style(p.style()));
    if (kept.isEmpty() || art.isEmpty() || style.isEmpty()) {
      return ResponseEntity.notFound().build();
    }
    if (!makers.may(id)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    final String heading = clean(words.title(), TITLE_MAX);
    if (Catalog.kind(style.get()).poster() && heading.isEmpty()) {
      return ResponseEntity.badRequest().body(Map.of("error", "Please give the poster a title."));
    }
    final Poster changed =
        kept.get()
            .worded(
                heading, clean(words.tagline(), TAGLINE_MAX), clean(words.credit(), CREDIT_MAX));
    final String unfit =
        makers.visiting()
            ? safety.words(changed.title(), changed.tagline(), changed.credit())
            : null;
    if (unfit != null) return ResponseEntity.badRequest().body(Map.of("error", unfit));
    store.save(changed, art.get(), Sheet.of(art.get(), style.get(), changed));
    return ResponseEntity.ok(view(changed));
  }

  /** Removes a poster. Its maker and the owner may; anyone else gets 403. */
  @DeleteMapping("/posters/{id}")
  public ResponseEntity<Void> delete(@PathVariable final String id) throws IOException {
    if (store.find(id).isEmpty()) return ResponseEntity.notFound().build();
    if (!makers.may(id)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    shelf.drop(id);
    safety.restore(id);
    return ResponseEntity.noContent().build();
  }

  /**
   * What a report may say.
   *
   * @param reason why; may be missing
   */
  public record Complaint(@Nullable String reason) {}

  /**
   * Reports a picture: "this is me", "this shouldn't be here". Anyone may, with no reason asked; it
   * is hidden at once from everyone but the owner, who is told and either deletes it or puts it
   * back.
   *
   * @param id the picture's id
   * @param complaint the reason, if one was given
   * @return 204; 404 for a picture that isn't there; 429 for too many reports from one address
   */
  @PostMapping("/posters/{id}/report")
  public ResponseEntity<Map<String, String>> report(
      @PathVariable final String id, @RequestBody(required = false) final Complaint complaint)
      throws IOException {
    if (store.find(id).isEmpty() || !shown(id)) return ResponseEntity.notFound().build();
    if (!makers.admin() && !safety.mayReport(address.get())) {
      return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
          .body(Map.of("error", "That's a lot of reports from one place. Please try again later."));
    }
    safety.report(id, address.get(), complaint == null ? "" : clean(complaint.reason(), 300));
    return ResponseEntity.noContent().build();
  }

  /**
   * Puts a reported picture back on show. The owner only.
   *
   * @param id the picture's id
   * @return 204; 403 for anyone else; 404 when it wasn't reported
   */
  @DeleteMapping("/posters/{id}/report")
  public ResponseEntity<Void> restore(@PathVariable final String id) throws IOException {
    if (!makers.admin()) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    return safety.restore(id)
        ? ResponseEntity.noContent().build()
        : ResponseEntity.notFound().build();
  }

  /**
   * The reported pictures, for the owner: each with what was said, where the report came from, and
   * who asked for the picture while that record is kept.
   *
   * @return them, newest first; 403 for anyone but the owner
   */
  @GetMapping("/reports")
  public ResponseEntity<List<Map<String, Object>>> reports() {
    if (!makers.admin()) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    return ResponseEntity.ok(
        safety.reports().stream()
            .map(
                r -> {
                  final Map<String, Object> view = new LinkedHashMap<>();
                  view.put("id", r.id());
                  view.put("reported", r.when().toString());
                  view.put("from", r.address());
                  view.put("reason", r.reason());
                  view.put("title", store.find(r.id()).map(Poster::title).orElse(""));
                  safety
                      .record(r.id())
                      .ifPresent(
                          e -> {
                            view.put("madeFrom", e.address());
                            view.put("madeAt", e.when().toString());
                            view.put("maker", e.maker());
                          });
                  return view;
                })
            .toList());
  }

  /** Whether the visitor may see a picture: a reported one is the owner's alone to look at. */
  private boolean shown(final String id) {
    return makers.admin() || !safety.hidden(id);
  }

  /**
   * A poster as the page lists it: its words, who made it, and whether the visitor may change it.
   */
  private Map<String, Object> view(final Poster poster) {
    final Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", poster.id());
    view.put("style", poster.style());
    // What an untitled picture is called on the wall.
    view.put("label", Catalog.style(poster.style()).map(Style::label).orElse(""));
    view.put("title", poster.title());
    view.put("tagline", poster.tagline());
    view.put("credit", poster.credit());
    view.put("created", poster.created().toString());
    view.put("by", makers.by(poster.id()));
    view.put("mine", makers.may(poster.id()));
    view.put("unlisted", poster.unlisted());
    // Only the owner is ever shown a reported picture.
    if (safety.hidden(poster.id())) view.put("reported", true);
    return view;
  }

  private static ResponseEntity<Map<String, String>> problem(final String sentence) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", sentence));
  }

  /** Text without control characters, trimmed, cut to {@code max}. */
  static String clean(final @Nullable String value, final int max) {
    if (value == null) return "";
    final String text = value.replaceAll("\\p{Cntrl}", " ").strip();
    return text.substring(0, Math.min(text.length(), max)).strip();
  }
}
