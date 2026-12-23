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

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * A page to colour by number, cut from a flat-coloured painting: the painting's few colours are
 * each moved to a crayon, areas too small or thin to colour are shared out among their neighbours,
 * and every area that is left gets its crayon's number where it is widest. The painter's own line
 * work (outlines, eyebrows, a smile) is lifted off first and printed as it is, as in a colouring
 * book. Under the picture is the legend: a swatch, a number and a name for each crayon. The answer
 * is the same sheet coloured in.
 */
public final class ColourByNumber {

  /**
   * The two sheets.
   *
   * @param page the page to colour, a PNG
   * @param answer the same page coloured in, a PNG
   */
  @SuppressWarnings("ArrayRecordComponent")
  public record Pages(byte[] page, byte[] answer) {}

  /** A crayon: the name the legend gives it, and its colour. */
  record Crayon(String name, int rgb) {}

  /** The crayons a page may ask for. */
  static final List<Crayon> CRAYONS =
      List.of(
          new Crayon("white", 0xFFFFFF),
          new Crayon("black", 0x222222),
          new Crayon("grey", 0x95918C),
          new Crayon("light grey", 0xCFCCC6),
          new Crayon("dark grey", 0x55565A),
          new Crayon("brown", 0x8B5A3C),
          new Crayon("dark brown", 0x4E3524),
          new Crayon("tan", 0xD9A679),
          new Crayon("peach", 0xFFBE96),
          new Crayon("cream", 0xFFF4D6),
          new Crayon("red", 0xE0283C),
          new Crayon("orange", 0xFF7538),
          new Crayon("gold", 0xFFC94D),
          new Crayon("yellow", 0xFCE883),
          new Crayon("light green", 0xC5E384),
          new Crayon("green", 0x1CAC78),
          new Crayon("dark green", 0x2E6B4F),
          new Crayon("olive", 0x8A8F3E),
          new Crayon("sky blue", 0x80DAEB),
          new Crayon("light blue", 0xC6E4F7),
          new Crayon("blue", 0x1F75FE),
          new Crayon("dark blue", 0x1A2A6C),
          new Crayon("purple", 0x926EAE),
          new Crayon("pink", 0xFFAACC),
          new Crayon("magenta", 0xC0448F),
          new Crayon("navy", 0x1D4E79),
          new Crayon("blue grey", 0x6E6E96),
          new Crayon("teal", 0x2A8C8C),
          new Crayon("salmon", 0xF28C78));

  /** The picture's width on the sheet, and the white round it. */
  static final int WIDTH = 1400;

  static final int MARGIN = 100;

  /** How many colours the painting is gathered into before each is moved to a crayon. */
  static final int COLOURS = 12;

  /**
   * The smallest area left to colour, in pixels, and the least room from its middle to its edge.
   */
  static final int SMALLEST = 700;

  static final int THINNEST = 6;

  /** The widest stroke taken for the painter's line work, as half its width in pixels. */
  static final int STROKE = 9;

  /** How dark (CIE lightness) line work is. */
  static final float DARK = 32;

  /** The radius within which a pixel takes the commonest colour round it. */
  static final int SMOOTH = 4;

  /** One pixel of distance: distances count three to a pixel across and four on the slant. */
  static final int STEP = 3;

  /** The largest type a title at the head of the page is set in. */
  static final int TITLE = 56;

  /** The legend: the gap above it, a row's height, crayons to a row, a column's width, a swatch. */
  static final int LEGEND_GAP = 50;

  static final int LEGEND_ROW = 80;
  static final int LEGEND_ACROSS = 4;
  static final int LEGEND_COLUMN = WIDTH / LEGEND_ACROSS;
  static final int SWATCH = 56;

  static final int PAPER = 0xFFFFFF;
  static final int INK = 0x2E2E2E;
  static final int EDGE = 0x8A8A8A;
  static final int FIGURE = 0x6A6A6A;

  private static final int FAR = 1 << 20;

  /** The sheets' type, at size 100: plain for numbers and the legend, bold for the title. */
  private static final Font PLAIN = new Font("Helvetica Neue", Font.PLAIN, 100);

  private static final Font BOLD = new Font("Helvetica Neue", Font.BOLD, 100);

  private ColourByNumber() {}

