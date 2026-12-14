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
              // The picture is framed close: a title at the head would cover the faces.
              assertThat(s.titleBelow()).isTrue();
              assertThat(s.kind()).matches("an? [a-z0-9].*[a-z]");
              assertThat(s.place()).matches("an? [a-z].*[a-z]");
              assertThat(s.clothes()).matches("[a-z].*[a-z]");
              // Naming glasses puts a pair on everyone; taking a hat off costs the likeness.
              assertThat(Catalog.prompt(s, 2, false, ""))
                  .doesNotContain("glasses", "bare-headed", "helmet", " hat")
                  .contains("exactly these two people");
              assertThat(Catalog.prompt(s, 2, true, ""))
                  .contains(", and the same hat on anyone who wears one.")
                  .doesNotContain("nobody else gets");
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
    assertThat(Catalog.who(1)).isEqualTo("exactly this one person and nobody else");
    assertThat(Catalog.who(0)).isEqualTo(Catalog.who(1));
    assertThat(Catalog.who(2)).isEqualTo("exactly these two people and nobody else");
    assertThat(Catalog.who(3)).isEqualTo("exactly these three people and nobody else");
    assertThat(Catalog.who(4)).isEqualTo("exactly these four people and nobody else");
    assertThat(Catalog.who(5))
        .isEqualTo("exactly these people and nobody else")
        .isEqualTo(Catalog.who(6));
    assertThat(Catalog.heads(0)).isEqualTo("this person's head").isEqualTo(Catalog.heads(1));
    assertThat(Catalog.heads(2)).isEqualTo("both people's heads");
    assertThat(Catalog.heads(3)).isEqualTo("all three people's heads");
    assertThat(Catalog.heads(4)).isEqualTo("all four people's heads");
    assertThat(Catalog.heads(5)).isEqualTo("everyone's heads").isEqualTo(Catalog.heads(9));
  }

  @Test
  void aPhotographicPromptKeepsTheHeadsAndChangesOnlyTheRest() {
    final Style style = Catalog.style("western").orElseThrow();
    final String end = Catalog.FRAMING + " " + Catalog.NO_WORDS;
    assertThat(style.drawn()).isFalse();
    assertThat(Catalog.prompt(style, 2, false, ""))
        .isEqualTo(
            "Keep both people's heads exactly as they are in the photo: the same faces, the same"
                + " expressions and the same hair. Nothing"
                + " is added to or taken off anyone's head or face. The picture shows exactly"
                + " these two people and nobody else. Change only the background, to a dusty"
                + " frontier town at sunset in warm golden light, and the clothes below the neck,"
                + " to long duster coats and neckerchiefs, in the style of a western film poster"
                + " in rich colour. "
                + end)
        .contains("no text, no letters");
    assertThat(Catalog.prompt(style, 1, false, "They ride a tandem bicycle"))
        .startsWith("Keep this person's head exactly")
        .endsWith("in rich colour. They ride a tandem bicycle. " + end);
    assertThat(Catalog.prompt(style, 1, false, "At dusk."))
        .endsWith("in rich colour. At dusk. " + end);
    assertThat(Catalog.prompt(style, 1, true, ""))
        .startsWith(
            "Keep this person's head exactly as they are in the photo: the same faces, the same"
                + " expressions and the same hair, and the same hat on anyone who wears one."
                + " Nothing is added");
  }

  @Test
  void aDrawnPromptRedrawsThePeopleAsThemselves() {
    final Style style = Catalog.style("cartoon").orElseThrow();
    assertThat(style.drawn()).isTrue();
    assertThat(Catalog.styles().stream().filter(Style::drawn).map(Style::id))
        .containsExactly("cartoon", "travel");
    assertThat(Catalog.prompt(style, 3, false, "With a dog"))
        .isEqualTo(
            "Redraw the photo as "
                + style.kind()
                + ". It shows exactly these three people and nobody else, drawn in that style and"
                + " still clearly themselves: the same face shapes, expressions, hair and facial"
                + " hair. The background is a sunny"
                + " colourful town and they wear bright friendly clothes. With a dog. "
                + Catalog.FRAMING
                + " "
                + Catalog.NO_WORDS);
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
