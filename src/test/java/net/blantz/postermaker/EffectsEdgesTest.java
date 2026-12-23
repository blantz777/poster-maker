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

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** What a photo is read as: smoothly scaled, subsampled when huge, and its EXIF edges. */
class EffectsEdgesTest {

  private static byte[] png(final BufferedImage image) throws IOException {
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(image, "png", out);
    return out.toByteArray();
  }

  /** Vertical one-pixel stripes, black and white. */
  private static BufferedImage stripes(final int size) {
    final BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
    for (int y = 0; y < size; y++) {
      for (int x = 0; x < size; x++) image.setRGB(x, y, x % 2 == 0 ? 0x000000 : 0xFFFFFF);
    }
    return image;
  }

  @Test
  void aPhotoScaledDownIsSmoothedNotPickedFrom() throws IOException {
    // 8 wide, asked for 4: no skipping (the photo is not twice the size asked), so the drawing
    // scales it, and one-pixel stripes come out grey, not black or white.
    final BufferedImage out = Effects.load(png(stripes(8)), 4);
    assertThat(out.getWidth()).isEqualTo(4);
    final int grey = out.getRGB(2, 2) & 0xFF;
    assertThat(grey).isBetween(60, 200);
  }

  @Test
  void aHugePhotoIsReadSkippingPixels() throws IOException {
    // 64 wide, asked for 4: every 8th pixel is read (the stripes' black ones) before scaling.
    final BufferedImage out = Effects.load(png(stripes(64)), 4);
    assertThat(out.getWidth()).isEqualTo(4);
    assertThat(out.getRGB(2, 2) & 0xFF).isLessThan(30);
  }

  @Test
  void aSeeThroughPhotoGetsAWhiteGround() throws IOException {
    final BufferedImage clear = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
    final BufferedImage out = Effects.load(png(clear), 4);
    assertThat(out.getRGB(1, 1) & 0xFFFFFF).isEqualTo(0xFFFFFF);
    final BufferedImage dark = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = dark.createGraphics();
    g.setColor(new Color(0, 0, 0, 255));
    g.fillRect(0, 0, 2, 4);
    g.dispose();
    final BufferedImage mixed = Effects.load(png(dark), 4);
    assertThat(mixed.getRGB(0, 0) & 0xFFFFFF).isZero();
    assertThat(mixed.getRGB(3, 0) & 0xFFFFFF).isEqualTo(0xFFFFFF);
  }

  /** A JPEG-shaped file: the start marker, an EXIF segment around the TIFF block. */
  private static byte[] exif(final byte[] tiff) {
    final byte[] b = new byte[2 + 2 + 2 + 6 + tiff.length];
    b[0] = (byte) 0xFF;
    b[1] = (byte) 0xD8;
    b[2] = (byte) 0xFF;
    b[3] = (byte) 0xE1;
    final int length = 2 + 6 + tiff.length;
    b[4] = (byte) (length >> 8);
    b[5] = (byte) length;
    b[6] = 'E';
    b[7] = 'x';
    b[8] = 'i';
    b[9] = 'f';
    System.arraycopy(tiff, 0, b, 12, tiff.length);
    return b;
  }

  @Test
  void anIfdOffsetThatCannotBeIsIgnoredAndOneAtTheHeaderIsRead() {
    // An offset of 0xFFFFFFF0 is negative as an int: a block that points before itself.
    final byte[] before = new byte[8 + 2 + 12];
    before[0] = before[1] = 'I';
    before[2] = 42;
    before[4] = (byte) 0xF0;
    before[5] = before[6] = before[7] = (byte) 0xFF;
    assertThat(Effects.orientation(exif(before))).isEqualTo(1);
    // An offset of 0 points at the header itself, whose "entries" are read from there: the tag
    // 0x0112 is found in the second slot and its value 6 read.
    final byte[] header = new byte[40];
    header[0] = header[1] = 'I';
    header[2] = 42;
    header[14] = 0x12;
    header[15] = 0x01;
    header[22] = 6;
    assertThat(Effects.orientation(exif(header))).isEqualTo(6);
  }
}
