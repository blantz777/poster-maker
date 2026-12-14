package com.lantz.postermaker;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.GraphicsEnvironment;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CatalogTest {

  @Test
  void everyStyleHasItsOwnIdAndAScene() {
    assertThat(Catalog.styles()).hasSize(10);
    assertThat(Catalog.styles().stream().map(Style::id)).doesNotHaveDuplicates();
    assertThat(Catalog.styles())
        .allSatisfy(
            s -> {
              assertThat(s.label()).isNotBlank();
              assertThat(s.emoji()).isNotBlank();
              assertThat(s.intro()).matches("An? .*(starring|showing|of)$");
              assertThat(s.scene()).startsWith("They ").endsWith(".");
            });
  }

  @Test
  void findsAStyleById() {
    assertThat(Catalog.style("western").map(Style::label)).contains("Western");
    assertThat(Catalog.style("Western")).isEmpty();
    assertThat(Catalog.style("")).isEmpty();
  }

  @Test
  void thePromptSaysExactlyWhoIsInThePicture() {
    assertThat(Catalog.who(1))
        .isEqualTo(
            " the person from the photo: exactly this one person and nobody else, keeping the"
                + " face, hair, skin tone, age and build they have in the photo.");
    assertThat(Catalog.who(0)).isEqualTo(Catalog.who(1));
    assertThat(Catalog.who(2))
        .isEqualTo(
            " the two people from the photo: exactly these two people and nobody else, side by"
                + " side, each keeping the face, hair, skin tone, age and build they have in the"
                + " photo.");
    assertThat(Catalog.who(3)).contains("the three people", "these three people");
    assertThat(Catalog.who(4)).contains("the four people", "these four people");
    assertThat(Catalog.who(5))
        .startsWith(" the group of people from the photo: exactly these people and nobody else,")
        .isEqualTo(Catalog.who(6));
  }

  @Test
  void thePromptKeepsThePeopleAndLeavesOutWords() {
    final Style style = Catalog.style("western").orElseThrow();
    assertThat(Catalog.prompt(style, 2, ""))
        .isEqualTo(style.intro() + Catalog.who(2) + " " + style.scene() + " " + Catalog.NO_WORDS)
        .startsWith("A western film poster in rich colour starring the two people from the photo")
        .contains("no text, no letters");
    assertThat(Catalog.prompt(style, 1, "They ride a tandem bicycle"))
        .isEqualTo(
            style.intro()
                + Catalog.who(1)
                + " "
                + style.scene()
                + " They ride a tandem bicycle. "
                + Catalog.NO_WORDS);
    assertThat(Catalog.prompt(style, 1, "At dusk."))
        .contains(style.scene() + " At dusk. The picture");
  }

  @Test
  void theFontsAreOnesAMacHas() {
    final Set<String> families =
        Set.of(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
    // Elsewhere Java falls back to its own sans serif, so this only checks where they exist.
    if (families.contains("Impact")) {
      assertThat(Catalog.styles()).allSatisfy(s -> assertThat(families).contains(s.font()));
    }
  }
}