  /**
   * The page and its answer for a painting.
   *
   * @param painted the painting's file bytes
   * @param title a title for the head of the page to colour; empty for none
   * @return the two sheets
   * @throws IOException if the painting can't be read
   */
  public static Pages of(final byte[] painted, final String title) throws IOException {
    final BufferedImage read = ImageIO.read(new ByteArrayInputStream(painted));
    if (read == null) throw new IOException("the painted picture can't be read");
    final int h = Math.round(read.getHeight() * (float) WIDTH / read.getWidth());
    final BufferedImage picture = new BufferedImage(WIDTH, h, BufferedImage.TYPE_INT_RGB);
    final Graphics2D g = picture.createGraphics();
    g.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.drawImage(read, 0, 0, WIDTH, h, null);
    final int[] rgb = picture.getRGB(0, 0, WIDTH, h, null, 0, WIDTH);

    final boolean[] ink = ink(rgb, WIDTH, h, STROKE);
    final int[] label = crayons(rgb, near(ink, WIDTH, h, STEP * STEP), COLOURS);
    spread(label, near(ink, WIDTH, h, STEP * STEP), WIDTH);
    final int[] smooth = mode(mode(label, WIDTH, h, SMOOTH), WIDTH, h, SMOOTH);
    settle(smooth, WIDTH, h, SMALLEST, THINNEST);
    return new Pages(sheet(smooth, ink, h, title, false), sheet(smooth, ink, h, "", true));
  }

