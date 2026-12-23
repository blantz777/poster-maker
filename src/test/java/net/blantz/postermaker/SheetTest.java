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

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

class SheetTest {

  private static final int W = 200;
  private static final int H = 300;
  private static final byte[] ART = Pictures.png(W, H);
  private static final Style STYLE = Catalog.style("action").orElseThrow();

  @Test
  void aPictureWithoutWordsIsLeftAsItIs() throws IOException {
    final BufferedImage sheet = Pictures.read(Sheet.of(ART, STYLE, Pictures.poster("", "", "")));
    assertThat(sheet.getWidth()).isEqualTo(W);
    assertThat(sheet.getHeight()).isEqualTo(H);
    final int middle = sheet.getRGB(W / 2, H / 2);
    assertThat(sheet.getRGB(2, 2)).isEqualTo(middle);
    assertThat(sheet.getRGB(2, H - 3)).isEqualTo(middle);
  }

  @Test
  void anyOfTheWordsBringsTheLettering() throws IOException {
    for (final Poster worded :
        List.of(
            Pictures.poster("t", "", ""),
            Pictures.poster("", "t", ""),
            Pictures.poster("", "", "t"))) {
      assertThat(Sheet.of(ART, STYLE, worded)).isEqualTo(Lettering.letter(ART, STYLE, worded));
      // Shaded towards the head for the words.
      final BufferedImage sheet = Pictures.read(Sheet.of(ART, STYLE, worded));
      assertThat(sheet.getRGB(2, 2) & 0xFF).isLessThan(sheet.getRGB(W / 2, H / 2) & 0xFF);
    }
  }

  @Test
  void aFileThatIsNoPictureIsRefused() {
    assertThatThrownBy(() -> Sheet.of(new byte[] {1, 2, 3}, STYLE, Pictures.poster("", "", "")))
        .isInstanceOf(IOException.class)
        .hasMessageContaining("can't be read");
  }

  @Test
  void aStripAndASheetOfAgesAreLetteredAtTheFoot() throws IOException {
    final Poster worded = Pictures.poster("Us", "", "");
    for (final String kind : List.of("strip", "ages")) {
      final Style style = Catalog.style(kind).orElseThrow();
      assertThat(Sheet.of(ART, style, worded))
          .as(kind)
          .isEqualTo(Montage.words(ART, Montage.foot(kind), worded))
          .isNotEqualTo(Lettering.letter(ART, style, worded));
    }
  }

  @Test
  void aWatercolourHasItsWordsUnderItAndNoneLeavesItAsItIs() throws IOException {
    final Style style = Catalog.style("watercolour").orElseThrow();
    final Poster worded = Pictures.poster("Us", "", "");
    assertThat(Sheet.of(ART, style, worded))
        .isEqualTo(Montage.caption(ART, worded))
        .isNotEqualTo(Lettering.letter(ART, style, worded));
    assertThat(Pictures.read(Sheet.of(ART, style, worded)).getHeight()).isEqualTo(H + 45);
    assertThat(Pictures.read(Sheet.of(ART, style, Pictures.poster("", "", ""))).getHeight())
        .isEqualTo(H);
  }

  @Test
  void aPaintingToColourBecomesItsPageWithOnlyItsTitle() throws IOException {
    final Style colour = Catalog.style(Kind.COLOUR).orElseThrow();
    // A low picture, to be quick.
    final byte[] art = Pictures.png(140, 10);
    final byte[] bare = ColourByNumber.of(art, "").page();
    assertThat(Sheet.of(art, colour, Pictures.poster("", "", ""))).isEqualTo(bare);
    assertThat(Sheet.of(art, colour, Pictures.poster("Us", "tag", "credit")))
        .isEqualTo(ColourByNumber.of(art, "Us").page())
        .isNotEqualTo(bare);
  }
}
