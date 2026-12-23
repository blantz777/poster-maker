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

  /** A shelf that keeps an outside picture a day for sure and a week at most, read at NOW. */
  static Shelf shelf(final PosterStore store, final net.blantz.appcommons.Makers makers) {
    return new Shelf(
        store, makers, new Keep(24, 7), java.time.Clock.fixed(NOW, java.time.ZoneOffset.UTC));
  }

  /** A demo gate that is open: on the demo address, no end to the day, no work asked for. */
  static DemoGate demo() {
    return new DemoGate(
        new DemoUse(Integer.MAX_VALUE, 0, "../demo/posters/"),
        new net.blantz.appcommons.DailyBudget(null, Integer.MAX_VALUE, java.time.Clock.systemUTC()),
        new net.blantz.appcommons.ProofOfWork(
            0, java.time.Duration.ofMinutes(10), java.time.Clock.systemUTC()),
        () -> true,
        () -> null);
  }

  static PosterMakerProperties props(final String url, final String dir) {
    return new PosterMakerProperties(url, 5, 320, 480, dir, 3, 2, 1, 3, 4096, 1_000_000);
  }

  /** Safety that looks at no picture and reads no words: everything passes. */
  static Safety safety(final PosterStore store, final java.nio.file.Path dir) {
    return safety(null, store, dir);
  }

  /**
   * Safety whose words are read by {@code reader}, with its reports and records under {@code dir};
   * two reports an hour from one address, the time fixed at NOW.
   */
  static Safety safety(
      final net.blantz.appcommons.SafetyCheck reader,
      final PosterStore store,
      final java.nio.file.Path dir) {
    final java.time.Clock clock = java.time.Clock.fixed(NOW, java.time.ZoneOffset.UTC);
    return new Safety(
        null,
        reader,
        new net.blantz.appcommons.Reports(dir.resolve("reports"), clock),
        new net.blantz.appcommons.MakerRecords(
            dir.resolve("records.jsonl"), java.time.Duration.ofDays(30), clock),
        store,
        2,
        clock);
  }
}
