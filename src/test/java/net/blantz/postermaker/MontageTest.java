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
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class MontageTest {

  private static final int RED = 0xC81E1E;
  private static final int GREEN = 0x1EC81E;
  private static final int BLUE = 0x1E1EC8;
  private static final int YELLOW = 0xC8C81E;

  static BufferedImage plain(final int width, final int height, final int rgb) {
    final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    final Graphics2D g = image.createGraphics();
    g.setColor(new Color(rgb));
    g.fillRect(0, 0, width, height);
    g.dispose();
    return image;
  }

  static byte[] file(final BufferedImage image) throws IOException {
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(image, "png", out);
    return out.toByteArray();
  }

  private static int at(final BufferedImage image, final int x, final int y) {
    return image.getRGB(x, y) & 0xFFFFFF;
  }

  @Test
  void aStripsFramesGoOneUnderTheOther() {
    assertThat(Montage.stripPlaces(4))
        .containsExactly(
            new Rectangle(32, 32, 512, 512),
            new Rectangle(32, 576, 512, 512),
            new Rectangle(32, 1120, 512, 512),
            new Rectangle(32, 1664, 512, 512));
    assertThat(Montage.stripPlaces(0)).isEmpty();
  }

  @Test
  void aSheetsPicturesGoTwoToARowWithRoomUnderEach() {
    assertThat(Montage.sheetPlaces(4))
        .containsExactly(
            new Rectangle(24, 24, 512, 744),
            new Rectangle(560, 24, 512, 744),
            new Rectangle(24, 848, 512, 744),
            new Rectangle(560, 848, 512, 744));
    assertThat(Montage.sheetPlaces(1)).hasSize(1);
  }

  @Test
  void aPictureOfAnotherShapeIsCutToFitFromNearItsTop() {
    final Rectangle square = new Rectangle(7, 9, 512, 512);
    assertThat(Montage.crop(1000, 1000, square)).isEqualTo(new Rectangle(0, 0, 1000, 1000));
    assertThat(Montage.crop(256, 256, square)).isEqualTo(new Rectangle(0, 0, 256, 256));
    assertThat(Montage.crop(2000, 1000, square)).isEqualTo(new Rectangle(500, 0, 1000, 1000));
    assertThat(Montage.crop(1000, 1900, square)).isEqualTo(new Rectangle(0, 300, 1000, 1000));
    final Rectangle panel = new Rectangle(0, 0, 512, 744);
    assertThat(Montage.crop(704, 1024, panel)).isEqualTo(new Rectangle(0, 0, 704, 1023));
    assertThat(Montage.crop(1488, 1024, panel)).isEqualTo(new Rectangle(391, 0, 705, 1024));
  }

  @Test
  void aStripIsFourFramesOnDarkPaperWithRoomAtTheFoot() throws IOException {
    final BufferedImage strip =
        Pictures.read(
            Montage.strip(
                List.of(
                    file(plain(640, 640, RED)),
                    file(plain(640, 640, GREEN)),
                    file(plain(300, 300, BLUE)),
                    file(plain(640, 640, YELLOW)))));
    assertThat(strip.getWidth()).isEqualTo(576);
    assertThat(strip.getHeight()).isEqualTo(2400);
    assertThat(Montage.PAPER).isEqualTo(0x16130F);
    // Each frame fills its place to the corners, and the paper shows around it.
    final int[] colours = {RED, GREEN, BLUE, YELLOW};
    for (int k = 0; k < 4; k++) {
      final int top = 32 + k * 544;
      assertThat(at(strip, 32, top)).as("frame " + k).isEqualTo(colours[k]);
      assertThat(at(strip, 543, top + 511)).isEqualTo(colours[k]);
      assertThat(at(strip, 288, top + 256)).isEqualTo(colours[k]);
      assertThat(at(strip, 31, top + 256)).isEqualTo(Montage.PAPER);
      assertThat(at(strip, 544, top + 256)).isEqualTo(Montage.PAPER);
      assertThat(at(strip, 288, top - 1)).isEqualTo(Montage.PAPER);
      assertThat(at(strip, 288, top + 512)).isEqualTo(Montage.PAPER);
    }
    assertThat(at(strip, 0, 0)).isEqualTo(Montage.PAPER);
    assertThat(at(strip, 575, 2399)).isEqualTo(Montage.PAPER);
    assertThat(at(strip, 288, 2300)).isEqualTo(Montage.PAPER);
  }

  @Test
  void aFrameOfAnotherShapeShowsItsUpperMiddle() throws IOException {
    // A standing frame, three times as tall as wide: red, then green from a third of the spare
    // height down for a square's worth, then blue.
    final BufferedImage tall = plain(100, 300, BLUE);
    final Graphics2D g = tall.createGraphics();
    g.setColor(new Color(RED));
    g.fillRect(0, 0, 100, 66);
    g.setColor(new Color(GREEN));
    g.fillRect(0, 66, 100, 100);
    g.dispose();
    final BufferedImage strip = Pictures.read(Montage.strip(List.of(file(tall))));
    assertThat(strip.getHeight()).isEqualTo(32 + 512 + 224);
    for (final int[] p : new int[][] {{40, 60}, {288, 288}, {530, 520}, {40, 520}, {530, 60}}) {
      assertThat(at(strip, p[0], p[1])).as(p[0] + "," + p[1]).isEqualTo(GREEN);
    }
    // And a lying one its middle.
    final BufferedImage wide = plain(300, 100, BLUE);
    final Graphics2D h = wide.createGraphics();
    h.setColor(new Color(GREEN));
    h.fillRect(100, 0, 100, 100);
    h.dispose();
    final BufferedImage other = Pictures.read(Montage.strip(List.of(file(wide))));
    for (final int[] p : new int[][] {{40, 60}, {288, 288}, {530, 520}}) {
      assertThat(at(other, p[0], p[1])).isEqualTo(GREEN);
    }
  }

  /** The middle of the light letters in a part of a sheet: {x, y, how many pixels}. */
  private static int[] letters(final BufferedImage sheet, final Rectangle part) {
    long sumX = 0;
    long sumY = 0;
    int count = 0;
    for (int y = part.y; y < part.y + part.height; y++) {
      for (int x = part.x; x < part.x + part.width; x++) {
        if ((sheet.getRGB(x, y) & 0xFF) > 0xA0) {
          sumX += x;
          sumY += y;
          count++;
        }
      }
    }
    return count == 0
        ? new int[] {0, 0, 0}
        : new int[] {(int) (sumX / count), (int) (sumY / count), count};
  }

  @Test
  void aSheetOfAgesHasEachPictureWithItsLineUnderIt() throws IOException {
    final BufferedImage sheet =
        Pictures.read(
            Montage.ages(
                List.of(
                    plain(600, 900, RED),
                    plain(704, 1024, GREEN),
                    plain(704, 1024, BLUE),
                    plain(704, 1024, 0x202020)),
                List.of("Now", "About 35", "About 65", "")));
    assertThat(sheet.getWidth()).isEqualTo(1096);
    assertThat(sheet.getHeight()).isEqualTo(1848);
    final int[] colours = {RED, GREEN, BLUE, 0x202020};
    final List<Rectangle> places = Montage.sheetPlaces(4);
    for (int k = 0; k < 4; k++) {
      final Rectangle p = places.get(k);
      assertThat(at(sheet, p.x, p.y)).as("picture " + k).isEqualTo(colours[k]);
      assertThat(at(sheet, p.x + 511, p.y + 743)).isEqualTo(colours[k]);
      assertThat(at(sheet, p.x - 1, p.y + 300)).isEqualTo(Montage.PAPER);
      assertThat(at(sheet, p.x + 512, p.y + 300)).isEqualTo(Montage.PAPER);
      assertThat(at(sheet, p.x + 256, p.y - 1)).isEqualTo(Montage.PAPER);
    }
    // The line sits in the middle of the room under its picture, and nowhere else.
    for (int k = 0; k < 3; k++) {
      final Rectangle p = places.get(k);
      final int[] found = letters(sheet, new Rectangle(p.x, p.y + 744, 512, 56));
      assertThat(found[2]).as("letters under picture " + k).isGreaterThan(40);
      assertThat(found[0]).isBetween(p.x + 256 - 6, p.x + 256 + 6);
      assertThat(found[1]).isBetween(p.y + 744 + 28 - 7, p.y + 744 + 28 + 7);
      // All of it inside that room: none cut off above or below.
      assertThat(letters(sheet, new Rectangle(p.x, p.y + 744, 512, 8))[2]).isZero();
      assertThat(letters(sheet, new Rectangle(p.x, p.y + 744 + 48, 512, 8))[2]).isZero();
    }
    final Rectangle last = places.get(3);
    assertThat(letters(sheet, new Rectangle(last.x, last.y + 744, 512, 56))[2]).isZero();
    // A longer line has more letters; the foot is left for the title.
    assertThat(letters(sheet, new Rectangle(560, 768, 512, 56))[2])
        .isGreaterThan(letters(sheet, new Rectangle(24, 768, 512, 56))[2]);
    assertThat(letters(sheet, new Rectangle(0, 1648, 1096, 200))[2]).isZero();
    assertThat(at(sheet, 1095, 1847)).isEqualTo(Montage.PAPER);
    assertThat(Montage.INK).isEqualTo(0xE6E6E6);
  }

  @Test
  void aFileThatIsNoPictureIsRefused() {
    assertThatThrownBy(() -> Montage.strip(List.of(new byte[] {1, 2, 3})))
        .isInstanceOf(IOException.class)
        .hasMessageContaining("can't be read");
  }

  private static Poster words(final String title, final String tagline, final String credit) {
    return Pictures.poster(title, tagline, credit);
  }

  @Test
  void onlyAStripAndASheetOfAgesHaveRoomAtTheFoot() {
    assertThat(Montage.foot("strip")).isEqualTo(224);
    assertThat(Montage.foot("ages")).isEqualTo(200);
    assertThat(Montage.foot("poster")).isZero();
    assertThat(Montage.foot("action")).isZero();
  }

  @Test
  void theTitleFillsTheRoomAtTheFootAndStaysOffThePictures() throws IOException {
    final byte[] art = file(plain(1000, 600, Montage.PAPER));
    final BufferedImage sheet = Pictures.read(Montage.words(art, 200, words("Us", "", "")));
    assertThat(sheet.getWidth()).isEqualTo(1000);
    assertThat(sheet.getHeight()).isEqualTo(600);
    // White letters, in the middle of the room, none above it.
    final int[] found = letters(sheet, new Rectangle(0, 400, 1000, 200));
    assertThat(found[2]).isGreaterThan(2000);
    assertThat(found[0]).isBetween(490, 510);
    assertThat(found[1]).isBetween(488, 512);
    assertThat(letters(sheet, new Rectangle(0, 0, 1000, 400))[2]).isZero();
    assertThat(letters(sheet, new Rectangle(0, 400, 1000, 20))[2]).isZero();
    assertThat(letters(sheet, new Rectangle(0, 580, 1000, 20))[2]).isZero();
    int white = 0;
    for (int y = 400; y < 600; y++) {
      for (int x = 0; x < 1000; x++) if (at(sheet, x, y) == 0xFFFFFF) white++;
    }
    assertThat(white).isGreaterThan(1000);
    // The room is at the foot, however tall: the same letters, lower down.
    final BufferedImage taller =
        Pictures.read(
            Montage.words(file(plain(1000, 900, Montage.PAPER)), 200, words("Us", "", "")));
    final int[] lower = letters(taller, new Rectangle(0, 0, 1000, 900));
    assertThat(lower[2]).isEqualTo(found[2]);
    assertThat(lower[1]).isEqualTo(found[1] + 300);
    // And a smaller room has smaller letters.
    final BufferedImage less = Pictures.read(Montage.words(art, 100, words("Us", "", "")));
    assertThat(letters(less, new Rectangle(0, 500, 1000, 100))[2]).isBetween(400, found[2] / 3);
    assertThat(letters(less, new Rectangle(0, 0, 1000, 500))[2]).isZero();
  }

  @Test
  void aLongTitleIsSetSmallerToFitTheWidth() throws IOException {
    final byte[] art = file(plain(1000, 600, Montage.PAPER));
    final String title = "The Longest Afternoon in the Whole of the Photo Booth";
    final BufferedImage sheet = Pictures.read(Montage.words(art, 200, words(title, "", "")));
    // Nine tenths of the width, in the middle.
    assertThat(letters(sheet, new Rectangle(0, 400, 45, 200))[2]).isZero();
    assertThat(letters(sheet, new Rectangle(955, 400, 45, 200))[2]).isZero();
    assertThat(letters(sheet, new Rectangle(50, 400, 60, 200))[2]).isPositive();
    assertThat(letters(sheet, new Rectangle(890, 400, 60, 200))[2]).isPositive();
    assertThat(letters(sheet, new Rectangle(0, 400, 1000, 200))[1]).isBetween(490, 510);
  }

  @Test
  void theTaglineAndTheCreditShareASmallerLineUnderTheTitle() throws IOException {
    final byte[] art = file(plain(1000, 600, Montage.PAPER));
    final Rectangle upper = new Rectangle(0, 400, 1000, 125);
    final Rectangle under = new Rectangle(0, 525, 1000, 75);
    final BufferedImage both = Pictures.read(Montage.words(art, 200, words("Us", "Then", "Now")));
    assertThat(letters(both, upper)[2]).isGreaterThan(800);
    assertThat(letters(both, upper)[1]).isBetween(452, 472);
    assertThat(letters(both, under)[2]).isGreaterThan(200);
    assertThat(letters(both, under)[0]).isBetween(490, 510);
    assertThat(letters(both, under)[1]).isBetween(553, 571);
    // Grey, not white: no pure white under the title.
    for (int y = 525; y < 600; y++) {
      for (int x = 0; x < 1000; x++) assertThat(at(both, x, y)).isNotEqualTo(0xFFFFFF);
    }
    assertThat(at(both, 5, 595)).isEqualTo(Montage.PAPER);
    // Either alone makes a shorter line than both with the dot between them.
    final int tagline =
        letters(Pictures.read(Montage.words(art, 200, words("Us", "Then", ""))), under)[2];
    final int credit =
        letters(Pictures.read(Montage.words(art, 200, words("Us", "", "Now"))), under)[2];
    assertThat(tagline).isPositive();
    assertThat(credit).isPositive();
    assertThat(letters(both, under)[2]).isGreaterThan(tagline + credit);
    // Without a title its room stays empty.
    final BufferedImage untitled = Pictures.read(Montage.words(art, 200, words("", "Then", "")));
    assertThat(letters(untitled, upper)[2]).isZero();
    assertThat(letters(untitled, under)[2]).isEqualTo(tagline);
  }

  @Test
  void thePicturesAboveTheWordsAreKept() throws IOException {
    final BufferedImage art = plain(400, 500, Montage.PAPER);
    final Graphics2D g = art.createGraphics();
    g.setColor(new Color(RED));
    g.fillRect(10, 10, 380, 280);
    g.dispose();
    final BufferedImage sheet = Pictures.read(Montage.words(file(art), 200, words("Us", "", "")));
    assertThat(at(sheet, 10, 10)).isEqualTo(RED);
    assertThat(at(sheet, 389, 289)).isEqualTo(RED);
    assertThat(at(sheet, 9, 150)).isEqualTo(Montage.PAPER);
    assertThatThrownBy(() -> Montage.words(new byte[] {1}, 200, words("Us", "", "")))
        .isInstanceOf(IOException.class);
  }

  /** How many pixels of a part of a sheet are darker than mid grey. */
  private static int dark(final BufferedImage sheet, final Rectangle part) {
    int count = 0;
    for (int y = part.y; y < part.y + part.height; y++) {
      for (int x = part.x; x < part.x + part.width; x++) {
        if ((sheet.getRGB(x, y) & 0xFF) < 0x60) count++;
      }
    }
    return count;
  }

  @Test
  void aCaptionGoesUnderThePictureOnItsPaperInDarkInk() throws IOException {
    final int paper = 0xF6F2E8;
    final BufferedImage art = plain(1000, 600, paper);
    final Graphics2D g = art.createGraphics();
    g.setColor(new Color(GREEN));
    g.fillRect(100, 100, 800, 500);
    g.dispose();
    final BufferedImage sheet =
        Pictures.read(Montage.caption(file(art), words("Sunday", "In the park", "")));
    // A band of fifteen hundredths of the height is added, in the paper's colour.
    assertThat(Montage.CAPTION).isEqualTo(0.15);
    assertThat(sheet.getWidth()).isEqualTo(1000);
    assertThat(sheet.getHeight()).isEqualTo(690);
    assertThat(at(sheet, 0, 0)).isEqualTo(paper);
    assertThat(at(sheet, 100, 100)).isEqualTo(GREEN);
    assertThat(at(sheet, 899, 599)).isEqualTo(GREEN);
    assertThat(at(sheet, 5, 600)).isEqualTo(paper);
    assertThat(at(sheet, 995, 689)).isEqualTo(paper);
    // The title in dark ink in its upper part, the tagline in softer ink under it.
    final Rectangle upper = new Rectangle(0, 600, 1000, 56);
    assertThat(dark(sheet, upper)).isGreaterThan(300);
    int darkest = 0xFF;
    int softest = 0xFF;
    for (int x = 0; x < 1000; x++) {
      for (int y = 600; y < 656; y++) darkest = Math.min(darkest, sheet.getRGB(x, y) & 0xFF);
      for (int y = 656; y < 690; y++) softest = Math.min(softest, sheet.getRGB(x, y) & 0xFF);
    }
    assertThat(darkest).isBetween(0x22, 0x40);
    assertThat(softest).isBetween(0x4B, 0x80);
    assertThat(Montage.DARK_INK).isEqualTo(0x2B2622);
    assertThat(Montage.SOFT_INK).isEqualTo(0x5A524B);
    // No light letters, and none on the picture.
    assertThat(dark(sheet, new Rectangle(0, 0, 1000, 100))).isZero();
    // The title alone has the whole band.
    final BufferedImage alone = Pictures.read(Montage.caption(file(art), words("Sunday", "", "")));
    assertThat(dark(alone, new Rectangle(0, 600, 1000, 90))).isGreaterThan(dark(sheet, upper));
    // Not Helvetica: the same words set as a strip's are another shape.
    final BufferedImage strip =
        Pictures.read(Montage.words(file(plain(1000, 690, paper)), 90, words("Sunday", "", "")));
    int same = 0;
    int lit = 0;
    for (int y = 600; y < 690; y++) {
      for (int x = 0; x < 1000; x++) {
        final boolean a = (alone.getRGB(x, y) & 0xFF) < 0x60;
        final boolean b = (strip.getRGB(x, y) & 0xFF) > 0xFB;
        if (a || b) lit++;
        if (a && b) same++;
      }
    }
    assertThat(same).isLessThan(lit / 2);
  }

  @Test
  void aCaptionOnDarkPaperIsLetteredLight() throws IOException {
    for (final int paper : new int[] {0x101010, 0x7F7F7F}) {
      final BufferedImage sheet =
          Pictures.read(Montage.caption(file(plain(1000, 600, paper)), words("Us", "Then", "")));
      assertThat(sheet.getHeight()).isEqualTo(690);
      assertThat(at(sheet, 5, 685)).isEqualTo(paper);
      int white = 0;
      for (int y = 600; y < 690; y++) {
        for (int x = 0; x < 1000; x++) if (at(sheet, x, y) == 0xFFFFFF) white++;
      }
      assertThat(white).as("paper %x", paper).isGreaterThan(100);
    }
    // Mid grey and lighter count as light paper: dark ink, no white.
    for (final int paper : new int[] {0x808080, 0xFF0000 | 0x00FF00, 0x00FF00}) {
      final BufferedImage sheet =
          Pictures.read(Montage.caption(file(plain(1000, 600, paper)), words("Us", "", "")));
      int white = 0;
      int ink = 0;
      for (int y = 600; y < 690; y++) {
        for (int x = 0; x < 1000; x++) {
          if (at(sheet, x, y) == 0xFFFFFF) white++;
          if (at(sheet, x, y) == Montage.DARK_INK) ink++;
        }
      }
      assertThat(white).as("paper %x", paper).isZero();
      assertThat(ink).as("paper %x", paper).isGreaterThan(100);
    }
    // Each colour weighs as the eye sees it: pure red and pure blue are dark, green is light.
    for (final int paper : new int[] {0xFF0000, 0x0000FF, 0xFF00FF}) {
      final BufferedImage sheet =
          Pictures.read(Montage.caption(file(plain(1000, 600, paper)), words("Us", "", "")));
      int white = 0;
      for (int y = 600; y < 690; y++) {
        for (int x = 0; x < 1000; x++) if (at(sheet, x, y) == 0xFFFFFF) white++;
      }
      assertThat(white).as("paper %x", paper).isGreaterThan(100);
    }
    assertThatThrownBy(() -> Montage.caption(new byte[] {1}, words("Us", "", "")))
        .isInstanceOf(IOException.class);
  }

  @Test
  void thePapersColourIsEvenedOutOverTheCorner() throws IOException {
    // Sixteen pixels a side: a quarter of them darker, and whatever lies outside left out.
    final BufferedImage grainy = plain(40, 40, 0x000000);
    final Graphics2D g = grainy.createGraphics();
    g.setColor(new Color(0xC86428));
    g.fillRect(0, 0, 16, 16);
    g.setColor(new Color(0x644800));
    g.fillRect(8, 8, 8, 8);
    g.dispose();
    // Red (200*3 + 100)/4, green (100*3 + 72)/4, blue (40*3 + 0)/4.
    assertThat(Montage.corner(grainy)).isEqualTo(0xAF5D1E);
    assertThat(Montage.CORNER).isEqualTo(16);
    // A picture smaller than the corner is taken whole.
    final BufferedImage small = plain(2, 1, 0x102030);
    small.setRGB(1, 0, 0x304050);
    assertThat(Montage.corner(small)).isEqualTo(0x203040);
    final BufferedImage tall = plain(1, 2, 0x102030);
    tall.setRGB(0, 1, 0x304050);
    assertThat(Montage.corner(tall)).isEqualTo(0x203040);
    assertThat(at(Pictures.read(Montage.caption(file(grainy), words("Us", "", ""))), 39, 45))
        .isEqualTo(0xAF5D1E);
  }
}
