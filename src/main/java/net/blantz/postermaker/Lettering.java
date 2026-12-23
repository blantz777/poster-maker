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
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Letters a poster's words onto its painted picture. The picture model can't spell small text, so
 * the picture is painted without words and they are drawn here, exactly as typed.
 */
public final class Lettering {

  /** The widest a line may be, as a share of the poster's width. */
  static final double LINE_WIDTH = 0.88;

  /** The tallest a title's letters may be, as a share of the poster's height. */
  static final double TITLE_SIZE = 0.11;

  /** The tallest the title's lines may be together, so they stay clear of the faces. */
  static final double TITLE_HEIGHT = 0.19;

  static final double TAGLINE_SIZE = 0.03;
  static final double CREDIT_SIZE = 0.017;
  static final int TITLE_LINES = 3;
  static final int TAGLINE_LINES = 2;

  /** The smallest a font is shrunk to before its text is simply cut to the lines allowed. */
  static final double SMALLEST = 0.25;

  private static final String PLAIN_FONT = "Helvetica Neue";

  private Lettering() {}

  /**
   * The lettered poster.
   *
   * @param art the painted picture's PNG bytes
   * @param style how the words are set
   * @param poster the words
   * @return the poster's PNG bytes
   * @throws IOException if {@code art} isn't a picture
   */
  public static byte[] letter(final byte[] art, final Style style, final Poster poster)
      throws IOException {
    final BufferedImage painted = ImageIO.read(new ByteArrayInputStream(art));
    if (painted == null) throw new IOException("the painted picture can't be read");
    final int width = painted.getWidth();
    final int height = painted.getHeight();
    final BufferedImage sheet = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    final Graphics2D g = sheet.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(
          RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.drawImage(painted, 0, 0, null);
      shade(g, width, height);

      final String title = style.upper() ? poster.title().toUpperCase(Locale.ROOT) : poster.title();
      final Block titleBlock =
          fit(
              g,
              title,
              new Font(style.font(), style.italic() ? Font.BOLD | Font.ITALIC : Font.BOLD, 1),
              height * TITLE_SIZE,
              width * LINE_WIDTH,
              TITLE_LINES,
              height * TITLE_HEIGHT);
      final Block tagline =
          fit(
              g,
              poster.tagline(),
              new Font(PLAIN_FONT, Font.ITALIC, 1),
              height * TAGLINE_SIZE,
              width * LINE_WIDTH,
              TAGLINE_LINES,
              height);
      final Block credit =
          fit(
              g,
              poster.credit().toUpperCase(Locale.ROOT),
              new Font(PLAIN_FONT, Font.PLAIN, 1).deriveFont(Map.of(TextAttribute.TRACKING, 0.12)),
              height * CREDIT_SIZE,
              width * LINE_WIDTH,
              1,
              height);

      final Color color = new Color(style.color());
      final double margin = height * 0.045;
      final double gap = height * 0.014;
      // The credit always sits at the very foot; the title and tagline take the head and the foot
      // between them, the title where the style puts it.
      double foot = height - margin;
      foot = up(g, credit, width, foot, new Color(0xE6E6E6)) - (credit.lines().isEmpty() ? 0 : gap);
      if (style.titleBelow()) {
        up(g, titleBlock, width, foot, color);
        down(g, tagline, width, margin, Color.WHITE);
      } else {
        final double under = down(g, titleBlock, width, margin, color);
        if (tagline.height() + under + gap < height * 0.3) {
          down(g, tagline, width, under + gap, Color.WHITE);
        } else {
          up(g, tagline, width, foot, Color.WHITE);
        }
      }
    } finally {
      g.dispose();
    }
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(sheet, "png", out);
    return out.toByteArray();
  }

  /** Darkens the head and the foot of the picture so light letters read on any picture. */
  private static void shade(final Graphics2D g, final int width, final int height) {
    final Color dark = new Color(0, 0, 0, 170);
    final Color clear = new Color(0, 0, 0, 0);
    final int head = (int) (height * 0.34);
    g.setPaint(new GradientPaint(0, 0, dark, 0, head, clear));
    g.fillRect(0, 0, width, head);
    final int foot = (int) (height * 0.36);
    g.setPaint(new GradientPaint(0, height - foot, clear, 0, height, dark));
    g.fillRect(0, height - foot, width, foot);
  }

