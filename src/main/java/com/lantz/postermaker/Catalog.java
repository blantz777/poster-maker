package com.lantz.postermaker;

import java.util.List;
import java.util.Optional;

/** The kinds of poster on offer, and the picture model's prompt for each. */
public final class Catalog {

  /** Kept out of every picture: the app letters the words itself, spelled as typed. */
  static final String NO_WORDS =
      "The picture has no text, no letters, no title, no captions, no logos and no watermark."
          + " They are framed from the waist up with their heads in the middle of the"
          + " picture; a calm, plain background fills the top quarter and the bottom fifth.";

  /** The most people a photo may be said to have; this many means "a group". */
  public static final int MAX_PEOPLE = 5;

  private static final List<String> COUNTS = List.of("", "", "two", "three", "four");

  private static final List<Style> STYLES =
      List.of(
          new Style(
              "action",
              "Action thriller",
              "🕶️",
              "A cinematic action thriller film poster starring",
              "They stand in a rain-soaked neon city street at night, wearing dark"
                  + " coats, with dramatic rim light and high contrast.",
              "Impact",
              false,
              true,
              0xFFFFFF,
              false),
          new Style(
              "romcom",
              "Romantic comedy",
              "💕",
              "A bright romantic comedy film poster starring",
              "They laugh in a charming old European street at golden hour, in warm" + " colours.",
              "Georgia",
              true,
              false,
              0xFFE066,
              false),
          new Style(
              "scifi",
              "Science fiction",
              "🚀",
              "An epic science fiction film poster starring",
              "They stand on an alien planet with two moons and a distant starship,"
                  + " wearing sleek space suits without helmets, in cool blue light.",
              "Futura",
              false,
              true,
              0x7FE7FF,
              false),
          new Style(
              "western",
              "Western",
              "🤠",
              "A western film poster in rich colour starring",
              "They stand bare-headed in a dusty frontier town at sunset, wearing long"
                  + " duster coats and holding their cowboy hats, in warm golden light.",
              "American Typewriter",
              false,
              true,
              0xF2D9A0,
              true),
          new Style(
              "fantasy",
              "Fantasy adventure",
              "🐉",
              "An epic fantasy adventure film poster starring",
              "They stand before a castle on a cliff among misty mountains, wearing"
                  + " travelling cloaks and leather armour, in golden light.",
              "Baskerville",
              false,
              true,
              0xF4D58D,
              true),
          new Style(
              "hero",
              "Superhero",
              "🦸",
              "A bold superhero film poster starring",
              "They strike heroic poses high above a city skyline at dawn, wearing"
                  + " colourful hero suits and capes.",
              "Impact",
              true,
              true,
              0xFFD23F,
              false),
          new Style(
              "cartoon",
              "Animated family film",
              "🎈",
              "A cheerful 3D animated family film poster, in the style of a modern"
                  + " computer-animated feature, starring cartoon versions of",
              "They are in a sunny colourful town, friendly and still clearly" + " themselves.",
              "Chalkboard SE",
              false,
              false,
              0xFFFFFF,
              false),
          new Style(
              "travel",
              "Vintage travel poster",
              "🧳",
              "A vintage 1930s travel poster, a flat retro illustration with bold"
                  + " simple shapes and soft grain, showing",
              "They stroll along a seaside coast with a lighthouse.",
              "Futura",
              false,
              true,
              0xFFF3D6,
              true),
          new Style(
              "concert",
              "Concert poster",
              "🎸",
              "A loud rock concert poster starring",
              "They perform on stage under crossing spotlights with haze and a cheering"
                  + " crowd below.",
              "Impact",
              false,
              true,
              0xFF5FA2,
              true),
          new Style(
              "magazine",
              "Magazine cover",
              "📰",
              "A glossy magazine cover portrait of",
              "They pose in elegant clothes in soft studio light before a clean pale"
                  + " backdrop.",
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
   * Who is in the picture: the photo's people, all of them and nobody else. Saying how many there
   * are is what keeps the model from adding or dropping someone.
   *
   * @param people how many people the photo shows, 1 to {@link #MAX_PEOPLE} (which means more)
   */
  static String who(final int people) {
    final String keeping = " face, hair, skin tone, age and build they have in the photo.";
    if (people <= 1) {
      return " the person from the photo: exactly this one person and nobody else, keeping the"
          + keeping;
    }
    final String these =
        people >= MAX_PEOPLE
            ? " the group of people from the photo: exactly these people"
            : " the "
                + COUNTS.get(people)
                + " people from the photo: exactly these "
                + COUNTS.get(people)
                + " people";
    return these + " and nobody else, side by side, each keeping the" + keeping;
  }

  /**
   * What the picture model is asked to paint.
   *
   * @param style the kind of poster
   * @param people how many people the photo shows
   * @param about what the maker wants brought out; empty for nothing
   */
  public static String prompt(final Style style, final int people, final String about) {
    return style.intro()
        + who(people)
        + " "
        + style.scene()
        + " "
        + (about.isEmpty() ? "" : about + (about.endsWith(".") ? " " : ". "))
        + NO_WORDS;
  }
}
