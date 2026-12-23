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

/**
 * A kind of picture made from a photo: a poster (in one of the poster styles), a portrait, a mug
 * shot, a black-and-white print, ...
 *
 * @param id its id in requests; for every kind but the poster it is also the id of its {@link
 *     Style}
 * @param label its name on the page
 * @param emoji a picture for its button
 * @param wide whether the picture lies on its side (a postcard) instead of standing
 * @param painted whether the picture model paints it; when not, the app makes it from the photo
 *     itself, at once
 * @param hint a line for the page, shown when the kind is chosen; empty for none
 */
public record Kind(
    String id, String label, String emoji, boolean wide, boolean painted, String hint) {

  /** The poster, the one kind whose style the maker picks and whose title is required. */
  public static final String POSTER = "poster";

  /** The kind that shows people at another age. */
  public static final String AGE = "age";

  /** A photo booth strip: four pictures, one under the other. */
  public static final String STRIP = "strip";

  /** The photo beside three pictures of the same people, older each time. */
  public static final String AGES = "ages";

  /** A watercolour: its words go under it, on the paper, not across it. */
  public static final String WATERCOLOUR = "watercolour";

  /** A page to colour by number, cut from a flat-coloured painting; its answer comes with it. */
  public static final String COLOUR = "colour";

  /** Whether this is the poster. */
  public boolean poster() {
    return POSTER.equals(id);
  }
}
