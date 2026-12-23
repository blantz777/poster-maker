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
 * A kind of poster: what the picture model is asked for, and how the words are lettered on it.
 *
 * @param id its id in requests
 * @param label its name on the page
 * @param emoji a picture for its button
 * @param kind the kind of poster, as it follows "in the style of" ("a western film poster")
 * @param place the background, as it follows "to" ("a dusty frontier town at sunset")
 * @param clothes what the people wear below the neck ("long duster coats")
 * @param drawn whether the people are redrawn (a cartoon, an illustration) instead of kept as
 *     photographed
 * @param font the title's font family (a missing one falls back to Java's default sans serif)
 * @param italic whether the title leans
 * @param upper whether the title is set in capitals
 * @param color the title's colour, 0xRRGGBB
 * @param titleBelow whether the title sits at the foot of the poster instead of its head. Every
 *     style has it at the foot since 2026-12-14: the picture is framed close, so the heads are
 *     where a title at the head would be
 */
public record Style(
    String id,
    String label,
    String emoji,
    String kind,
    String place,
    String clothes,
    boolean drawn,
    String font,
    boolean italic,
    boolean upper,
    int color,
    boolean titleBelow) {}
