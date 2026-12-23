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

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * A poster as kept.
 *
 * @param id its id
 * @param style the kind of poster ({@link Style#id()})
 * @param title the big words
 * @param tagline the line under or over them; empty for none
 * @param credit the small line at the very foot ("A film by ..."); empty for none
 * @param people how many people the photo showed (0 for none beside an animal, and for a poster
 *     kept before this was asked)
 * @param animal the kind of animal the photo showed ({@link Catalog#ANIMALS}); empty or missing for
 *     none
 * @param animals how many of them
 * @param hats whether someone in the photo wore a hat that was to stay on
 * @param age the age the people were to be shown at, for the kind "another age"; 0 otherwise
 * @param about what the maker asked the picture to bring out; empty for nothing
 * @param created when it was asked for
 * @param unlisted whether its maker kept it off the wall: listed to its maker and the owner only,
 *     though anyone given its link can open it; false for a poster kept before this was asked
 */
public record Poster(
    String id,
    String style,
    String title,
    String tagline,
    String credit,
    int people,
    @Nullable String animal,
    int animals,
    boolean hats,
    int age,
    String about,
    Instant created,
    boolean unlisted) {

  /** A poster on the wall. */
  public Poster(
      final String id,
      final String style,
      final String title,
      final String tagline,
      final String credit,
      final int people,
      final @Nullable String animal,
      final int animals,
      final boolean hats,
      final int age,
      final String about,
      final Instant created) {
    this(
        id, style, title, tagline, credit, people, animal, animals, hats, age, about, created,
        false);
  }

  /** The same poster with other words. */
  public Poster worded(final String newTitle, final String newTagline, final String newCredit) {
    return new Poster(
        id,
        style,
        newTitle,
        newTagline,
        newCredit,
        people,
        animal,
        animals,
        hats,
        age,
        about,
        created,
        unlisted);
  }

  /** The kind of animal the photo showed; empty for none, also for a poster kept before animals. */
  public String pet() {
    return animal == null ? "" : animal;
  }
}
