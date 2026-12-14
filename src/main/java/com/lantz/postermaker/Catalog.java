package com.lantz.postermaker;

import java.util.List;
import java.util.Optional;

/** The kinds of poster on offer, and the picture model's prompt for each. */
public final class Catalog {

  /** Kept out of every picture: the app letters the words itself, spelled as typed. */
  static final String NO_WORDS =
      "The picture has no text, no letters, no title, no captions, no logos and no watermark.";

  /** Where the people sit, so that the lettering has room above and below them. */
  static final String FRAMING =
      "They are framed from the waist up with the faces large and the heads in the middle of the"
          + " picture; open background fills the top quarter.";

  /** The most people a photo may be said to have; this many means "a group". */
  public static final int MAX_PEOPLE = 5;

  private static final List<String> COUNTS = List.of("", "", "two", "three", "four");

  private static final String HATS =
      ", and the same hat on anyone who wears one in the photo; nobody else gets a hat";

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
              false),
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
              false),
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
              false),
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
              false),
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
              false),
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
              false));

  private Catalog() {}

  /** Every style, in the page's order. */
  public static List<Style> styles() {
    return STYLES;
  }

  /** The style with an id. */
  public static Optional<Style> style(final String id) {
    return STYLES.stream().filter(s -> s.id().equals(id)).findFirst();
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

  /**
   * What the picture model is asked to paint. The heads come first and are kept as photographed,
   * hats included: a model left to take a hat off invents the hair under it, and with it a
   * different face. Glasses are never named, since naming them puts a pair on everyone (trials,
   * 2026-12-14). Only the background and the clothes below the neck change.
   *
   * @param style the kind of poster
   * @param people how many people the photo shows
   * @param hats whether someone in the photo wears a hat that should stay on. Said only then:
   *     naming hats where there are none puts one on somebody
   * @param about what the maker wants brought out; empty for nothing
   */
  public static String prompt(
      final Style style, final int people, final boolean hats, final String about) {
    final String hat = hats ? HATS : "";
    final String start =
        style.drawn()
            ? "Redraw the photo as "
                + style.kind()
                + ". It shows "
                + who(people)
                + ", drawn in that style and still clearly themselves: the same face shapes,"
                + " expressions, hair and facial hair"
                + hat
                + ". The background is "
                + style.place()
                + " and they wear "
                + style.clothes()
                + "."
            : "Keep "
                + heads(people)
                + " exactly as they are in the photo: the same faces, the same expressions and"
                + " the same hair"
                + hat
                + ". Nothing is added to or taken off anyone's head or face. The picture shows "
                + who(people)
                + ". Change only the background, to "
                + style.place()
                + ", and the clothes below the neck, to "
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
