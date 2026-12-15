package com.lantz.postermaker;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import javax.imageio.ImageIO;

/** Test pictures and posters. */
final class Pictures {

  static final String ID = "0f8fad5b-d9cb-469f-a165-70867728950e";
  static final Instant NOW = Instant.parse("2026-12-13T12:00:00Z");

  private Pictures() {}

  /** A plain grey PNG. */
  static byte[] png(final int width, final int height) {
    final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    final Graphics2D g = image.createGraphics();
    g.setColor(new Color(0x808080));
    g.fillRect(0, 0, width, height);
    g.dispose();
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    try {
      ImageIO.write(image, "png", out);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return out.toByteArray();
  }

  static BufferedImage read(final byte[] png) throws IOException {
    return ImageIO.read(new ByteArrayInputStream(png));
  }

  static Poster poster(final String title, final String tagline, final String credit) {
    return new Poster(ID, "action", title, tagline, credit, 1, "", 0, false, 0, "", NOW);
  }

  static PosterMakerProperties props(final String url, final String dir) {
    return new PosterMakerProperties(url, 5, 320, 480, dir, 3, 2, 1, 3, 4096, 1_000_000);
  }
}
