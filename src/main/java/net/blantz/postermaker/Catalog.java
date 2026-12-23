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

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** The kinds of picture and of poster on offer, and the picture model's prompt for each. */
public final class Catalog {

  /** Kept out of every picture: the app letters the words itself, spelled as typed. */
  static final String NO_WORDS =
      "The picture has no text, no letters, no title, no captions, no logos and no watermark.";

  /** How the people are framed: close, since larger faces keep more of the likeness. */
  static final String FRAMING = "A close portrait from the chest up, the faces large.";

  /** The most people a photo may be said to have; this many means "a group". */
  public static final int MAX_PEOPLE = 5;

  private static final List<String> COUNTS = List.of("", "", "two", "three", "four");

  static final String HATS = ", and the same hat on anyone who wears one";

  private static final List<Style> STYLES =
      List.of(
          new Style(
              "action",
              "Action thriller",
              "🕶️",
              "a cinematic action thriller film poster",
              "a rain-soaked neon city street at night with dramatic rim light",
              "dark coats",
              false,
              "Impact",
              false,
              true,
              0xFFFFFF,
              true),
          new Style(
              "romcom",
              "Romantic comedy",
              "💕",
              "a bright romantic comedy film poster",
              "a charming old European street at golden hour in warm colours",
              "light linen shirts",
              false,
              "Georgia",
              true,
              false,
              0xFFE066,
              true),
          new Style(
              "scifi",
              "Science fiction",
              "🚀",
              "an epic science fiction film poster",
              "an alien planet with two moons and a distant starship in cool blue light",
              "sleek space suits",
              false,
              "Futura",
              false,
              true,
              0x7FE7FF,
              true),
          new Style(
              "western",
              "Western",
              "🤠",
              "a western film poster in rich colour",
              "a dusty frontier town at sunset in warm golden light",
              "long duster coats and neckerchiefs",
              false,
              "American Typewriter",
              false,
              true,
              0xF2D9A0,
              true),
          new Style(
              "fantasy",
              "Fantasy adventure",
              "🐉",
              "an epic fantasy adventure film poster",
              "a castle on a cliff among misty mountains in golden light",
              "travelling cloaks and leather armour",
              false,
              "Baskerville",
              false,
              true,
              0xF4D58D,
              true),
          new Style(
              "hero",
              "Superhero",
              "🦸",
              "a bold superhero film poster",
              "a city skyline far below at dawn",
              "colourful hero suits and capes",
              false,
              "Impact",
              true,
              true,
              0xFFD23F,
              true),
          new Style(
              "cartoon",
              "Animated family film",
              "🎈",
              "a cheerful 3D animated family film poster in the style of a modern computer-animated feature",
              "a sunny colourful town",
              "bright friendly clothes",
              true,
              "Chalkboard SE",
              false,
              false,
              0xFFFFFF,
              true),
          new Style(
              "travel",
              "Vintage travel poster",
              "🧳",
              "a vintage 1930s travel poster, a flat retro illustration with bold simple shapes and soft grain",
              "a seaside coast with a lighthouse",
              "holiday clothes",
              true,
              "Futura",
              false,
              true,
              0xFFF3D6,
              true),
          new Style(
              "concert",
              "Concert poster",
              "🎸",
              "a loud rock concert poster",
              "a stage under crossing spotlights with haze and a cheering crowd",
              "rock-star stage clothes",
              false,
              "Impact",
              false,
              true,
              0xFF5FA2,
              true),
          new Style(
              "magazine",
              "Magazine cover",
              "📰",
              "a glossy magazine cover",
              "a clean pale studio backdrop in soft light",
              "elegant clothes",
              false,
              "Didot",
              false,
              true,
              0xFFFFFF,
              true));

  /** The youngest and the oldest age a person may be shown at. */
  public static final int AGE_MIN = 5;

  public static final int AGE_MAX = 100;

  /** The oldest the people may be now for a sheet of ages: it needs room to grow older. */
  public static final int NOW_MAX = 85;

