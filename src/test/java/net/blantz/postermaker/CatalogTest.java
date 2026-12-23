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
  void namesThePhotosAnimals() {
    assertThat(Catalog.animals("dog", 1, false)).isEqualTo("the dog");
    assertThat(Catalog.animals("dog", 0, true)).isEqualTo("this one dog");
    assertThat(Catalog.animals("cat", 2, false)).isEqualTo("the two cats");
    assertThat(Catalog.animals("cat", 2, true)).isEqualTo("these two cats");
    assertThat(Catalog.animals("bird", 3, false)).isEqualTo("the birds");
    assertThat(Catalog.animals("pet", 3, true)).isEqualTo("these animals");
    assertThat(Catalog.animals("pet", 1, true)).isEqualTo("this one animal");
  }

  @Test
  void anAnimalIsNamedSoThatItIsNotLeftOut() {
    final Style style = Catalog.style("western").orElseThrow();
    // Without animals the prompt is the people's alone, word for word.
    assertThat(Catalog.prompt(style, 2, "", 0, true, "x"))
        .isEqualTo(Catalog.prompt(style, 2, true, "x"));
    assertThat(Catalog.prompt(style, 1, "dog", 1, false, ""))
        .startsWith(
            "Keep this person's head and the dog exactly as they are in the photo: the same"
                + " faces, the same expressions and the same hair, and the same fur, markings"
                + " and colours on each animal. Nothing is added to or taken off anyone's head"
                + " or face. The picture shows exactly this one person and this one dog, and"
                + " nobody else. Change only the background, to a dusty frontier town at sunset"
                + " in warm golden light, and what they wear, to long duster coats");
    assertThat(Catalog.prompt(style, 2, "bird", 2, true, ""))
        .contains(
            "Keep both people's heads and the two birds exactly",
            "the same feathers, markings and colours on each animal, and the same hat on anyone"
                + " who wears one. Nothing",
            "shows exactly these two people and these two birds, and nobody else.");
    // An animal on its own: nobody else is kept or shown.
    assertThat(Catalog.prompt(style, 0, "cat", 1, false, ""))
        .startsWith("Keep the cat exactly as they are in the photo")
        .contains("The picture shows exactly this one cat and nobody else. Change")
        .doesNotContain("person");
    assertThat(Catalog.prompt(style, 0, "pet", 3, false, ""))
        .contains("the same coat, markings", "exactly these animals and nobody else");
    final Style drawn = Catalog.style("cartoon").orElseThrow();
    assertThat(Catalog.prompt(drawn, 1, "cat", 1, false, ""))
        .contains(
            "It shows exactly this one person and this one cat, and nobody else, drawn in that"
                + " style",
            "hair and facial hair, and the same fur, markings and colours on each animal. The"
                + " background");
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

  @Test
  void offersTheKindsWithThePosterFirst() {
    assertThat(Catalog.kinds())
        .extracting(Kind::id)
        .containsExactly(
            "poster",
            "portrait",
            "watercolour",
            "mugshot",
            "colour",
            "postcard",
            "oldphoto",
            "age",
            "ages",
            "strip",
            "bw",
            "negative",
            "puzzle");
    assertThat(Catalog.kinds())
        .filteredOn(Kind::wide)
        .extracting(Kind::id)
        .containsExactly("postcard");
    assertThat(Catalog.kinds())
        .filteredOn(k -> !k.painted())
        .extracting(Kind::id)
        .containsExactly("bw", "negative", "puzzle");
    assertThat(Catalog.kinds())
        .filteredOn(Kind::poster)
        .extracting(Kind::id)
        .containsExactly("poster");
    // Every kind but the poster has a style of its own, which is not a poster style.
    assertThat(Catalog.styles()).hasSize(10);
    for (final Kind kind : Catalog.kinds()) {
      if (kind.poster()) continue;
      final Style style = Catalog.style(kind.id()).orElseThrow();
      assertThat(Catalog.styles()).doesNotContain(style);
      assertThat(Catalog.kind(style)).isEqualTo(kind);
      assertThat(style.label()).isEqualTo(kind.label());
      assertThat(style.emoji()).isEqualTo(kind.emoji());
      assertThat(style.titleBelow()).isTrue();
    }
    assertThat(Catalog.style("poster")).isEmpty();
    for (final Style style : Catalog.styles()) {
      assertThat(Catalog.kind(style).id()).isEqualTo("poster");
    }
    assertThat(Catalog.AGE_MIN).isEqualTo(5);
    assertThat(Catalog.AGE_MAX).isEqualTo(100);
  }

  @Test
  void theOtherPaintedKindsKeepTheHeadsLikeAPoster() {
    assertThat(Catalog.prompt(Catalog.style("portrait").orElseThrow(), 1, "", 0, false, "", 40))
        .isEqualTo(
            "Keep this person's head exactly as they are in the photo: the same faces, the same"
                + " expressions and the same hair. Nothing is added to or taken off anyone's head"
                + " or face. The picture shows exactly this one person and nobody else. Change"
                + " only the background, to a dark painted studio backdrop, and the clothes below"
                + " the neck, to formal dark clothes, in the style of a classical oil portrait"
                + " with visible brushwork and warm light. "
                + Catalog.FRAMING
                + " "
                + Catalog.NO_WORDS);
    assertThat(Catalog.prompt(Catalog.style("mugshot").orElseThrow(), 1, false, ""))
        .contains(
            "to a booking room wall with horizontal height lines", "police booking photograph");
    assertThat(Catalog.prompt(Catalog.style("postcard").orElseThrow(), 2, false, ""))
        .contains("a sunny seaside promenade", "a colourful vintage holiday postcard");
    assertThat(Catalog.prompt(Catalog.style("oldphoto").orElseThrow(), 1, false, ""))
        .contains("sepia cabinet card photograph from the 1890s", "Victorian clothes");
  }

  @Test
  void anotherAgeChangesOnlyThePeoplesAge() {
    final Style age = Catalog.style("age").orElseThrow();
    assertThat(Catalog.prompt(age, 1, "", 0, true, "", 85))
        .isEqualTo(
            "Show the person in this photo as they would look at about 85 years old: clearly the"
                + " same person, with the same face shape, nose, eyes and expression, but with"
                + " the skin, hair and build of someone that age. Everything else stays as it is"
                + " in the photo: the clothes and the background. The picture shows exactly this"
                + " one person and nobody else. "
                + Catalog.NO_WORDS);
    assertThat(Catalog.prompt(age, 2, "dog", 1, false, "In the rain", 30))
        .isEqualTo(
            "Show each person in this photo as they would look at about 30 years old: clearly"
                + " the same people, with the same face shape, nose, eyes and expression, but"
                + " with the skin, hair and build of someone that age. Everything else stays as"
                + " it is in the photo: the clothes and the background, and the dog. The picture"
                + " shows exactly these two people and this one dog, and nobody else. In the"
                + " rain. "
                + Catalog.NO_WORDS);
    assertThat(Catalog.prompt(age, 1, "", 0, false, "Smiling.", 9))
        .contains("nobody else. Smiling. The picture has no text");
    assertThat(Catalog.shown(0, "cat", 2)).isEqualTo("exactly these two cats and nobody else");
    assertThat(Catalog.shown(3, "", 0)).isEqualTo("exactly these three people and nobody else");
  }

  @Test
  void aSheetOfAgesGrowsOlderInEvenStepsToNinetyFive() {
    assertThat(Catalog.later(5)).containsExactly(35, 65, 95);
    assertThat(Catalog.later(40)).containsExactly(58, 77, 95);
    assertThat(Catalog.later(85)).containsExactly(88, 92, 95);
    assertThat(Catalog.NOW_MAX).isEqualTo(85);
    assertThat(Catalog.OLDEST).isEqualTo(95);
    assertThat(Catalog.LATER).isEqualTo(3);
    assertThat(Catalog.aged(1, "", 0, 58, ""))
        .isEqualTo(Catalog.prompt(Catalog.style("age").orElseThrow(), 1, "", 0, false, "", 58));
  }

  @Test
  void aBoothFrameKeepsTheHeadsAndChangesTheFace() {
    assertThat(Catalog.FACES).hasSize(4).doesNotHaveDuplicates();
    assertThat(Catalog.booth(1, "", 0, false, "", "a wide happy grin"))
        .isEqualTo(
            "Keep this person's head exactly as they are in the photo: the same faces and the"
                + " same hair. Nothing is added to or taken off anyone's head or face. The"
                + " picture shows exactly this one person and nobody else. Change only the"
                + " person's expression, to a wide happy grin, and the background, to the pleated curtain"
                + " of a photo booth, in harsh flat flash light, in the style of a"
                + " black-and-white photo booth picture. A close portrait from the shoulders up,"
                + " the faces large, looking into the camera. "
                + Catalog.NO_WORDS);
    // With a dog, a hat and a wish.
    assertThat(Catalog.booth(2, "dog", 1, true, "Both wear bow ties", "a big laugh"))
        .startsWith(
            "Keep both people's heads and the dog exactly as they are in the photo: the same"
                + " faces and the same hair, and the same ")
        .contains("markings and colours on each animal" + Catalog.HATS + ". Nothing is added")
        .contains(
            "shows exactly these two people and this one dog, and nobody else. Change only the"
                + " people's expressions, to a big laugh, while the dog stays as it is, and the"
                + " background, to")
        .contains("booth picture. Both wear bow ties. A close portrait");
    assertThat(Catalog.booth(1, "", 0, false, "Wearing a bow tie.", "a big laugh"))
        .contains("booth picture. Wearing a bow tie. A close portrait");
    // An animal on its own.
    assertThat(Catalog.booth(0, "cat", 2, false, "", "a big laugh"))
        .startsWith("Keep the two cats exactly as they are in the photo: the same faces and")
        .contains(
            "The picture shows exactly these two cats and nobody else. Change only the"
                + " expression, to a big laugh, and the background, to");
    assertThat(Catalog.booth(1, "cat", 2, false, "", "a big laugh"))
        .contains(
            "Change only the person's expression, to a big laugh, while the two cats stay as"
                + " they are, and the background, to");
    assertThat(Catalog.booth(3, "", 0, false, "", "a big laugh"))
        .contains("Change only the people's expressions, to a big laugh, and the background");
  }

  @Test
  void aWatercolourRedrawsThePhotoAsItIsComposed() {
    final Style watercolour = Catalog.style("watercolour").orElseThrow();
    assertThat(watercolour.drawn()).isTrue();
    assertThat(watercolour.italic()).isTrue();
    assertThat(watercolour.font()).isEqualTo("Baskerville");
    assertThat(Catalog.prompt(watercolour, 1, "dog", 1, false, "", 0))
        .startsWith(
            "Redraw the photo as a hand-painted watercolour portrait on textured paper, with wet"
                + " washes, soft edges and visible brush strokes. It shows exactly this one"
                + " person and this one dog, and nobody else, drawn in that style and still"
                + " clearly themselves:")
        .contains(
            "The background is soft washes of pale colour fading into white paper and they wear"
                + " loosely brushed everyday clothes.")
        .doesNotContain("Keep ")
        .endsWith(Catalog.NO_WORDS);
  }

  @Test
  void aPageToColourIsPaintedFlatWithItsOwnClothesAndPlace() {
    final Style colour = Catalog.style(Kind.COLOUR).orElseThrow();
    assertThat(colour.drawn()).isTrue();
    assertThat(Catalog.kind(colour).painted()).isTrue();
    assertThat(Catalog.kind(colour).hint()).contains("Only a title is printed on it.");
    assertThat(Catalog.prompt(colour, 1, "dog", 1, false, "", 0))
        .startsWith(
            "Redraw the photo as a flat vector cartoon for a children's colouring book: bold"
                + " simple shapes with clean black outlines, each filled with one solid flat"
                + " colour from a small palette of bright colours, with no shading, no gradients"
                + " and no texture. It shows exactly this one person and this one dog, and nobody"
                + " else,")
        .contains(
            "The background is the photo's own, simplified to a few large flat shapes and they"
                + " wear what they wear in the photo, in flat colours.")
        .endsWith(Catalog.NO_WORDS);
  }

  @Test
  void aPromptWithNoPetsNamesThePeopleHeadsEvenWhenThereAreNone() {
    final Style style = Catalog.style("western").orElseThrow();
    assertThat(Catalog.prompt(style, 0, "", 1, false, "", 0)).startsWith("Keep this person's head");
    assertThat(Catalog.prompt(style, 0, "dog", 1, false, "", 0)).startsWith("Keep the dog");
  }
}
