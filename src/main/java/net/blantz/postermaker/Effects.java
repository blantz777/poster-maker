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

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Random;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * The pictures the app makes from a photo itself, without the picture model: black and white, a
 * negative, an unfinished jigsaw puzzle. The people in them are exactly the photo's.
 */
public final class Effects {

  /** How many pieces a puzzle has along its shorter side. */
  static final int PIECES = 6;

  /** How many pieces of a puzzle are still missing. */
  static final int MISSING = 3;

  /** The table under a puzzle, seen where a piece is missing. */
  static final int TABLE = 0x3A2F28;

  private static final int ORIENTATION = 0x0112;

  private Effects() {}

  /**
   * A photo with an effect.
   *
   * @param kind "bw", "negative" or "puzzle"
   * @param photo the photo's file bytes
   * @param longSide the picture's longer side in pixels; a larger photo is made smaller
   * @param seed decides which pieces a puzzle misses
   * @return the PNG file's bytes
   * @throws IOException if the photo can't be read
   */
  public static byte[] apply(
      final String kind, final byte[] photo, final int longSide, final int seed)
      throws IOException {
    final BufferedImage image = load(photo, longSide);
    switch (kind) {
      case "bw" -> tone(image, false);
      case "negative" -> tone(image, true);
      default -> puzzle(image, new Random(seed));
    }
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(image, "png", out);
    return out.toByteArray();
  }

  /** The photo upright (a phone's photo says which way is up) and no larger than asked. */
  static BufferedImage load(final byte[] photo, final int longSide) throws IOException {
    final BufferedImage read = decode(photo, longSide);
    final int turns = turns(orientation(photo));
    final boolean sideways = turns % 2 == 1;
    final int w = sideways ? read.getHeight() : read.getWidth();
    final int h = sideways ? read.getWidth() : read.getHeight();
    final double scale = Math.min(1.0, (double) longSide / Math.max(w, h));
    final int width = Math.max(1, (int) Math.round(w * scale));
    final int height = Math.max(1, (int) Math.round(h * scale));
    final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    final Graphics2D g = image.createGraphics();
    g.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    // A see-through photo gets a white ground.
    g.setColor(Color.WHITE);
    g.fillRect(0, 0, width, height);
    final AffineTransform at = new AffineTransform();
    at.translate(width / 2.0, height / 2.0);
    at.quadrantRotate(turns);
    at.scale(scale, scale);
    at.translate(-read.getWidth() / 2.0, -read.getHeight() / 2.0);
    g.drawImage(read, at, null);
    g.dispose();
    return image;
  }

