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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

class LetteringTest {

  private static final int W = 400;
  private static final int H = 600;
  private static final byte[] ART = Pictures.png(W, H);
  private static final Font FONT = new Font(Font.SANS_SERIF, Font.BOLD, 1);

  private final Graphics2D g = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB).createGraphics();

  /** A style as the catalog has it, except "action", lettered with its title at the head. */
  private static Style style(final String id) {
    final Style s = Catalog.style(id).orElseThrow();
    return "action".equals(id)
        ? new Style(
            s.id(),
            s.label(),
            s.emoji(),
            s.kind(),
            s.place(),
            s.clothes(),
            s.drawn(),
            s.font(),
            s.italic(),
            s.upper(),
            s.color(),
            false)
        : s;
  }

  /** How many pixels of a band (shares of the height) are close to a colour. */
  private static long near(
      final BufferedImage image, final int rgb, final double from, final double to) {
    long count = 0;
    for (int y = (int) (image.getHeight() * from); y < (int) (image.getHeight() * to); y++) {
      for (int x = 0; x < image.getWidth(); x++) {
        final int p = image.getRGB(x, y);
        final int d =
            Math.abs((p >> 16 & 0xFF) - (rgb >> 16 & 0xFF))
                + Math.abs((p >> 8 & 0xFF) - (rgb >> 8 & 0xFF))
                + Math.abs((p & 0xFF) - (rgb & 0xFF));
        if (d < 40) count++;
      }
    }
    return count;
  }

  @Test
  void theSheetIsThePicturesSizeShadedAtHeadAndFoot() throws IOException {
    // Each of the words alone brings the shading.
    for (final Poster worded :
        List.of(
            Pictures.poster("t", "", ""),
            Pictures.poster("", "t", ""),
            Pictures.poster("", "", "t"))) {
      final BufferedImage sheet = Pictures.read(Lettering.letter(ART, style("action"), worded));
      assertThat(sheet.getWidth()).isEqualTo(W);
      assertThat(sheet.getHeight()).isEqualTo(H);
      // Grey in the middle, darker towards both edges.
      assertThat(sheet.getRGB(W / 2, H / 2) & 0xFF).isEqualTo(0x80);
      assertThat(sheet.getRGB(2, 2) & 0xFF).isLessThan(0x50);
      assertThat(sheet.getRGB(2, H - 3) & 0xFF).isLessThan(0x50);
    }
  }

  @Test
  void theTitleGoesAtTheHeadInTheStylesColour() throws IOException {
    final BufferedImage sheet =
        Pictures.read(
            Lettering.letter(ART, style("action"), Pictures.poster("The Last Gardener", "", "")));
    assertThat(near(sheet, 0xFFFFFF, 0, 0.3)).isGreaterThan(500);
    assertThat(near(sheet, 0xFFFFFF, 0.3, 1)).isZero();
  }

  @Test
  void aStyleCanPutTheTitleAtTheFootWithTheTaglineAtTheHead() throws IOException {
    final Style western = style("western");
    final BufferedImage sheet =
        Pictures.read(
            Lettering.letter(
                ART, western, Pictures.poster("A Fistful of Tulips", "", "Starring Rose")));
    assertThat(near(sheet, western.color(), 0.6, 1)).isGreaterThan(500);
    assertThat(near(sheet, western.color(), 0, 0.6)).isZero();
    final BufferedImage tagged =
        Pictures.read(
            Lettering.letter(ART, western, Pictures.poster("Tulips", "This town has room", "")));
    assertThat(near(tagged, 0xFFFFFF, 0, 0.2)).isGreaterThan(50);
  }

  @Test
  void theTaglineSitsUnderAShortTitleAndAtTheFootUnderATallOne() throws IOException {
    final Style action = style("action");
    final BufferedImage under =
        Pictures.read(Lettering.letter(ART, action, Pictures.poster("Up", "She finishes", "")));
    assertThat(near(under, 0xFFFFFF, 0.7, 1)).isZero();
    final BufferedImage foot =
        Pictures.read(
            Lettering.letter(
                ART,
                action,
                Pictures.poster(
                    "Wonderful Extraordinary Magnificent Gardeners",
                    "She always finishes the job, whatever the weather and whoever is watching her",
                    "A film")));
    assertThat(near(foot, 0xFFFFFF, 0.7, 1)).isGreaterThan(50);
  }

  @Test
  void theCreditIsSetSmallAtTheVeryFoot() throws IOException {
    final BufferedImage sheet =
        Pictures.read(
            Lettering.letter(ART, style("action"), Pictures.poster("", "", "A film by us")));
    assertThat(near(sheet, 0xE6E6E6, 0.9, 1)).isPositive();
    assertThat(near(sheet, 0xE6E6E6, 0, 0.9)).isZero();
  }

  @Test
  void whatIsNotAPictureIsRefused() {
    assertThatThrownBy(
            () ->
                Lettering.letter(
                    new byte[] {1, 2, 3}, style("action"), Pictures.poster("T", "", "")))
        .isInstanceOf(IOException.class)
        .hasMessageContaining("can't be read");
  }

  @Test
  void noTextIsNoLines() {
    assertThat(Lettering.fit(g, "   ", FONT, 40, 300, 3, 600).lines()).isEmpty();
    assertThat(Lettering.fit(g, "   ", FONT, 40, 300, 3, 600).height()).isZero();
  }

  @Test
  void shortTextKeepsTheFullSizeOnOneLine() {
    final Lettering.Block block = Lettering.fit(g, " Up ", FONT, 40, 300, 3, 600);
    assertThat(block.lines()).containsExactly("Up");
    assertThat(block.font().getSize2D()).isEqualTo(40f);
    assertThat(block.leading()).isEqualTo(40 * 1.08, org.assertj.core.data.Offset.offset(0.001));
    assertThat(block.height()).isEqualTo(block.leading());
  }

  @Test
  void longerTextWrapsAndThenShrinks() {
    final Lettering.Block wrapped = Lettering.fit(g, "The Last   Gardener", FONT, 40, 200, 3, 600);
    assertThat(wrapped.lines()).containsExactly("The Last", "Gardener");
    assertThat(wrapped.font().getSize2D()).isEqualTo(40f);
    final Lettering.Block shrunk = Lettering.fit(g, "The Last Gardener", FONT, 40, 200, 1, 600);
    assertThat(shrunk.lines()).containsExactly("The Last Gardener");
    assertThat(shrunk.font().getSize2D()).isLessThan(40f).isGreaterThan(10f);
    // Too tall together: shrunk until the lines fit the height.
    final Lettering.Block low = Lettering.fit(g, "The Last Gardener", FONT, 40, 200, 3, 50);
    assertThat(low.height()).isLessThanOrEqualTo(50);
    assertThat(low.font().getSize2D()).isLessThan(40f);
  }

  @Test
  void textTooLongAtTheSmallestSizeIsCut() {
    final String many =
        String.join(" ", List.of("word", "word", "word", "word", "word", "word")).repeat(8);
    final Lettering.Block cut = Lettering.fit(g, many, FONT, 40, 120, 2, 600);
    assertThat(cut.lines()).hasSize(2);
    assertThat(cut.lines().get(1)).endsWith("…");
    assertThat(cut.font().getSize2D()).isEqualTo(10f, org.assertj.core.data.Offset.offset(0.01f));
    // One word wider than the line at any size stands alone, uncut, and is squeezed when drawn.
    final Lettering.Block wide =
        Lettering.fit(g, "Supercalifragilisticexpialidocious", FONT, 40, 60, 2, 600);
    assertThat(wide.lines()).containsExactly("Supercalifragilisticexpialidocious");
  }

  @Test
  void aLineWiderThanTheSheetIsSqueezedOntoIt() throws IOException {
    final BufferedImage sheet =
        Pictures.read(
            Lettering.letter(
                ART,
                style("action"),
                Pictures.poster(
                    "Supercalifragilisticexpialidociousnessandmoreandmoreandmore", "", "")));
    for (int y = 0; y < H; y++) {
      assertThat(near(sheet, 0xFFFFFF, 0, 1)).isPositive();
      assertThat(sheet.getRGB(2, y) & 0xFFFFFF).isNotEqualTo(0xFFFFFF);
      assertThat(sheet.getRGB(W - 3, y) & 0xFFFFFF).isNotEqualTo(0xFFFFFF);
    }
  }

  @Test
  void aTitleIsSetInCapitalsOnlyWhereTheStyleAsksForThem() throws IOException {
    final Style asIs = Catalog.styles().stream().filter(s -> !s.upper()).findFirst().orElseThrow();
    final Style capitals = Catalog.styles().stream().filter(Style::upper).findFirst().orElseThrow();
    final byte[] art = Pictures.png(400, 600);
    assertThat(Lettering.letter(art, asIs, Pictures.poster("quiet", "", "")))
        .isNotEqualTo(Lettering.letter(art, asIs, Pictures.poster("QUIET", "", "")));
    assertThat(Lettering.letter(art, capitals, Pictures.poster("quiet", "", "")))
        .isEqualTo(Lettering.letter(art, capitals, Pictures.poster("QUIET", "", "")));
  }

  @Test
  void anItalicStyleSlantsItsTitle() throws IOException {
    final Style s = Catalog.style("action").orElseThrow();
    final Style other =
        new Style(
            s.id(),
            s.label(),
            s.emoji(),
            s.kind(),
            s.place(),
            s.clothes(),
            s.drawn(),
            s.font(),
            !s.italic(),
            s.upper(),
            s.color(),
            s.titleBelow());
    final byte[] art = Pictures.png(400, 600);
    final Poster poster = Pictures.poster("Slanted", "", "");
    assertThat(Lettering.letter(art, s, poster)).isNotEqualTo(Lettering.letter(art, other, poster));
  }
}