  /** The oldest age a sheet of ages shows. */
  static final int OLDEST = 95;

  /** How many older pictures a sheet of ages has beside the photo. */
  static final int LATER = 3;

  /** The faces pulled in a photo booth strip, first at the top. */
  static final List<String> FACES =
      List.of(
          "a wide happy grin",
          "a surprised look with raised eyebrows and an open mouth",
          "a silly face with the tongue stuck out",
          "a big laugh with the eyes nearly shut");

  private static final List<Kind> KINDS =
      List.of(
          new Kind(Kind.POSTER, "Poster", "🎬", false, true, ""),
          new Kind("portrait", "Painted portrait", "🖼️", false, true, ""),
          new Kind(Kind.WATERCOLOUR, "Watercolour portrait", "🎨", false, true, ""),
          new Kind("mugshot", "Mug shot", "🚔", false, true, ""),
          new Kind(
              Kind.COLOUR,
              "Colour by number",
              "🖍️",
              false,
              true,
              "A page to print and colour in, with numbered areas, a list of crayons and the"
                  + " answer. Only a title is printed on it."),
          new Kind("postcard", "Postcard", "🏖️", true, true, ""),
          new Kind(
              "oldphoto",
              "Old photograph",
              "📜",
              false,
              true,
              "A studio photograph of the 1890s. Faces drift a little more here than on a"
                  + " poster."),
          new Kind(
              Kind.AGE,
              "Another age",
              "⏳",
              false,
              true,
              "Older works well. Younger is a guess: the painter has never seen that face."),
          new Kind(
              Kind.AGES,
              "Through the years",
              "🕰️",
              false,
              true,
              "The photo beside three older pictures. Three are painted for this, so it takes a"
                  + " few minutes."),
          new Kind(
              Kind.STRIP,
              "Photo booth strip",
              "📸",
              false,
              true,
              "Four pictures with four faces. Four are painted for this, so it takes a few"
                  + " minutes."),
          new Kind(
              "bw",
              "Black and white",
              "⚫",
              false,
              false,
              "Made from the photo itself, at once: no painting, so the faces are exactly"
                  + " yours."),
          new Kind(
              "negative",
              "Negative",
              "🎞️",
              false,
              false,
              "Made from the photo itself, at once: light and dark, and every colour, swapped."),
          new Kind(
              "puzzle",
              "Unfinished puzzle",
              "🧩",
              false,
              false,
              "Made from the photo itself, at once: a jigsaw with a few pieces still missing."));

  /** How the kinds other than the poster are painted and lettered; their ids are the kinds'. */
  private static final List<Style> SPECIALS =
      List.of(
          new Style(
              "portrait",
              "Painted portrait",
              "🖼️",
              "a classical oil portrait with visible brushwork and warm light",
              "a dark painted studio backdrop",
              "formal dark clothes",
              false,
              "Baskerville",
              false,
              false,
              0xF4E9D0,
              true),
          // Redrawn, not kept: asked to keep the heads and change the rest, the painter moved a
          // dog in front of its owner; asked to redraw the photo, it kept the photo as composed.
          new Style(
              Kind.WATERCOLOUR,
              "Watercolour portrait",
              "🎨",
              "a hand-painted watercolour portrait on textured paper, with wet washes, soft edges"
                  + " and visible brush strokes",
              "soft washes of pale colour fading into white paper",
              "loosely brushed everyday clothes",
              true,
              "Baskerville",
              true,
              false,
              0xFFF8E7,
              true),
          new Style(
              Kind.COLOUR,
              "Colour by number",
              "🖍️",
              "a flat vector cartoon for a children's colouring book: bold simple shapes with clean"
                  + " black outlines, each filled with one solid flat colour from a small palette"
                  + " of bright colours, with no shading, no gradients and no texture",
              "the photo's own, simplified to a few large flat shapes",
              "what they wear in the photo, in flat colours",
              true,
              "Helvetica Neue",
              false,
              false,
              0x2E2E2E,
              true),
          new Style(
              "mugshot",
              "Mug shot",
              "🚔",
              "a police booking photograph in harsh flat flash light, facing the camera squarely",
              "a booking room wall with horizontal height lines",
              "plain crumpled everyday clothes",
              false,
              "Courier New",
              false,
              true,
              0xFFFFFF,
              true),
          new Style(
              "postcard",
              "Postcard",
              "🏖️",
              "a colourful vintage holiday postcard",
              "a sunny seaside promenade with palm trees and a blue sea",
              "bright holiday shirts",
              false,
              "Georgia",
              true,
              false,
              0xFFF3D6,
              true),
          new Style(
              "oldphoto",
              "Old photograph",
              "📜",
              "a faded sepia cabinet card photograph from the 1890s, with soft focus, scratches"
                  + " and worn edges",
              "a painted photographer's studio backdrop of the 1890s",
              "Victorian clothes with high collars",
              false,
              "Baskerville",
              false,
              false,
              0xF4E9D0,
              true),
          plain(Kind.AGE, "Another age", "⏳"),
          plain(Kind.AGES, "Through the years", "🕰️"),
          plain(Kind.STRIP, "Photo booth strip", "📸"),
          plain("bw", "Black and white", "⚫"),
          plain("negative", "Negative", "🎞️"),
          plain("puzzle", "Unfinished puzzle", "🧩"));

