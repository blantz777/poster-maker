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

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * The two sheets, made from a small painting: on light blue a red box outlined in black, a black
 * bar, three small boxes without outlines (gold, green, pink) and a purple speck too small to
 * colour. The places asserted are where the drawing puts things at this size.
 */
class ColourByNumberSheetTest {

  private static final int WHITE = 0xFFFFFF;
  private static final int LIGHT_BLUE = 0xC6E4F7;
  private static final int RED = 0xE0283C;
  private static final int GOLD = 0xFFC94D;
  private static final int GREEN = 0x1CAC78;
  private static final int PINK = 0xFFAACC;
  private static final int INK = ColourByNumber.INK;
  private static final int EDGE = ColourByNumber.EDGE;
  private static final int M = ColourByNumber.MARGIN;

  /** The legend's top: under a picture 400 high. */
  private static final int TOP = M + 400 + 50;

  // Drawn afresh by each test that asks (JUnit makes a new instance for each): a sheet kept from
  // one test to the next would hide a change in the drawing from the mutation check, which runs
  // many changed copies of the code in one JVM.
  private BufferedImage page;
  private BufferedImage answer;

  private static byte[] painting() throws IOException {
    final BufferedImage image = new BufferedImage(280, 80, BufferedImage.TYPE_INT_RGB);
    final Graphics2D g = image.createGraphics();
    g.setColor(new Color(LIGHT_BLUE));
    g.fillRect(0, 0, 280, 80);
    g.setColor(Color.BLACK);
    g.fillRect(78, 8, 124, 44);
    g.fillRect(215, 20, 50, 3);
    g.setColor(new Color(RED));
    g.fillRect(80, 10, 120, 40);
    g.setColor(new Color(0x926EAE));
    g.fillRect(20, 20, 2, 2);
    g.setColor(new Color(GOLD));
    g.fillRect(10, 60, 30, 12);
    g.setColor(new Color(GREEN));
    g.fillRect(100, 62, 20, 12);
    g.setColor(new Color(PINK));
    g.fillRect(150, 62, 12, 12);
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(image, "png", out);
    return out.toByteArray();
  }

  private void make() throws IOException {
    if (page != null) return;
    final ColourByNumber.Pages pages = ColourByNumber.of(painting(), "Our box");
    answer = Pictures.read(pages.answer());
    page = Pictures.read(pages.page());
  }

  private BufferedImage page() throws IOException {
    make();
    return page;
  }

  private BufferedImage answer() throws IOException {
    make();
    return answer;
  }

  private static int rgb(final BufferedImage image, final int x, final int y) {
    return image.getRGB(x, y) & 0xFFFFFF;
  }

  /** The colours in a rectangle. */
  private static Set<Integer> colours(
      final BufferedImage sheet, final int x0, final int y0, final int w, final int h) {
    final Set<Integer> colours = new TreeSet<>();
    for (int y = y0; y < y0 + h; y++) {
      for (int x = x0; x < x0 + w; x++) colours.add(rgb(sheet, x, y));
    }
    return colours;
  }

  /** The left, top, right and bottom of what in a rectangle isn't a colour; empty for nothing. */
  private static List<Integer> marks(
      final BufferedImage sheet,
      final int x0,
      final int y0,
      final int w,
      final int h,
      final int ground) {
    int left = Integer.MAX_VALUE;
    int top = Integer.MAX_VALUE;
    int right = -1;
    int bottom = -1;
    for (int y = y0; y < y0 + h; y++) {
      for (int x = x0; x < x0 + w; x++) {
        if (rgb(sheet, x, y) == ground) continue;
        left = Math.min(left, x);
        top = Math.min(top, y);
        right = Math.max(right, x);
        bottom = Math.max(bottom, y);
      }
    }
    return right < 0 ? List.of() : List.of(left, top, right, bottom);
  }

  @Test
  void bothSheetsHoldThePictureAtFullWidthAndTwoRowsOfLegend() throws IOException {
    for (final BufferedImage sheet : List.of(page(), answer())) {
      assertThat(sheet.getWidth()).isEqualTo(1600);
      assertThat(sheet.getHeight()).isEqualTo(100 + 400 + 50 + 2 * 80 + 50);
      // The white round the picture.
      assertThat(colours(sheet, 0, 0, 99, 760)).containsExactly(WHITE);
      assertThat(colours(sheet, 1501, 0, 99, 760)).containsExactly(WHITE);
      assertThat(colours(sheet, 0, 501, 1600, 48)).containsExactly(WHITE);
      assertThat(colours(sheet, 0, 720, 1600, 40)).containsExactly(WHITE);
    }
  }

