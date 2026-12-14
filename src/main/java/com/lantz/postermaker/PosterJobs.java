package com.lantz.postermaker;

import jakarta.annotation.PreDestroy;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Paints posters one at a time, in the order asked for: the picture from the router, then the words
 * on it, then into the store. A poster's photo lives only in its waiting job.
 */
@Service
public class PosterJobs {

  /** Where a poster is on its way. */
  public enum Stage {
    WAITING,
    PAINTING,
    DONE,
    FAILED
  }

  /**
   * A poster being made.
   *
   * @param stage where it is
   * @param error a sentence for the maker when it failed
   */
  public record Job(Stage stage, @Nullable String error) {}

  static final String FAILED =
      "The poster couldn't be painted this time. Please try again in a few minutes.";

  /** The side a strip's frame is painted at: small, since four are painted for one strip. */
  static final int FRAME_SIDE = 640;

  /** The size a picture of a sheet of ages is painted at. */
  static final int PANEL_WIDTH = 704;

  static final int PANEL_HEIGHT = 1024;

  private static final Logger log = LoggerFactory.getLogger(PosterJobs.class);

  private final ArtClient art;
  private final PosterStore store;
  private final ExecutorService worker;
  private final Map<String, Job> jobs = new ConcurrentHashMap<>();

  @Autowired
  public PosterJobs(final ArtClient art, final PosterStore store) {
    this(art, store, Executors.newSingleThreadExecutor(r -> new Thread(r, "poster-painter")));
  }

  PosterJobs(final ArtClient art, final PosterStore store, final ExecutorService worker) {
    this.art = art;
    this.store = store;
    this.worker = worker;
  }

  /**
   * Puts a poster in line to be painted from its photo. A kind the app makes itself from the photo
   * (black and white, a puzzle) doesn't wait for the painter: it is made before this returns.
   */
  public void submit(final Poster poster, final Style style, final byte[] photo) {
    jobs.put(poster.id(), new Job(Stage.WAITING, null));
    if (Catalog.kind(style).painted()) {
      worker.execute(() -> make(poster, style, photo));
    } else {
      make(poster, style, photo);
    }
  }

  /** A poster's job, while the app remembers it: waiting, painting, or failed. */
  public Optional<Job> get(final String id) {
    return Optional.ofNullable(jobs.get(id));
  }

  /** The ids of the posters that wait or are being painted. */
  public List<String> unfinished() {
    return jobs.entrySet().stream()
        .filter(e -> e.getValue().stage() != Stage.FAILED)
        .map(Map.Entry::getKey)
        .toList();
  }

  /** How many posters wait or are being painted. */
  public long waiting() {
    return jobs.values().stream().filter(j -> j.stage() != Stage.FAILED).count();
  }

  /** How many posters are in line ahead of one that waits. */
  public long ahead(final String id) {
    return get(id).filter(j -> j.stage() == Stage.WAITING).isPresent() ? waiting() - 1 : 0;
  }

  private void make(final Poster poster, final Style style, final byte[] photo) {
    jobs.put(poster.id(), new Job(Stage.PAINTING, null));
    final long start = System.nanoTime();
    try {
      final Kind kind = Catalog.kind(style);
      final byte[] painted =
          switch (kind.id()) {
            case Kind.STRIP -> strip(poster, photo);
            case Kind.AGES -> ages(poster, photo);
            default ->
                kind.painted()
                    ? art.paint(
                        Catalog.prompt(
                            style,
                            poster.people(),
                            poster.pet(),
                            poster.animals(),
                            poster.hats(),
                            poster.about(),
                            poster.age()),
                        photo,
                        kind.wide())
                    : Effects.apply(kind.id(), photo, art.longSide(), poster.id().hashCode());
          };
      store.save(poster, painted, Sheet.of(painted, style, poster));
      jobs.remove(poster.id());
      log.info(
          "Poster {} ({}) made in {} s",
          poster.id(),
          style.id(),
          (System.nanoTime() - start) / 1_000_000_000L);
    } catch (IOException | RuntimeException e) {
      // Whatever went wrong, the maker is told and the line moves on.
      fail(poster, e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      fail(poster, e);
    }
  }

  /** A photo booth strip: one small square painting for each face. */
  private byte[] strip(final Poster poster, final byte[] photo)
      throws IOException, InterruptedException {
    final List<byte[]> frames = new ArrayList<>();
    for (final String face : Catalog.FACES) {
      frames.add(
          art.paint(
              Catalog.booth(
                  poster.people(),
                  poster.pet(),
                  poster.animals(),
                  poster.hats(),
                  poster.about(),
                  face),
              photo,
              FRAME_SIDE,
              FRAME_SIDE));
    }
    return Montage.strip(frames);
  }

  /** A sheet of ages: the photo, then the same people painted older three times. */
  private byte[] ages(final Poster poster, final byte[] photo)
      throws IOException, InterruptedException {
    final List<BufferedImage> pictures = new ArrayList<>();
    final List<String> labels = new ArrayList<>();
    pictures.add(Effects.load(photo, art.longSide()));
    labels.add("Now");
    for (final int age : Catalog.later(poster.age())) {
      pictures.add(
          Montage.read(
              art.paint(
                  Catalog.aged(
                      poster.people(), poster.pet(), poster.animals(), age, poster.about()),
                  photo,
                  PANEL_WIDTH,
                  PANEL_HEIGHT)));
      labels.add("About " + age);
    }
    return Montage.ages(pictures, labels);
  }

  private void fail(final Poster poster, final Exception e) {
    log.warn("Poster {} failed -- {}", poster.id(), e.toString());
    jobs.put(poster.id(), new Job(Stage.FAILED, FAILED));
  }

  @PreDestroy
  void stop() {
    worker.shutdownNow();
  }
}