  private Catalog() {}

  /** A style that only letters: its picture is not described by a place and clothes. */
  private static Style plain(final String id, final String label, final String emoji) {
    return new Style(
        id, label, emoji, "", "", "", false, "Helvetica Neue", false, false, 0xFFFFFF, true);
  }

  /** Every poster style, in the page's order. */
  public static List<Style> styles() {
    return STYLES;
  }

  /** Every kind of picture, in the page's order; the poster first. */
  public static List<Kind> kinds() {
    return KINDS;
  }

  /** The style with an id: a poster style, or the style of another kind. */
  public static Optional<Style> style(final String id) {
    return java.util.stream.Stream.concat(STYLES.stream(), SPECIALS.stream())
        .filter(s -> s.id().equals(id))
        .findFirst();
  }

  /** The kind a style belongs to: its own, or the poster for a poster style. */
  public static Kind kind(final Style style) {
    return KINDS.stream().filter(k -> k.id().equals(style.id())).findFirst().orElse(KINDS.get(0));
  }

  /**
   * Whose heads the picture keeps: "this person's head", "both people's heads", "all three people's
   * heads", "everyone's heads".
   *
   * @param people how many people the photo shows, 1 to {@link #MAX_PEOPLE} (which means more)
   */
  static String heads(final int people) {
    if (people <= 1) return "this person's head";
    if (people == 2) return "both people's heads";
    return people >= MAX_PEOPLE
        ? "everyone's heads"
        : "all " + COUNTS.get(people) + " people's heads";
  }

  /**
   * Who is in the picture: the photo's people, all of them and nobody else. Saying how many there
   * are is what keeps the model from adding or dropping someone.
   *
   * @param people how many people the photo shows
   */
  static String who(final int people) {
    if (people <= 1) return "exactly this one person and nobody else";
    return "exactly these "
        + (people >= MAX_PEOPLE ? "" : COUNTS.get(people) + " ")
        + "people and nobody else";
  }

  /** The animals a photo may be said to have; "pet" is any other animal. */
  public static final List<String> ANIMALS = List.of("dog", "cat", "bird", "pet");

  /** The most animals a photo may be said to have; this many means "several". */
  public static final int MAX_ANIMALS = 3;

