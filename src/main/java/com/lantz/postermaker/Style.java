package com.lantz.postermaker;

/**
 * A kind of poster: what the picture model is asked for, and how the words are lettered on it.
 *
 * @param id its id in requests
 * @param label its name on the page
 * @param emoji a picture for its button
 * @param intro the kind of poster, ending in the word before who is in it ("... starring")
 * @param scene where "they" are and what they wear, as a sentence
 * @param font the title's font family (a missing one falls back to Java's default sans serif)
 * @param italic whether the title leans
 * @param upper whether the title is set in capitals
 * @param color the title's colour, 0xRRGGBB
 * @param titleBelow whether the title sits at the foot of the poster instead of its head
 */
public record Style(
    String id,
    String label,
    String emoji,
    String intro,
    String scene,
    String font,
    boolean italic,
    boolean upper,
    int color,
    boolean titleBelow) {}