  /**
   * Lines of text in a font.
   *
   * @param lines the lines; none for empty text
   * @param font the font they are set in
   * @param leading the distance from one line's baseline to the next
   */
  record Block(List<String> lines, Font font, double leading) {

    double height() {
      return lines.size() * leading;
    }
  }

  /**
   * Breaks text into at most {@code maxLines} lines no wider than {@code maxWidth} and together no
   * taller than {@code maxHeight}, in the largest font up to {@code size} that allows it. Text too
   * long even at the smallest size is cut, with an ellipsis.
   */
  static Block fit(
      final Graphics2D g,
      final String text,
      final Font family,
      final double size,
      final double maxWidth,
      final int maxLines,
      final double maxHeight) {
    final String[] words = text.strip().split("\\s+");
    if (words[0].isEmpty()) return new Block(List.of(), family, 0);
    final FontRenderContext context = g.getFontRenderContext();
    double scale = 1.0;
    while (true) {
      final Font font = family.deriveFont((float) (size * scale));
      final List<String> lines = wrap(words, font, context, maxWidth);
      final boolean fits =
          lines.size() <= maxLines
              && lines.size() * leading(font) <= maxHeight
              && lines.stream().allMatch(l -> width(l, font, context) <= maxWidth);
      if (fits || scale <= SMALLEST) {
        return new Block(fits ? lines : cut(lines, maxLines), font, leading(font));
      }
      scale -= 0.05;
    }
  }

  private static double leading(final Font font) {
    return font.getSize2D() * 1.08;
  }

  /** Words gathered greedily into lines; a single word wider than the line stands alone. */
  private static List<String> wrap(
      final String[] words, final Font font, final FontRenderContext context, final double max) {
    final List<String> lines = new ArrayList<>();
    String line = words[0];
    for (int i = 1; i < words.length; i++) {
      final String longer = line + " " + words[i];
      if (width(longer, font, context) <= max) {
        line = longer;
      } else {
        lines.add(line);
        line = words[i];
      }
    }
    lines.add(line);
    return lines;
  }

  private static List<String> cut(final List<String> lines, final int maxLines) {
    if (lines.size() <= maxLines) return lines;
    final List<String> kept = new ArrayList<>(lines.subList(0, maxLines));
    kept.set(maxLines - 1, kept.get(maxLines - 1) + "…");
    return kept;
  }

  private static double width(final String line, final Font font, final FontRenderContext c) {
    return font.getStringBounds(line, c).getWidth();
  }

  /** Draws a block downwards from {@code top}; answers where it ends. */
  private static double down(
      final Graphics2D g, final Block block, final int width, final double top, final Color color) {
    double baseline = top + block.font().getSize2D() * 0.82;
    for (final String line : block.lines()) {
      draw(g, line, block.font(), width, baseline, color);
      baseline += block.leading();
    }
    return top + block.height();
  }

  /** Draws a block so that it ends at {@code bottom}; answers where it starts. */
  private static double up(
      final Graphics2D g,
      final Block block,
      final int width,
      final double bottom,
      final Color color) {
    final double top = bottom - block.height();
    down(g, block, width, top, color);
    return top;
  }

  /**
   * One centred line: a soft dark edge, then the letters, squeezed if still wider than the sheet.
   */
  private static void draw(
      final Graphics2D g,
      final String line,
      final Font font,
      final int width,
      final double baseline,
      final Color color) {
    final TextLayout layout = new TextLayout(line, font, g.getFontRenderContext());
    final double advance = layout.getAdvance();
    final double squeeze = Math.min(1.0, width * LINE_WIDTH / advance);
    final AffineTransform place =
        AffineTransform.getTranslateInstance((width - advance * squeeze) / 2, baseline);
    place.scale(squeeze, 1);
    final Shape letters = layout.getOutline(place);
    g.setColor(new Color(0, 0, 0, 190));
    g.setStroke(
        new BasicStroke(
            Math.max(2f, font.getSize2D() * 0.09f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(letters);
    g.setColor(color);
    g.fill(letters);
  }
}