  /** A colour in CIE L*a*b*, where distance is how different two colours look. */
  static float[] lab(final int rgb) {
    final double r = linear((rgb >> 16 & 0xFF) / 255.0);
    final double g = linear((rgb >> 8 & 0xFF) / 255.0);
    final double b = linear((rgb & 0xFF) / 255.0);
    final double x = curve((0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047);
    final double y = curve(0.2126 * r + 0.7152 * g + 0.0722 * b);
    final double z = curve((0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883);
    return new float[] {(float) (116 * y - 16), (float) (500 * (x - y)), (float) (200 * (y - z))};
  }

  private static double linear(final double v) {
    return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
  }

  private static double curve(final double t) {
    return t > 0.008856 ? Math.cbrt(t) : 7.787 * t + 16 / 116.0;
  }

  /** Which of a set of colours is nearest a colour; the first of them when several are. */
  static int nearest(final float[][] set, final float... colour) {
    int best = 0;
    for (int j = 1; j < set.length; j++) {
      if (apart(set[j], colour) < apart(set[best], colour)) best = j;
    }
    return best;
  }

  private static float apart(final float[] a, final float... b) {
    final float l = a[0] - b[0];
    final float m = a[1] - b[1];
    final float n = a[2] - b[2];
    return l * l + m * m + n * n;
  }

  /**
   * How far each pixel is from the nearest seed, three to a pixel across and four on the slant;
   * more than a million where there is no seed at all.
   */
  static int[] away(final boolean[] seed, final int w, final int h) {
    final int[] d = new int[seed.length];
    for (int i = 0; i < d.length; i++) d[i] = seed[i] ? 0 : FAR;
    for (int y = 0; y < h; y++) {
      for (int x = 0; x < w; x++) {
        final int i = y * w + x;
        if (x > 0) d[i] = Math.min(d[i], d[i - 1] + STEP);
        if (y > 0) d[i] = Math.min(d[i], d[i - w] + STEP);
        if (x > 0 && y > 0) d[i] = Math.min(d[i], d[i - w - 1] + STEP + 1);
        if (x < w - 1 && y > 0) d[i] = Math.min(d[i], d[i - w + 1] + STEP + 1);
      }
    }
    for (int y = h - 1; y >= 0; y--) {
      for (int x = w - 1; x >= 0; x--) {
        final int i = y * w + x;
        if (x < w - 1) d[i] = Math.min(d[i], d[i + 1] + STEP);
        if (y < h - 1) d[i] = Math.min(d[i], d[i + w] + STEP);
        if (x < w - 1 && y < h - 1) d[i] = Math.min(d[i], d[i + w + 1] + STEP + 1);
        if (x > 0 && y < h - 1) d[i] = Math.min(d[i], d[i + w - 1] + STEP + 1);
      }
    }
    return d;
  }

  /** The pixels no further than a distance from a seed. */
  static boolean[] near(final boolean[] seed, final int w, final int h, final int distance) {
    final int[] away = away(seed, w, h);
    final boolean[] near = new boolean[seed.length];
    for (int i = 0; i < near.length; i++) near[i] = away[i] <= distance;
    return near;
  }

  /**
   * The painter's line work: dark pixels in strokes no wider than twice the given half-width. A
   * wide dark patch (a pair of jeans, a nose) is not line work, nor are the dark pixels within a
   * stroke's reach of its middle.
   */
  static boolean[] ink(final int[] rgb, final int w, final int h, final int stroke) {
    final boolean[] dark = new boolean[rgb.length];
    final boolean[] light = new boolean[rgb.length];
    for (int i = 0; i < rgb.length; i++) {
      dark[i] = lab(rgb[i])[0] < DARK;
      light[i] = !dark[i];
    }
    final int[] fromLight = away(light, w, h);
    final boolean[] core = new boolean[rgb.length];
    for (int i = 0; i < rgb.length; i++) core[i] = fromLight[i] >= stroke * STEP;
    final boolean[] thick = near(core, w, h, (stroke + 2) * STEP);
    final boolean[] ink = new boolean[rgb.length];
    for (int i = 0; i < rgb.length; i++) ink[i] = dark[i] && !thick[i];
    return ink;
  }

  /**
   * Each pixel's crayon: the picture's own colours, gathered into a few (k-means, from starts that
   * are as far from each other as the picture allows), each then moved to the nearest crayon.
   *
   * @param rgb the picture
   * @param skip the pixels left out of the gathering (line work and its fringe)
   * @param colours how many colours to gather into
   * @return an index into {@link #CRAYONS} for every pixel
   */
  static int[] crayons(final int[] rgb, final boolean[] skip, final int colours) {
    final float[][] lab = new float[rgb.length][];
    for (int i = 0; i < rgb.length; i++) lab[i] = lab(rgb[i]);
    final List<float[]> sample = new ArrayList<>();
    for (int i = 0; i < rgb.length; i += 37) if (!skip[i]) sample.add(lab[i]);
    if (sample.isEmpty()) sample.add(lab[0]);
    final float[][] centres = new float[colours][];
    centres[0] = sample.get(sample.size() / 2);
    for (int j = 1; j < colours; j++) {
      float furthest = -1;
      for (final float[] s : sample) {
        float least = Float.MAX_VALUE;
        for (int q = 0; q < j; q++) least = Math.min(least, apart(s, centres[q]));
        if (least > furthest) {
          furthest = least;
          centres[j] = s;
        }
      }
    }
    for (int round = 0; round < 15; round++) {
      final float[][] sum = new float[colours][3];
      final int[] count = new int[colours];
      for (final float[] s : sample) {
        final int c = nearest(centres, s);
        count[c]++;
        for (int d = 0; d < 3; d++) sum[c][d] += s[d];
      }
      for (int j = 0; j < colours; j++) {
        if (count[j] > 0) {
          centres[j] =
              new float[] {sum[j][0] / count[j], sum[j][1] / count[j], sum[j][2] / count[j]};
        }
      }
    }
    final float[][] crayons = new float[CRAYONS.size()][];
    for (int c = 0; c < crayons.length; c++) crayons[c] = lab(CRAYONS.get(c).rgb());
    final int[] crayon = new int[colours];
    for (int j = 0; j < colours; j++) crayon[j] = nearest(crayons, centres[j]);
    final int[] label = new int[rgb.length];
    for (int i = 0; i < rgb.length; i++) label[i] = crayon[nearest(centres, lab[i])];
    return label;
  }

  /**
   * Gives every open pixel the label that reaches it first, a pixel at a time, from a pixel that is
   * not open. Open pixels nothing reaches keep their own.
   */
  static void spread(final int[] label, final boolean[] given, final int w) {
    final boolean[] open = given.clone();
    final int[] line = new int[label.length];
    int head = 0;
    int tail = 0;
    for (int i = 0; i < label.length; i++) if (!open[i]) line[tail++] = i;
    while (head < tail) {
      final int i = line[head++];
      final int x = i % w;
      for (final int next : new int[] {x > 0 ? i - 1 : -1, x < w - 1 ? i + 1 : -1, i - w, i + w}) {
        if (next < 0 || next >= label.length || !open[next]) continue;
        open[next] = false;
        label[next] = label[i];
        line[tail++] = next;
      }
    }
  }

  /**
   * Smooths the areas' edges: each pixel takes the label commonest within a radius of it (its own
   * when that is as common as any).
   */
  static int[] mode(final int[] label, final int w, final int h, final int radius) {
    final int[] out = new int[label.length];
    final int[] seen = new int[CRAYONS.size()];
    for (int y = 0; y < h; y++) {
      for (int x = 0; x < w; x++) {
        Arrays.fill(seen, 0);
        for (int yy = Math.max(0, y - radius); yy <= Math.min(h - 1, y + radius); yy++) {
          for (int xx = Math.max(0, x - radius); xx <= Math.min(w - 1, x + radius); xx++) {
            if ((xx - x) * (xx - x) + (yy - y) * (yy - y) > radius * radius) continue;
            seen[label[yy * w + xx]]++;
          }
        }
        int best = label[y * w + x];
        for (int c = 0; c < seen.length; c++) if (seen[c] > seen[best]) best = c;
        out[y * w + x] = best;
      }
    }
    return out;
  }

  /**
   * Numbers the areas: pixels of one label that touch along a side are one area.
   *
   * @param label each pixel's label
   * @param area filled with each pixel's area, numbered from 0 in reading order
   * @return how many areas there are
   */
  static int areas(final int[] label, final int[] area, final int w) {
    Arrays.fill(area, -1);
    final int[] stack = new int[label.length];
    int count = 0;
    for (int start = 0; start < label.length; start++) {
      if (area[start] >= 0) continue;
      int top = 0;
      stack[top++] = start;
      area[start] = count;
      while (top > 0) {
        final int i = stack[--top];
        final int x = i % w;
        for (final int next :
            new int[] {x > 0 ? i - 1 : -1, x < w - 1 ? i + 1 : -1, i - w, i + w}) {
          if (next < 0 || next >= label.length || area[next] >= 0 || label[next] != label[i]) {
            continue;
          }
          area[next] = count;
          stack[top++] = next;
        }
      }
      count++;
    }
    return count;
  }

  /**
   * How far each pixel is from the edge of its area (see {@link #away}): nought on a pixel beside
   * another area, at the picture's edge, or that is blocked.
   *
   * @param blocked pixels that count as edge whatever their area: line work a number must clear
   */
  static int[] room(final int[] area, final boolean[] blocked, final int w, final int h) {
    final boolean[] edge = new boolean[area.length];
    for (int y = 0; y < h; y++) {
      for (int x = 0; x < w; x++) {
        final int i = y * w + x;
        edge[i] =
            blocked[i]
                || x == 0
                || y == 0
                || x == w - 1
                || y == h - 1
                || area[i - 1] != area[i]
                || area[i + 1] != area[i]
                || area[i - w] != area[i]
                || area[i + w] != area[i];
      }
    }
    return away(edge, w, h);
  }

  /**
   * Shares out the areas too small or too thin to colour among their neighbours, until none is
   * left: an area of fewer pixels than the smallest, or with nowhere as far as the thinnest from
   * its edge.
   */
  static void settle(
      final int[] label, final int w, final int h, final int smallest, final int thinnest) {
    final int[] area = new int[label.length];
    for (int round = 0; round < 30; round++) {
      final int count = areas(label, area, w);
      final int[] room = room(area, new boolean[label.length], w, h);
      final int[] size = new int[count];
      final int[] widest = new int[count];
      for (int i = 0; i < label.length; i++) {
        size[area[i]]++;
        widest[area[i]] = Math.max(widest[area[i]], room[i]);
      }
      final boolean[] open = new boolean[label.length];
      boolean any = false;
      for (int i = 0; i < label.length; i++) {
        open[i] = size[area[i]] < smallest || widest[area[i]] < thinnest * STEP;
        any |= open[i];
      }
      if (!any) return;
      spread(label, open, w);
    }
  }

  /**
   * The crayons a picture uses, the one that covers most first: the legend's order, and so each
   * crayon's number less one.
   */
  static List<Integer> used(final int... label) {
    final int[] covers = new int[CRAYONS.size()];
    for (final int crayon : label) covers[crayon]++;
    final List<Integer> used = new ArrayList<>();
    for (int c = 0; c < covers.length; c++) if (covers[c] > 0) used.add(c);
    used.sort((a, b) -> Integer.compare(covers[b], covers[a]));
    return used;
  }

  /** How tall a sheet is for a picture of a height with a legend of so many crayons. */
  static int sheetHeight(final int h, final int crayons) {
    final int rows = (crayons + LEGEND_ACROSS - 1) / LEGEND_ACROSS;
    return MARGIN + h + LEGEND_GAP + rows * LEGEND_ROW + MARGIN / 2;
  }

  /** The type size of an area's number: larger with more room, and smaller for two figures. */
  static float figureSize(final int room, final int figures) {
    final double pixels = room / (double) STEP;
    return (float) Math.min(26, Math.max(10, pixels * (figures > 1 ? 0.95 : 1.3)));
  }

  /**
   * The type size of the title at the head of the page: {@link #TITLE} at most, smaller when the
   * title would be wider than the picture.
   *
   * @param unit the title's width at size 1
   */
  static float titleSize(final double unit) {
    return (float) Math.min(TITLE, WIDTH / unit);
  }

  /**
   * One sheet: the picture's areas (coloured in for the answer) with a line between them and round
   * the picture, the line work, each area's number (on the page to colour), the legend, the title.
   */
  private static byte[] sheet(
      final int[] label, final boolean[] ink, final int h, final String title, final boolean answer)
      throws IOException {
    final int[] area = new int[label.length];
    final int count = areas(label, area, WIDTH);
    final int[] room = room(area, ink, WIDTH, h);
    final List<Integer> used = used(label);
    final int[] pixels = new int[label.length];
    for (int i = 0; i < pixels.length; i++) {
      final int fill = answer ? CRAYONS.get(label[i]).rgb() : PAPER;
      final int line = ink[i] ? INK : EDGE;
      pixels[i] = room[i] == 0 ? line : fill;
    }
    final BufferedImage sheet =
        new BufferedImage(
            WIDTH + 2 * MARGIN, sheetHeight(h, used.size()), BufferedImage.TYPE_INT_RGB);
    final Graphics2D g = sheet.createGraphics();
    g.setColor(new Color(PAPER));
    g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
    sheet.setRGB(MARGIN, MARGIN, WIDTH, h, pixels, 0, WIDTH);
    g.addRenderingHints(
        Map.of(
            RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON,
            RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON));
    if (!answer) figures(g, area, room, label, used, count);
    legend(g, used, MARGIN + h + LEGEND_GAP);
    g.setColor(new Color(INK));
    g.setFont(BOLD.deriveFont(titleSize(g.getFontMetrics(BOLD).stringWidth(title) / 100.0)));
    final FontMetrics metrics = g.getFontMetrics();
    g.drawString(
        title,
        (sheet.getWidth() - metrics.stringWidth(title)) / 2f,
        (MARGIN + metrics.getAscent() - metrics.getDescent()) / 2f);
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(sheet, "png", out);
    return out.toByteArray();
  }

  /**
   * Each area's number, where the area has most room clear of its edge and of line work (the last
   * such place, reading across and down).
   */
  private static void figures(
      final Graphics2D g,
      final int[] area,
      final int[] room,
      final int[] label,
      final List<Integer> used,
      final int count) {
    final int[] at = new int[count];
    final int[] most = new int[count];
    for (int i = 0; i < area.length; i++) {
      if (room[i] >= most[area[i]]) {
        most[area[i]] = room[i];
        at[area[i]] = i;
      }
    }
    g.setColor(new Color(FIGURE));
    for (int a = 0; a < count; a++) {
      final String text = String.valueOf(used.indexOf(label[at[a]]) + 1);
      g.setFont(PLAIN.deriveFont(figureSize(most[a], text.length())));
      final FontMetrics metrics = g.getFontMetrics();
      g.drawString(
          text,
          MARGIN + at[a] % WIDTH - metrics.stringWidth(text) / 2f,
          MARGIN + at[a] / WIDTH + (metrics.getAscent() - metrics.getDescent()) / 2f);
    }
  }

  /** The legend: for each crayon a swatch, its number and its name, four to a row. */
  private static void legend(final Graphics2D g, final List<Integer> used, final int top) {
    g.setFont(PLAIN.deriveFont(28f));
    for (int u = 0; u < used.size(); u++) {
      final Crayon crayon = CRAYONS.get(used.get(u));
      final int x = MARGIN + u % LEGEND_ACROSS * LEGEND_COLUMN;
      final int y = top + u / LEGEND_ACROSS * LEGEND_ROW;
      g.setColor(new Color(INK));
      g.fillRoundRect(x, y, SWATCH, SWATCH, 12, 12);
      g.drawString((u + 1) + "  " + crayon.name(), x + SWATCH + 16, y + 38);
      g.setColor(new Color(crayon.rgb()));
      g.fillRoundRect(x + 2, y + 2, SWATCH - 4, SWATCH - 4, 10, 10);
    }
  }
}