  @Test
  void thePageIsWhiteToColourAndTheAnswerIsColouredIn() throws IOException {
    final int[][] places = {
      {M + 5, M + 5, LIGHT_BLUE},
      {M + 1394, M + 394, LIGHT_BLUE},
      {M + 450, M + 100, RED},
      {M + 100, M + 330, GOLD},
      {M + 550, M + 340, GREEN},
      {M + 760, M + 320, PINK}
    };
    for (final int[] place : places) {
      assertThat(rgb(page(), place[0], place[1])).isEqualTo(WHITE);
      assertThat(rgb(answer(), place[0], place[1])).isEqualTo(place[2]);
    }
  }

  @Test
  void theAnswerHasTheCrayonsTheLinesAndNothingElse() throws IOException {
    // No black crayon under the bar, no purple speck, no colour from between two others.
    assertThat(colours(answer(), M, M, 1400, 400))
        .containsExactlyInAnyOrder(LIGHT_BLUE, RED, GOLD, GREEN, PINK, INK, EDGE);
    assertThat(colours(page(), M, M, 1400, 400)).contains(WHITE, INK, EDGE).doesNotContain(RED);
  }

  @Test
  void thePaintersLineWorkIsPrintedOnBoth() throws IOException {
    for (final BufferedImage sheet : List.of(page(), answer())) {
      // The bar, whole and alone.
      assertThat(colours(sheet, 1180, 202, 240, 11)).containsExactly(INK);
      assertThat(marks(sheet, 1120, 150, 370, 100, rgb(sheet, 1120, 150)))
          .containsExactly(1175, 200, 1424, 214);
      // The box's outline, ten pixels wide.
      assertThat(marks(sheet, 470, 200, 31, 20, rgb(sheet, 470, 200)))
          .containsExactly(491, 200, 500, 219);
      assertThat(colours(sheet, 492, 200, 8, 20)).containsExactly(INK);
    }
  }

  @Test
  void anAreaTooSmallToColourGoesToItsNeighbour() throws IOException {
    assertThat(colours(answer(), M + 80, M + 80, 60, 60)).containsExactly(LIGHT_BLUE);
    assertThat(colours(page(), M + 80, M + 80, 60, 60)).containsExactly(WHITE);
  }

  @Test
  void aLineTwoPixelsWideRunsBetweenAreasAndOneRoundThePicture() throws IOException {
    for (final BufferedImage sheet : List.of(page(), answer())) {
      // The gold box, which has no outline of its own.
      assertThat(marks(answer(), 130, 380, 200, 110, LIGHT_BLUE))
          .containsExactly(148, 398, 301, 461);
      assertThat(rgb(sheet, 148, 430)).isEqualTo(EDGE);
      assertThat(rgb(sheet, 149, 430)).isEqualTo(EDGE);
      assertThat(rgb(sheet, 147, 430)).isNotEqualTo(EDGE);
      assertThat(rgb(sheet, 150, 430)).isNotEqualTo(EDGE);
      // The frame: the picture's outermost pixels.
      assertThat(colours(sheet, M, M, 1, 400)).containsExactly(EDGE);
      assertThat(colours(sheet, M + 1399, M, 1, 400)).containsExactly(EDGE);
      assertThat(colours(sheet, M, M, 1400, 1)).containsExactly(EDGE);
      assertThat(colours(sheet, M, M + 399, 1400, 1)).containsExactly(EDGE);
      assertThat(rgb(sheet, M + 1, M + 200)).isNotEqualTo(EDGE);
      assertThat(rgb(sheet, M - 1, M + 200)).isEqualTo(WHITE);
    }
  }

