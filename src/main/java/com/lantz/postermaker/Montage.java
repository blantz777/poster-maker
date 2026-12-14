package com.lantz.postermaker;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * The pictures put together from several paintings: a photo booth strip (four frames, one under the
 * other) and a sheet of ages (the photo and three older pictures, two by two, each with its age
 * under it). Both are on dark paper with room at the foot for the title.
 */
public final class Montage {

  /** The paper between and around the pictures. */
  static final int PAPER = 0x16130F;

  /** The colour of the line under a picture on the sheet of ages. */
  static final int INK = 0xE6E6E6;

  /** A strip frame's side on the strip, in pixels. */
  static final int FRAME = 512;

  /** The paper around a strip's frames. */
  static final int STRIP_GAP = 32;

  /** The room under a strip's last frame, for the title. */
  static final int STRIP_FOOT = 224;

  /** A picture's size on the sheet of ages. */
  static final int PANEL_WIDTH = 512;

  static final int PANEL_HEIGHT = 744;

  /** The paper around the pictures of a sheet of ages. */
  static final int SHEET_GAP = 24;

  /** The room under each of its pictures, for the age. */
  static final int LABEL = 56;

  /** The room at its foot, for the title. */
  static final int SHEET_FOOT = 200;

  private Montage() {}

  /**
   * A photo booth strip.
   *
   * @param frames the pictures, first at the top
   * @return the PNG file's bytes
   * @throws IOException if a frame can't be read
   */
  public static byte[] strip(final List<byte[]> frames) throws IOException {
    final List<Rectangle> places = stripPlaces(frames.size());
    final Rectangle last = places.get(places.size() - 1);
    final BufferedImage sheet =
        new BufferedImage(
            FRAME + 2 * STRIP_GAP, last.y + last.height + STRIP_FOOT, BufferedImage.TYPE_INT_RGB);
    final Graphics2D g = paper(sheet);
    for (int k = 0; k < frames.size(); k++) cover(g, read(frames.get(k)), places.get(k));
    g.dispose();
    return png(sheet);
  }

  /** Where a strip's frames go, first at the top. */
  static List<Rectangle> stripPlaces(final int frames) {
    final List<Rectangle> places = new ArrayList<>();
    for (int k = 0; k < frames; k++) {
      places.add(new Rectangle(STRIP_GAP, STRIP_GAP + k * (FRAME + STRIP_GAP), FRAME, FRAME));
    }
    return places;
  }

