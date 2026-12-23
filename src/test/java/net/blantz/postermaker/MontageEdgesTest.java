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
import java.awt.FontMetrics;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** Where a sheet's words go, to the pixel, and how its pictures are scaled. */
class MontageEdgesTest {

  private static byte[] file(final BufferedImage image) throws IOException {
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(image, "png", out);
    return out.toByteArray();
  }

  private static BufferedImage plain(final int w, final int h, final int rgb) {
    final BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    for (int y = 0; y < h; y++) {
      for (int x = 0; x < w; x++) image.setRGB(x, y, rgb);
    }
    return image;
  }

  private static int[] rows(
      final BufferedImage image, final int rgb, final int from, final int to) {
    int first = -1;
    int last = -1;
    for (int y = from; y < Math.min(to, image.getHeight()); y++) {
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

  /** Pixels of exactly a colour in a band. */
  private static long exact(final BufferedImage image, final int rgb, final int y0, final int y1) {
    long n = 0;
    for (int y = y0; y < y1; y++) {
      for (int x = 0; x < image.getWidth(); x++) if ((image.getRGB(x, y) & 0xFFFFFF) == rgb) n++;
    }
    return n;
  }

  /** Pixels in a box that are neither of two colours: the soft edges of letters. */
  private static long soft(
      final BufferedImage image, final int a, final int b, final int y0, final int y1) {
    long n = 0;
    for (int y = y0; y < y1; y++) {
      for (int x = 0; x < image.getWidth(); x++) {
        final int p = image.getRGB(x, y) & 0xFFFFFF;
        if (p != a && p != b) n++;
      }
    }
    return n;
  }

  @Test
  void anAgesLabelIsCentredInItsBandInTheLabelFont() throws IOException {
    final BufferedImage grey = plain(100, 100, 0x808080);
    final BufferedImage sheet =
        Pictures.read(Montage.ages(List.of(grey, grey), List.of("NOW", "NOW")));
    final BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
    final FontMetrics metrics =
        probe
            .createGraphics()
            .getFontMetrics(new Font("Helvetica Neue", Font.PLAIN, Montage.LABEL / 2));
    final int bottom = Montage.SHEET_GAP + Montage.PANEL_HEIGHT;
    final double baseline =
        bottom + (Montage.LABEL + metrics.getAscent() - metrics.getDescent()) / 2;
    final int[] rows = rows(sheet, Montage.INK, bottom, bottom + Montage.LABEL);
    assertThat((double) rows[1]).isEqualTo(baseline, within(2.0));
    // Capitals of a font half the label's height: about 0.7 of it tall.
    assertThat(rows[1] - rows[0]).isBetween(13, 21);
    assertThat(soft(sheet, Montage.INK, Montage.PAPER, bottom, bottom + Montage.LABEL))
        .isGreaterThan(20);
  }

  @Test
  void theSmallLineOfACaptionIsSoftInkOnLightPaperAndInkOnDark() throws IOException {
    final Poster words = Pictures.poster("Sunday", "In the park", "");
    final BufferedImage light =
        Pictures.read(Montage.caption(file(plain(600, 400, 0xC8C8C8)), words));
    final int band = (int) Math.round(400 * Montage.CAPTION);
    assertThat(exact(light, Montage.SOFT_INK, 400, 400 + band)).isPositive();
    assertThat(exact(light, Montage.INK, 400, 400 + band)).isZero();
    final BufferedImage dark =
        Pictures.read(Montage.caption(file(plain(600, 400, 0x202020)), words));
    assertThat(exact(dark, Montage.INK, 400, 400 + band)).isPositive();
    assertThat(exact(dark, Montage.SOFT_INK, 400, 400 + band)).isZero();
    // Letters have soft edges.
    assertThat(soft(light, 0xC8C8C8, Montage.DARK_INK, 400, 400 + band)).isGreaterThan(20);
  }

  @Test
  void aStripScalesItsPicturesSmoothly() throws IOException {
    final BufferedImage stripes = new BufferedImage(2048, 2048, BufferedImage.TYPE_INT_RGB);
    for (int y = 0; y < 2048; y++) {
      for (int x = 0; x < 2048; x++) stripes.setRGB(x, y, x % 2 == 0 ? 0 : 0xFFFFFF);
    }
    final BufferedImage strip = Pictures.read(Montage.strip(List.of(file(stripes))));
    final int grey = strip.getRGB(288, 32 + 256) & 0xFF;
    assertThat(grey).isBetween(60, 200);
  }

  @Test
  void theWordsOfAStripAreSoftEdged() throws IOException {
    final BufferedImage strip = plain(576, 800, 0x203040);
    final BufferedImage out =
        Pictures.read(Montage.words(file(strip), 224, Pictures.poster("Summer", "Then", "")));
    assertThat(soft(out, 0x203040, 0xFFFFFF, 800 - 224, 800)).isGreaterThan(20);
  }
}