  /**
   * The photo's animals in words: "the dog" and "this one dog", "the two cats" and "these two
   * cats", "the birds" and "these birds".
   *
   * @param animal one of {@link #ANIMALS}
   * @param count how many, 1 to {@link #MAX_ANIMALS} (which means more)
   * @param these whether they are pointed at ("this one dog") or just named ("the dog")
   */
  static String animals(final String animal, final int count, final boolean these) {
    final String noun = "pet".equals(animal) ? "animal" : animal;
    if (count <= 1) return (these ? "this one " : "the ") + noun;
    return (these ? "these " : "the ") + (count >= MAX_ANIMALS ? "" : "two ") + noun + "s";
  }

  /** What covers an animal, which is what makes it this animal and not another. */
  private static String coat(final String animal) {
    return switch (animal) {
      case "bird" -> "feathers";
      case "pet" -> "coat";
      default -> "fur";
    };
  }

  /**
   * What the picture model is asked to paint, for people alone.
   *
   * @param style the kind of poster
   * @param people how many people the photo shows
   * @param hats whether someone in the photo wears a hat that should stay on
   * @param about what the maker wants brought out; empty for nothing
   */
  public static String prompt(
      final Style style, final int people, final boolean hats, final String about) {
    return prompt(style, people, "", 0, hats, about, 0);
  }

  /** What the picture model is asked to paint, for people and animals at the age they are. */
  public static String prompt(
      final Style style,
      final int people,
      final String animal,
      final int count,
      final boolean hats,
      final String about) {
    return prompt(style, people, animal, count, hats, about, 0);
  }

  /**
   * Who the picture shows: the people, the animals, or both, and nobody else.
   *
   * @param people how many people the photo shows
   * @param animal the kind of animal in the photo; empty for none
   * @param count how many of them
   */
  static String shown(final int people, final String animal, final int count) {
    if (animal.isEmpty()) return who(people);
    if (people <= 0) return "exactly " + animals(animal, count, true) + " and nobody else";
    return who(people).replace(" and nobody else", "")
        + " and "
        + animals(animal, count, true)
        + ", and nobody else";
  }

  /**
   * The ages a sheet of ages shows after the photo: {@link #LATER} of them, evenly from now to
   * {@link #OLDEST}.
   *
   * @param now how old the people are in the photo, at most {@link #NOW_MAX}
   */
  public static List<Integer> later(final int now) {
    final List<Integer> ages = new ArrayList<>();
    for (int k = 1; k <= LATER; k++) ages.add(now + Math.round((OLDEST - now) * k / (float) LATER));
    return ages;
  }

  /**
   * The prompt for one frame of a photo booth strip: the photo's people as they are, pulling a face
   * in front of the booth's curtain.
   *
   * @param face the face they pull, one of {@link #FACES}
   */
  public static String booth(
      final int people,
      final String animal,
      final int count,
      final boolean hats,
      final String about,
      final String face) {
    final boolean pets = !animal.isEmpty();
    final String kept =
        people <= 0
            ? animals(animal, count, false)
            : heads(people) + (pets ? " and " + animals(animal, count, false) : "");
    // Whose face changes is said, and that an animal beside them stays: "the expression" alone
    // gave a second dog for the person, or the two in one, in 3 frames of 12; this in 0 of 8.
    final String whose =
        people <= 0
            ? "the expression"
            : people == 1 ? "the person's expression" : "the people's expressions";
    final String stays =
        pets && people > 0
            ? ", while "
                + animals(animal, count, false)
                + (count <= 1 ? " stays as it is" : " stay as they are")
            : "";
    return "Keep "
        + kept
        + " exactly as they are in the photo: the same faces and the same hair"
        + (pets ? ", and the same " + coat(animal) + ", markings and colours on each animal" : "")
        + (hats ? HATS : "")
        + ". Nothing is added to or taken off anyone's head or face. The picture shows "
        + shown(people, animal, count)
        + ". Change only "
        + whose
        + ", to "
        + face
        + stays
        + ", and the background, to the pleated curtain of a photo booth, in harsh flat flash"
        + " light, in the style of a black-and-white photo booth picture. "
        + (about.isEmpty() ? "" : about + (about.endsWith(".") ? " " : ". "))
        + "A close portrait from the shoulders up, the faces large, looking into the camera. "
        + NO_WORDS;
  }