  /**
   * The file decoded. A photo far larger than asked is read skipping pixels (every second, third,
   * ... in both directions), leaving at least twice the size asked for, so that a huge photo never
   * needs its whole size in memory.
   */
  private static BufferedImage decode(final byte[] photo, final int longSide) throws IOException {
    try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(photo))) {
      final Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
      if (!readers.hasNext()) throw new IOException("the photo can't be read");
      final ImageReader reader = readers.next();
      try {
        reader.setInput(in, true, true);
        final int step =
            Math.max(1, Math.max(reader.getWidth(0), reader.getHeight(0)) / (2 * longSide));
        final ImageReadParam param = reader.getDefaultReadParam();
        param.setSourceSubsampling(step, step, 0, 0);
        return reader.read(0, param);
      } finally {
        reader.dispose();
      }
    }
  }

  /** How many quarter turns clockwise bring a photo with an EXIF orientation upright. */
  static int turns(final int orientation) {
    return switch (orientation) {
      case 3 -> 2;
      case 6 -> 1;
      case 8 -> 3;
      default -> 0;
    };
  }

  /**
   * A JPEG's EXIF orientation, 1 to 8; 1 (upright) when it has none or isn't a JPEG. Only the
   * turned ones (3, 6, 8) are acted on; a phone never writes the mirrored ones.
   */
  static int orientation(final byte[] b) {
    if (b.length < 4 || u8(b, 0) != 0xFF || u8(b, 1) != 0xD8) return 1;
    int i = 2;
    while (i + 4 <= b.length && u8(b, i) == 0xFF && u8(b, i + 1) != 0xDA) {
      final int length = u16(b, i + 2, false);
      if (u8(b, i + 1) == 0xE1
          && i + 10 <= b.length
          && b[i + 4] == 'E'
          && b[i + 5] == 'x'
          && b[i + 6] == 'i'
          && b[i + 7] == 'f') {
        return tiff(b, i + 10);
      }
      i += 2 + length;
    }
    return 1;
  }

  /** The orientation in the TIFF block that starts at {@code t}. */
  private static int tiff(final byte[] b, final int t) {
    if (t + 8 > b.length) return 1;
    final boolean little = b[t] == 'I';
    final int ifd = t + (int) u32(b, t + 4, little);
    if (ifd < t || ifd + 2 > b.length) return 1;
    final int entries = u16(b, ifd, little);
    for (int k = 0; k < entries; k++) {
      final int e = ifd + 2 + 12 * k;
      if (e + 12 > b.length) return 1;
      if (u16(b, e, little) == ORIENTATION) {
        final int value = u16(b, e + 8, little);
        return value >= 1 && value <= 8 ? value : 1;
      }
    }
    return 1;
  }

  private static int u8(final byte[] b, final int i) {
    return b[i] & 0xFF;
  }

  private static int u16(final byte[] b, final int i, final boolean little) {
    return little ? u8(b, i) | u8(b, i + 1) << 8 : u8(b, i) << 8 | u8(b, i + 1);
  }

  private static long u32(final byte[] b, final int i, final boolean little) {
    return little
        ? u16(b, i, true) | (long) u16(b, i + 2, true) << 16
        : (long) u16(b, i, false) << 16 | u16(b, i + 2, false);
  }

  /** Greys a picture, or swaps its light and dark and every colour. */
  private static void tone(final BufferedImage image, final boolean negative) {
    for (int y = 0; y < image.getHeight(); y++) {
      for (int x = 0; x < image.getWidth(); x++) {
        final int rgb = image.getRGB(x, y);
        final int r = rgb >> 16 & 0xFF;
        final int g = rgb >> 8 & 0xFF;
        final int b = rgb & 0xFF;
        if (negative) {
          image.setRGB(x, y, (255 - r) << 16 | (255 - g) << 8 | (255 - b));
        } else {
          final int grey = (r * 299 + g * 587 + b * 114) / 1000;
          image.setRGB(x, y, grey << 16 | grey << 8 | grey);
        }
      }
    }
  }

  /** Cuts a picture into jigsaw pieces and takes a few of them out. */
  private static void puzzle(final BufferedImage image, final Random random) {
    final int width = image.getWidth();
    final int height = image.getHeight();
    final int cols = Math.max(PIECES, Math.round(PIECES * width / (float) height));
    final int rows = Math.max(PIECES, Math.round(PIECES * height / (float) width));
    final double w = (double) width / cols;
    final double h = (double) height / rows;
    final int[][][] tabs = tabs(rows, cols, random);
    final int[][] across = tabs[0];
    final int[][] down = tabs[1];
    final Set<Integer> gone = new HashSet<>();
    while (gone.size() < MISSING) gone.add(random.nextInt(rows * cols));
    final Graphics2D g = image.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    final float line = Math.max(1f, Math.max(width, height) / 600f);
    for (int r = 0; r < rows; r++) {
      for (int c = 0; c < cols; c++) {
        final Path2D piece =
            piece(c * w, r * h, w, h, across[r][c], down[r][c + 1], across[r + 1][c], down[r][c]);
        if (gone.contains(r * cols + c)) {
          g.setColor(new Color(TABLE));
          g.fill(piece);
        }
        g.setStroke(new BasicStroke(line * 2));
        g.setColor(new Color(0, 0, 0, 110));
        g.draw(piece);
        g.setStroke(new BasicStroke(line));
        g.setColor(new Color(255, 255, 255, 60));
        g.translate(-line, -line);
        g.draw(piece);
        g.translate(line, line);
      }
    }
    g.dispose();
  }

  /**
   * Which way the tab of each inner cut points. {@code [0][r][c]} is the cut above piece (r, c): +1
   * down, -1 up; {@code [1][r][c]} the cut to its left: +1 right, -1 left. The frame's are 0.
   */
  static int[][][] tabs(final int rows, final int cols, final Random random) {
    final int[][] across = new int[rows + 1][cols + 1];
    final int[][] down = new int[rows + 1][cols + 1];
    for (int r = 1; r < rows; r++) {
      for (int c = 0; c < cols; c++) across[r][c] = random.nextBoolean() ? 1 : -1;
    }
    for (int r = 0; r < rows; r++) {
      for (int c = 1; c < cols; c++) down[r][c] = random.nextBoolean() ? 1 : -1;
    }
    return new int[][][] {across, down};
  }

  /**
   * The outline of the piece whose corner is (x, y), clockwise from there. Each side is given the
   * way its cut's tab points, as {@link #tabs} has it.
   */
  static Path2D piece(
      final double x,
      final double y,
      final double w,
      final double h,
      final int top,
      final int right,
      final int bottom,
      final int left) {
    final Path2D piece = new Path2D.Double();
    piece.moveTo(x, y);
    edge(piece, x, y, x + w, y, top);
    edge(piece, x + w, y, x + w, y + h, -right);
    edge(piece, x + w, y + h, x, y + h, -bottom);
    edge(piece, x, y + h, x, y, left);
    piece.closePath();
    return piece;
  }

  /**
   * One side of a piece, from where the path is to (x1, y1): straight for {@code tab} 0, else with
   * a round tab that bulges to the left of the way it runs for +1 and to the right for -1.
   */
  private static void edge(
      final Path2D path,
      final double x0,
      final double y0,
      final double x1,
      final double y1,
      final int tab) {
    if (tab != 0) {
      final double dx = x1 - x0;
      final double dy = y1 - y0;
      // The tab's size follows the side's length; (nx, ny) points the way it bulges.
      final double nx = -dy * tab;
      final double ny = dx * tab;
      path.lineTo(x0 + dx * 0.40, y0 + dy * 0.40);
      path.curveTo(
          x0 + dx * 0.28 + nx * 0.12,
          y0 + dy * 0.28 + ny * 0.12,
          x0 + dx * 0.30 + nx * 0.28,
          y0 + dy * 0.30 + ny * 0.28,
          x0 + dx * 0.50 + nx * 0.28,
          y0 + dy * 0.50 + ny * 0.28);
      path.curveTo(
          x0 + dx * 0.70 + nx * 0.28,
          y0 + dy * 0.70 + ny * 0.28,
          x0 + dx * 0.72 + nx * 0.12,
          y0 + dy * 0.72 + ny * 0.12,
          x0 + dx * 0.60,
          y0 + dy * 0.60);
    }
    path.lineTo(x1, y1);
  }
}
