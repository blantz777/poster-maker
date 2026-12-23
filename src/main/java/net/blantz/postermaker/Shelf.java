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
import java.util.List;
import net.blantz.appcommons.Makers;
import net.blantz.appcommons.Retention;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * What is kept, and for how long. Poster Maker is open to the outside for demonstrations: a picture
 * a visitor from outside made is safe for a day ({@link Keep#safeHours()}), then gives way when
 * room is needed for a new one, and goes after a week in any case. What the home network made is
 * kept until someone deletes it.
 */
@Component
public class Shelf {

  private static final Logger log = LoggerFactory.getLogger(Shelf.class);

  private final PosterStore store;
  private final Makers makers;
  private final Keep keep;
  private final Clock clock;

  /**
   * Creates the shelf.
   *
   * @param store the kept pictures
   * @param makers knows which were made from outside
   * @param keep how long they are kept
   */
  @Autowired
  public Shelf(final PosterStore store, final Makers makers, final Keep keep) {
    this(store, makers, keep, Clock.systemUTC());
  }

  Shelf(final PosterStore store, final Makers makers, final Keep keep, final Clock clock) {
    this.store = store;
    this.makers = makers;
    this.keep = keep;
    this.clock = clock;
  }

  /**
   * How long an outside picture is guaranteed, for the page to say.
   *
   * @return {@code poster-maker.keep.safe-hours}
   */
  public int safeHours() {
    return keep.safeHours();
  }

  /**
   * The pictures that may give way to a new one.
   *
   * @return the ids of the outside pictures past their guaranteed time, oldest first
   */
  public List<String> spare() {
    return keep.retention().spare(items(), clock.instant());
  }

  /**
   * Removes a kept picture and its maker.
   *
   * @param id the picture's id
   * @throws IOException if a file can't be deleted
   */
  public void drop(final String id) throws IOException {
    store.delete(id);
    makers.forget(id);
  }

  /** Every hour: the outside pictures kept as long as any is go. */
  @Scheduled(initialDelayString = "PT2M", fixedDelayString = "PT1H")
  public void sweep() {
    for (final String id : keep.retention().over(items(), clock.instant())) {
      try {
        drop(id);
        log.info("Shelf: picture {} is past its {} days", id, keep.longestDays());
      } catch (IOException e) {
        log.warn("Shelf: can't drop picture {} -- {}", id, e.toString());
      }
    }
  }

  private List<Retention.Item> items() {
    return store.all().stream()
        .map(p -> new Retention.Item(p.id(), p.created(), makers.outside(p.id()), null))
        .toList();
  }
}