  /**
   * The prompt that shows the photo's people at another age. Everything else stays as photographed,
   * so nothing is said of a place or clothes.
   */
  static String aged(
      final int people, final String animal, final int count, final int age, final String about) {
    final boolean one = people <= 1;
    return "Show "
        + (one ? "the person" : "each person")
        + " in this photo as they would look at about "
        + age
        + " years old: clearly the same "
        + (one ? "person" : "people")
        + ", with the same face shape, nose, eyes and expression, but with the skin, hair and"
        + " build of someone that age. Everything else stays as it is in the photo: the clothes"
        + " and the background"
        + (animal.isEmpty() ? "" : ", and " + animals(animal, count, false))
        + ". The picture shows "
        + shown(people, animal, count)
        + ". "
        + (about.isEmpty() ? "" : about + (about.endsWith(".") ? " " : ". "))
        + NO_WORDS;
  }

  /**
   * What the picture model is asked to paint. The heads come first and are kept as photographed,
   * hats included: a model left to take a hat off invents the hair under it, and with it a
   * different face. Glasses are never named, since naming them puts a pair on everyone (trials,
   * 2026-12-14). Only the background and the clothes change.
   *
   * <p>An animal has to be named, with how many: the model leaves out whatever "exactly this one
   * person and nobody else" does not cover, and a dog and a parrot both went that way (trial,
   * 2026-12-14). An animal alone is dressed in the style's clothes.
   *
   * @param style the kind of poster
   * @param people how many people the photo shows; 0 for none when it shows an animal (and, for a
   *     poster kept before animals were asked about, one person)
   * @param animal the kind of animal in the photo, one of {@link #ANIMALS}; empty for none
   * @param count how many of them, 1 to {@link #MAX_ANIMALS}
   * @param hats whether someone in the photo wears a hat that should stay on. Said only then:
   *     naming hats where there are none puts one on somebody. Said plainly: adding "nobody else
   *     gets a hat" took the hat off its wearer three times in three
   * @param about what the maker wants brought out; empty for nothing
   * @param age the age to show the people at, for the kind {@link Kind#AGE}; otherwise unused
   */
  public static String prompt(
      final Style style,
      final int people,
      final String animal,
      final int count,
      final boolean hats,
      final String about,
      final int age) {
    if (Kind.AGE.equals(style.id())) return aged(people, animal, count, age, about);
    final String hat = hats ? HATS : "";
    final boolean pets = !animal.isEmpty();
    final boolean alone = pets && people <= 0;
    // Who is kept, and who the picture shows: the people, the animals, or both.
    final String kept =
        alone
            ? animals(animal, count, false)
            : heads(people) + (pets ? " and " + animals(animal, count, false) : "");
    final String shown = shown(people, animal, count);
    final String same =
        pets ? ", and the same " + coat(animal) + ", markings and colours on each animal" : "";
    final String start =
        style.drawn()
            ? "Redraw the photo as "
                + style.kind()
                + ". It shows "
                + shown
                + ", drawn in that style and still clearly themselves: the same face shapes,"
                + " expressions, hair and facial hair"
                + same
                + hat
                + ". The background is "
                + style.place()
                + " and they wear "
                + style.clothes()
                + "."
            : "Keep "
                + kept
                + " exactly as they are in the photo: the same faces, the same expressions and"
                + " the same hair"
                + same
                + hat
                + ". Nothing is added to or taken off anyone's head or face. The picture shows "
                + shown
                + ". Change only the background, to "
                + style.place()
                + ", and "
                + (pets ? "what they wear" : "the clothes below the neck")
                + ", to "
                + style.clothes()
                + ", in the style of "
                + style.kind()
                + ".";
    return start
        + " "
        + (about.isEmpty() ? "" : about + (about.endsWith(".") ? " " : ". "))
        + FRAMING
        + " "
        + NO_WORDS;
  }
}