  /**
   * A sheet of ages: pictures two to a row, each with a line under it.
   *
   * @param pictures the pictures in reading order: the photo first, then the older ones
   * @param labels the line under each ("Now", "About 60")
   * @return the PNG file's bytes
   * @throws IOException if a picture can't be read
   */
  public static byte[] ages(final List<BufferedImage> pictures, final List<String> labels)
      throws IOException {
    final List<Rectangle> places = sheetPlaces(pictures.size());
    final Rectangle last = places.get(places.size() - 1);
    final BufferedImage sheet =
        new BufferedImage(
            2 * PANEL_WIDTH + 3 * SHEET_GAP,
            last.y + last.height + LABEL + SHEET_FOOT,
            BufferedImage.TYPE_INT_RGB);
    final Graphics2D g = paper(sheet);
    g.setRenderingHint(
        RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setFont(new Font("Helvetica Neue", Font.PLAIN, LABEL / 2));
    final FontMetrics metrics = g.getFontMetrics();
    for (int k = 0; k < pictures.size(); k++) {
      final Rectangle place = places.get(k);
      cover(g, pictures.get(k), place);
      g.setColor(new Color(INK));
      final String label = labels.get(k);
      g.drawString(
          label,
          place.x + (place.width - metrics.stringWidth(label)) / 2,
          place.y + place.height + (LABEL + metrics.getAscent() - metrics.getDescent()) / 2);
    }
    g.dispose();
    return png(sheet);
  }

  /** Where the pictures of a sheet of ages go, in reading order. */
  static List<Rectangle> sheetPlaces(final int pictures) {
    final List<Rectangle> places = new ArrayList<>();
    for (int k = 0; k < pictures; k++) {
      places.add(
          new Rectangle(
              SHEET_GAP + k % 2 * (PANEL_WIDTH + SHEET_GAP),
              SHEET_GAP + k / 2 * (PANEL_HEIGHT + LABEL + SHEET_GAP),
              PANEL_WIDTH,
              PANEL_HEIGHT));
    }
    return places;
  }

  /**
   * The room a kind's picture leaves at its foot for the words: a strip's, a sheet of ages', or 0
   * for a picture that isn't put together here.
   */
  public static int foot(final String kind) {
    return switch (kind) {
      case Kind.STRIP -> STRIP_FOOT;
      case Kind.AGES -> SHEET_FOOT;
      default -> 0;
    };
  }

  /**
   * Letters a strip or a sheet of ages in the room at its foot, so no word covers a picture: the
   * title, and under it the tagline and the credit on one smaller line.
   *
   * @param art the picture without words
   * @param foot the height of the room at its foot
   * @param poster the words
   * @return the PNG file's bytes
   * @throws IOException if the picture can't be read
   */
  public static byte[] words(final byte[] art, final int foot, final Poster poster)
      throws IOException {
    final BufferedImage picture = read(art);
    final BufferedImage sheet =
        new BufferedImage(picture.getWidth(), picture.getHeight(), BufferedImage.TYPE_INT_RGB);
    final Graphics2D g = sheet.createGraphics();
    g.drawImage(picture, 0, 0, null);
    g.setRenderingHint(
        RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    final String small =
        poster.tagline().isEmpty() || poster.credit().isEmpty()
            ? poster.tagline() + poster.credit()
            : poster.tagline() + " · " + poster.credit();
    final int top = sheet.getHeight() - foot;
    final int title = small.isEmpty() ? foot : foot * 5 / 8;
    line(g, poster.title(), Font.BOLD, 0xFFFFFF, sheet.getWidth(), top, title);
    line(g, small, Font.PLAIN, INK, sheet.getWidth(), top + title, foot - title);
    g.dispose();
    return png(sheet);
  }

  /**
   * One line in the middle of a band across the sheet, as large as the band allows and no wider
   * than nine tenths of the sheet.
   */
  private static void line(
      final Graphics2D g,
      final String text,
      final int style,
      final int colour,
      final int width,
      final int top,
      final int room) {
    final float size = room * 0.6f;
    final Font font = new Font("Helvetica Neue", style, 1).deriveFont(size);
    final double wide = g.getFontMetrics(font).stringWidth(text);
    final double most = width * 0.9;
    g.setFont(wide > most ? font.deriveFont((float) (size * most / wide)) : font);
    final FontMetrics metrics = g.getFontMetrics();
    g.setColor(new Color(colour));
    g.drawString(
        text,
        (width - metrics.stringWidth(text)) / 2,
        top + (room + metrics.getAscent() - metrics.getDescent()) / 2);
  }

  /**
   * The part of a picture that fills a place of another shape: as much of it as fits, from its
   * middle across and, since heads are near the top, from a little above its middle down.
   */
  static Rectangle crop(final int width, final int height, final Rectangle place) {
    final double scale = Math.max((double) place.width / width, (double) place.height / height);
    final int w = (int) Math.min(width, Math.round(place.width / scale));
    final int h = (int) Math.min(height, Math.round(place.height / scale));
    return new Rectangle((width - w) / 2, (height - h) / 3, w, h);
  }

  private static void cover(final Graphics2D g, final BufferedImage picture, final Rectangle to) {
    final Rectangle from = crop(picture.getWidth(), picture.getHeight(), to);
    g.drawImage(
        picture,
        to.x,
        to.y,
        to.x + to.width,
        to.y + to.height,
        from.x,
        from.y,
        from.x + from.width,
        from.y + from.height,
        null);
  }

  private static Graphics2D paper(final BufferedImage sheet) {
    final Graphics2D g = sheet.createGraphics();
    g.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setColor(new Color(PAPER));
    g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
    return g;
  }

  static BufferedImage read(final byte[] file) throws IOException {
    final BufferedImage picture = ImageIO.read(new ByteArrayInputStream(file));
    if (picture == null) throw new IOException("a painted picture can't be read");
    return picture;
  }

  private static byte[] png(final BufferedImage sheet) throws IOException {
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(sheet, "png", out);
    return out.toByteArray();
  }
}
