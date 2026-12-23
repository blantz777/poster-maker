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
  private final @Nullable Safety safety;
  private final ExecutorService worker;
  private final Map<String, Job> jobs = new ConcurrentHashMap<>();

  @Autowired
  public PosterJobs(final ArtClient art, final PosterStore store, final Safety safety) {
    this(
        art,
        store,
        safety,
        Executors.newSingleThreadExecutor(r -> new Thread(r, "poster-painter")));
  }

  PosterJobs(final ArtClient art, final PosterStore store, final ExecutorService worker) {
    this(art, store, null, worker);
  }

  PosterJobs(
      final ArtClient art,
      final PosterStore store,
      final @Nullable Safety safety,
      final ExecutorService worker) {
    this.art = art;
    this.store = store;
    this.safety = safety;
    this.worker = worker;
  }

  /**
   * Puts a poster in line to be painted from its photo. A kind the app makes itself from the photo
   * (black and white, a puzzle) doesn't wait for the painter: it is made before this returns.
   */
  public void submit(final Poster poster, final Style style, final byte[] photo) {
    submit(poster, style, photo, false);
  }

  /**
   * Puts a poster in line, as {@link #submit(Poster, Style, byte[])} does. A checked one is a
   * visitor's from outside: its photo is looked at before anything is made of it and every painted
   * picture before it is kept ({@link Safety}), and since a look can take a while, it always waits
   * in line, whatever its kind.
   *
   * @param checked whether the photo and the result are checked
   */
  public void submit(
      final Poster poster, final Style style, final byte[] photo, final boolean checked) {
    jobs.put(poster.id(), new Job(Stage.WAITING, null));
    final Safety look = checked ? safety : null;
    if (look != null || Catalog.kind(style).painted()) {
      worker.execute(() -> make(poster, style, photo, look));
    } else {
      make(poster, style, photo, look);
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

  private void make(
      final Poster poster, final Style style, final byte[] photo, final @Nullable Safety look) {
    jobs.put(poster.id(), new Job(Stage.PAINTING, null));
    final long start = System.nanoTime();
    try {
      if (look != null) look.photo(photo);
      final Kind kind = Catalog.kind(style);
      final byte[] painted =
          switch (kind.id()) {
            case Kind.STRIP -> strip(poster, photo, look);
            case Kind.AGES -> ages(poster, photo, look);
            default ->
                kind.painted()
                    ? seen(
                        look,
                        art.paint(
                            Catalog.prompt(
                                style,
                                poster.people(),
                                poster.pet(),
                                poster.animals(),
                                poster.hats(),
                                poster.about(),
                                poster.age()),
                            photo,
                            kind.wide()))
                    // The photo itself with an effect: it was looked at above.
                    : Effects.apply(kind.id(), photo, art.longSide(), poster.id().hashCode());
          };
      store.save(poster, painted, Sheet.of(painted, style, poster));
      jobs.remove(poster.id());
      log.info(
          "Poster {} ({}) made in {} s",
          poster.id(),
          style.id(),
          (System.nanoTime() - start) / 1_000_000_000L);
    } catch (Safety.Refused e) {
      // The photo or what was painted from it can't be shown: nothing is kept, the maker is told.
      log.warn("Poster {} refused -- {}", poster.id(), e.getMessage());
      jobs.put(poster.id(), new Job(Stage.FAILED, e.getMessage()));
    } catch (IOException | RuntimeException e) {
      // Whatever went wrong, the maker is told and the line moves on.
      fail(poster, e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      fail(poster, e);
    }
  }

  /** A photo booth strip: one small square painting for each face. */
  private byte[] strip(final Poster poster, final byte[] photo, final @Nullable Safety look)
      throws IOException, InterruptedException {
    final List<byte[]> frames = new ArrayList<>();
    for (final String face : Catalog.FACES) {
      frames.add(
          seen(
              look,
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
                  FRAME_SIDE)));
    }
    return Montage.strip(frames);
  }

  /** A sheet of ages: the photo, then the same people painted older three times. */
  private byte[] ages(final Poster poster, final byte[] photo, final @Nullable Safety look)
      throws IOException, InterruptedException {
    final List<BufferedImage> pictures = new ArrayList<>();
    final List<String> labels = new ArrayList<>();
    pictures.add(Effects.load(photo, art.longSide()));
    labels.add("Now");
    for (final int age : Catalog.later(poster.age())) {
      pictures.add(
          Montage.read(
              seen(
                  look,
                  art.paint(
                      Catalog.aged(
                          poster.people(), poster.pet(), poster.animals(), age, poster.about()),
                      photo,
                      PANEL_WIDTH,
                      PANEL_HEIGHT))));
      labels.add("About " + age);
    }
    return Montage.ages(pictures, labels);
  }

  /** A painted picture, looked at first when its maker's pictures are checked. */
  private static byte[] seen(final @Nullable Safety look, final byte[] painted)
      throws Safety.Refused, InterruptedException {
    if (look != null) look.result(painted);
    return painted;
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
