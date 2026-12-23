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
import static org.assertj.core.api.Assertions.within;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.junit.jupiter.api.Test;

/** Where the lettering goes, to the pixel, and the edges of what fits. */
class LetteringEdgesTest {

  private static final int W = 400;
  private static final int H = 600;
  private static final byte[] ART = Pictures.png(W, H);
  private static final Font FONT = new Font(Font.SANS_SERIF, Font.BOLD, 1);
  private static final int YELLOW = 0xFFD23F;

  private final Graphics2D g = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB).createGraphics();

  private static Style style(final boolean titleBelow) {
    return new Style(
        "t", "t", "", "", "", "", false, Font.SANS_SERIF, false, true, YELLOW, titleBelow);
  }

  /** The first and last row holding pixels near a colour, or null. */
  private static int[] rows(
      final BufferedImage image, final int rgb, final int from, final int to) {
    int first = -1;
    int last = -1;
    for (int y = Math.max(0, from); y < Math.min(image.getHeight(), to); y++) {
      for (int x = 0; x < image.getWidth(); x++) {
        final int p = image.getRGB(x, y);
        final int d =
            Math.abs((p >> 16 & 0xFF) - (rgb >> 16 & 0xFF))
                + Math.abs((p >> 8 & 0xFF) - (rgb >> 8 & 0xFF))
                + Math.abs((p & 0xFF) - (rgb & 0xFF));
        if (d < 40) {
          if (first < 0) first = y;
          last = y;
          break;
        }
      }
    }
    return first < 0 ? null : new int[] {first, last};
  }

  private static BufferedImage sheet(
      final Style style, final String title, final String tag, final String credit)
      throws IOException {
    return Pictures.read(Lettering.letter(ART, style, Pictures.poster(title, tag, credit)));
  }

  private Lettering.Block titleBlock(final String title) {
    return Lettering.fit(
        g,
        title,
        FONT,
        H * Lettering.TITLE_SIZE,
        W * Lettering.LINE_WIDTH,
        Lettering.TITLE_LINES,
        H * Lettering.TITLE_HEIGHT);
  }

  // ---- fit: the edges of what fits

  @Test
  void textExactlyAsTallAsTheRoomStillFitsAtFullSize() {
    final Lettering.Block roomy = Lettering.fit(g, "Alpha Beta Gamma", FONT, 40, 90, 3, 10_000);
    assertThat(roomy.lines()).hasSizeGreaterThan(1);
    final Lettering.Block exact =
        Lettering.fit(g, "Alpha Beta Gamma", FONT, 40, 90, 3, roomy.height());
    assertThat(exact.font().getSize2D()).isEqualTo(roomy.font().getSize2D());
    assertThat(exact.lines()).isEqualTo(roomy.lines());
  }

  @Test
  void aLineExactlyAsWideAsTheRoomStaysWholeAtFullSize() {
    final FontRenderContext context = g.getFontRenderContext();
    final Font full = FONT.deriveFont(40f);
    for (final String text : new String[] {"Gardener", "Last Gardener"}) {
      final double exact = full.getStringBounds(text, context).getWidth();
      final Lettering.Block block = Lettering.fit(g, text, FONT, 40, exact, 1, 10_000);
      assertThat(block.lines()).containsExactly(text);
      assertThat(block.font().getSize2D()).isEqualTo(40f);
    }
  }

  @Test
  void aSingleWordWiderThanTheLineShrinksUntilItFits() {
    final FontRenderContext context = g.getFontRenderContext();
    final Lettering.Block block = Lettering.fit(g, "Supercalifragilistic", FONT, 40, 150, 3, 600);
    assertThat(block.lines()).containsExactly("Supercalifragilistic");
    assertThat(block.font().getSize2D()).isLessThan(40f);
    assertThat(block.font().getStringBounds("Supercalifragilistic", context).getWidth())
        .isLessThanOrEqualTo(150);
  }

  @Test
  void aLongTextIsCutAtTheLineLimitAndNotBefore() {
    // Exactly the lines allowed is not cut; one more is.
    final Lettering.Block three = Lettering.fit(g, "aa bb cc", FONT, 40, 55, 3, 10_000);
    assertThat(three.lines()).containsExactly("aa", "bb", "cc");
    final Lettering.Block cut =
        Lettering.fit(g, "aa bb cc dd ee ff gg hh", FONT, 400, 55, 3, 10_000);
    assertThat(cut.lines()).hasSize(3);
    assertThat(cut.lines().get(2)).endsWith("…");
    assertThat(cut.font().getSize2D()).isEqualTo(100f, within(0.01f));
  }

  // ---- letter: where the words go

  @Test
  void aTitleAtTheHeadStartsAtTheMarginAndItsLinesAreOneLeadingApart() throws IOException {
    final String title = "TITLE LINES TITLE LINES";
    final Lettering.Block block = titleBlock(title);
    assertThat(block.lines().size()).isGreaterThan(1);
    final BufferedImage sheet = sheet(style(false), title, "", "");
    final double size = block.font().getSize2D();
    final double top = H * 0.045;
    final int[] rows = rows(sheet, YELLOW, 0, H);
    final double lastBaseline = top + size * 0.82 + (block.lines().size() - 1) * block.leading();
    assertThat((double) rows[1]).isEqualTo(lastBaseline, within(2.0));
    assertThat((double) rows[0]).isEqualTo(top + size * 0.82 - size * 0.73, within(3.0));
  }

  @Test
  void theWordsAreSetInTheirOwnSizes() throws IOException {
    final BufferedImage sheet = sheet(style(false), "TITLE", "Tagline here", "THE CREDIT");
    final int[] title = rows(sheet, YELLOW, 0, H);
    assertThat(title[1] - title[0]).isBetween(40, 60);
    final int[] tag = rows(sheet, 0xFFFFFF, title[1] + 5, H);
    assertThat(tag[1] - tag[0]).isBetween(10, 24);
    final int[] credit = rows(sheet, 0xE6E6E6, (int) (H * 0.9), H);
    assertThat(credit[1] - credit[0]).isBetween(5, 14);
  }

  @Test
  void aTitleAtTheFootEndsOneMarginAboveTheEdgeWithNoCredit() throws IOException {
    final String title = "TITLE";
    final Lettering.Block block = titleBlock(title);
    final BufferedImage sheet = sheet(style(true), title, "", "");
    final double size = block.font().getSize2D();
    final double bottom = H - H * 0.045;
    final double baseline = bottom - block.height() + size * 0.82;
    assertThat((double) rows(sheet, YELLOW, 0, H)[1]).isEqualTo(baseline, within(2.0));
  }

  @Test
  void aTitleAtTheFootSitsOneGapAboveTheCredit() throws IOException {
    final String title = "TITLE";
    final Lettering.Block block = titleBlock(title);
    final BufferedImage sheet = sheet(style(true), title, "", "THE CREDIT");
    final int[] credit = rows(sheet, 0xE6E6E6, (int) (H * 0.8), H);
    final double creditTop = credit[0] - 0.0;
    final int[] words = rows(sheet, YELLOW, 0, H);
    // The credit's block ends at the margin; the title's ends a gap above the credit's top.
    final double creditBlockTop =
        H
            - H * 0.045
            - Lettering.fit(
                    g,
                    "THE CREDIT",
                    new Font("Helvetica Neue", Font.PLAIN, 1),
                    H * Lettering.CREDIT_SIZE,
                    W * Lettering.LINE_WIDTH,
                    1,
                    H)
                .height();
    final double baseline =
        creditBlockTop - H * 0.014 - block.height() + block.font().getSize2D() * 0.82;
    assertThat((double) words[1]).isEqualTo(baseline, within(2.0));
    assertThat(creditTop).isGreaterThan(words[1]);
  }

  @Test
  void aTaglineUnderAShortTitleStartsAGapBelowIt() throws IOException {
    final String title = "TITLE";
    final Lettering.Block block = titleBlock(title);
    final BufferedImage sheet = sheet(style(false), title, "TAGLINE", "");
    final double under = H * 0.045 + block.height();
    final Lettering.Block tag =
        Lettering.fit(
            g,
            "TAGLINE",
            new Font("Helvetica Neue", Font.ITALIC, 1),
            H * Lettering.TAGLINE_SIZE,
            W * Lettering.LINE_WIDTH,
            Lettering.TAGLINE_LINES,
            H);
    final double baseline = under + H * 0.014 + tag.font().getSize2D() * 0.82;
    final int[] words = rows(sheet, 0xFFFFFF, 0, H);
    assertThat((double) words[1]).isEqualTo(baseline, within(3.0));
  }

  @Test
  void theFootIsShadedFromWhereTheGradientStartsAndNotBefore() throws IOException {
    final BufferedImage sheet = sheet(style(false), "TITLE", "", "");
    // The foot's shade is 36% of the height and runs from clear at its top to dark at the edge.
    assertThat(sheet.getRGB(W / 2, (int) (H * 0.60)) & 0xFF).isEqualTo(0x80);
    final int midway = sheet.getRGB(W / 2, (int) (H * 0.82)) & 0xFF;
    assertThat(midway).isBetween(0x40, 0x70);
    assertThat(sheet.getRGB(W / 2, H - 2) & 0xFF).isLessThan(0x50);
  }

  @Test
  void aLineSetAtTheLimitOfLinesIsNotCutWhenOnlyTheHeightFails() {
    final Lettering.Block block = Lettering.fit(g, "aa bb cc", FONT, 40, 20, 3, 1);
    assertThat(block.lines()).containsExactly("aa", "bb", "cc");
  }

  @Test
  void theTaglineWrapsAtTheSharedLineWidth() throws IOException {
    final double line = W * Lettering.LINE_WIDTH;
    final Font italic = new Font("Helvetica Neue", Font.ITALIC, 1);
    final String tagline = "The quick brown fox jumps over the lazy dog";
    assertThat(Lettering.fit(g, tagline, italic, H * Lettering.TAGLINE_SIZE, line, 2, H).lines())
        .hasSize(2);
    assertThat(
            Lettering.fit(
                    g, tagline, italic, H * Lettering.TAGLINE_SIZE, W / Lettering.LINE_WIDTH, 2, H)
                .lines())
        .hasSize(1);
    final BufferedImage sheet = sheet(style(false), "TITLE", tagline, "");
    final int[] title = rows(sheet, YELLOW, 0, H);
    final int[] words = rows(sheet, 0xFFFFFF, title[1] + 5, H);
    assertThat(words[1] - words[0]).isGreaterThan(20);
  }

  @Test
  void theLettersHaveSoftEdgesAndADarkOutlineAroundThem() throws IOException {
    final BufferedImage white = Pictures.read(brightArt());
    final BufferedImage sheet =
        Pictures.read(
            Lettering.letter(brightArt(), style(false), Pictures.poster("TITLE", "", "")));
    assertThat(white.getRGB(5, 5)).isNotZero();
    final int[] yellow = rows(sheet, YELLOW, 0, H);
    final int[] dark = rows(sheet, 0x202020, 0, H);
    // The outline reaches further out than the letters (the stroke is about 0.09 of the size).
    assertThat(dark[0]).isLessThanOrEqualTo(yellow[0] - 2);
    assertThat(dark[1]).isGreaterThanOrEqualTo(yellow[1] + 2);
    // Edges are anti-aliased: some pixels are part way between the letters and their outline.
    long soft = 0;
    for (int y = yellow[0]; y <= yellow[1]; y++) {
      for (int x = 0; x < W; x++) {
        final int red = sheet.getRGB(x, y) >> 16 & 0xFF;
        if (red > 120 && red < 240 && (sheet.getRGB(x, y) & 0xFF) < 100) soft++;
      }
    }
    assertThat(soft).isGreaterThan(20);
  }

  private static byte[] brightArt() throws IOException {
    final BufferedImage image = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
    final Graphics2D painter = image.createGraphics();
    painter.setColor(java.awt.Color.WHITE);
    painter.fillRect(0, 0, W, H);
    painter.dispose();
    final java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
    javax.imageio.ImageIO.write(image, "png", out);
    return out.toByteArray();
  }
}