  @Test
  void eachAreaCarriesItsNumberWhereItHasMostRoomOnThePageOnly() throws IOException {
    // Left, top, width and height of where to look, then the figure's own left, top, right, bottom.
    final int[][] figures = {
      {103, 103, 370, 290, 330, 247, 337, 265},
      {505, 155, 590, 190, 993, 241, 1005, 259},
      {155, 405, 140, 50, 263, 421, 276, 440},
      {605, 415, 90, 50, 663, 431, 676, 449},
      {855, 415, 50, 50, 873, 431, 886, 450}
    };
    for (final int[] f : figures) {
      assertThat(marks(page(), f[0], f[1], f[2], f[3], WHITE))
          .as("figure at " + f[4])
          .containsExactly(f[4], f[5], f[6], f[7]);
      assertThat(colours(page(), f[0], f[1], f[2], f[3]))
          .contains(ColourByNumber.FIGURE)
          .allMatch(c -> c >= ColourByNumber.FIGURE);
      assertThat(colours(answer(), f[0], f[1], f[2], f[3])).hasSize(1);
    }
    // One number to an area: nothing else in the red box.
    assertThat(marks(page(), 505, 155, 480, 190, WHITE)).isEmpty();
  }

  @Test
  void theLegendListsTheCrayonsTheOneThatCoversMostFirst() throws IOException {
    final int[] crayons = {LIGHT_BLUE, RED, GOLD, GREEN, PINK};
    for (final BufferedImage sheet : List.of(page(), answer())) {
      for (int u = 0; u < 5; u++) {
        final int x = M + u % 4 * 350;
        final int y = TOP + u / 4 * 80;
        // A swatch 56 square, its rim in ink.
        assertThat(rgb(sheet, x + 28, y + 28)).as("swatch " + u).isEqualTo(crayons[u]);
        assertThat(rgb(sheet, x + 6, y + 28)).isEqualTo(crayons[u]);
        assertThat(rgb(sheet, x + 28, y + 6)).isEqualTo(crayons[u]);
        assertThat(rgb(sheet, x + 49, y + 49)).isEqualTo(crayons[u]);
        assertThat(rgb(sheet, x, y + 28)).isEqualTo(INK);
        assertThat(rgb(sheet, x + 28, y)).isEqualTo(INK);
        assertThat(rgb(sheet, x + 55, y + 28)).isEqualTo(INK);
        assertThat(rgb(sheet, x + 28, y + 55)).isEqualTo(INK);
        assertThat(marks(sheet, x - 20, y - 20, 90, 96, WHITE))
            .containsExactly(x, y, x + 55, y + 55);
      }
      // Its number and name beside it, in ink.
      assertThat(marks(sheet, 160, TOP - 10, 280, 76, WHITE)).containsExactly(174, 567, 318, 593);
      assertThat(marks(sheet, 510, TOP - 10, 280, 76, WHITE)).containsExactly(522, 567, 592, 588);
      assertThat(marks(sheet, 160, TOP + 70, 280, 76, WHITE)).containsExactly(172, 647, 257, 673);
      assertThat(colours(sheet, 510, TOP - 10, 280, 76)).contains(INK).allMatch(c -> c >= INK);
      // Five crayons and no sixth.
      assertThat(colours(sheet, 440, TOP + 60, 1160, 110)).containsExactly(WHITE);
    }
  }

  @Test
  void aTitleIsSetAtTheHeadOfThePageOnly() throws IOException {
    assertThat(marks(page(), 0, 0, 1600, 99, WHITE)).containsExactly(695, 29, 907, 71);
    // In ink, with soft edges.
    assertThat(colours(page(), 0, 0, 1600, 99)).contains(INK).allMatch(c -> c >= INK);
    assertThat(colours(page(), 0, 0, 1600, 99).size()).isGreaterThan(20);
    assertThat(colours(answer(), 0, 0, 1600, 99)).containsExactly(WHITE);
    final BufferedImage bare = Pictures.read(ColourByNumber.of(painting(), "").page());
    assertThat(colours(bare, 0, 0, 1600, 99)).containsExactly(WHITE);
    // Under the head a page with a title and one without are the same.
    assertThat(bare.getRGB(0, 99, 1600, 661, null, 0, 1600))
        .isEqualTo(page().getRGB(0, 99, 1600, 661, null, 0, 1600));
  }

  @Test
  void aFileThatIsNoPictureIsRefused() {
    assertThatThrownBy(() -> ColourByNumber.of(new byte[] {1, 2, 3}, ""))
        .isInstanceOf(IOException.class)
        .hasMessageContaining("can't be read");
  }
}
