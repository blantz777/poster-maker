package com.lantz.postermaker;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

/** The finished picture: lettered when it has words, else the picture as it is. */
public final class Sheet {

  private Sheet() {}

  /**
   * The finished picture as a PNG file.
   *
   * @param art the picture's file bytes
   * @param style how its words are lettered
   * @param poster the words
   * @throws IOException if the picture can't be read
   */
  public static byte[] of(final byte[] art, final Style style, final Poster poster)
      throws IOException {
    final boolean wordless =
        poster.title().isEmpty() && poster.tagline().isEmpty() && poster.credit().isEmpty();
    return wordless ? plain(art) : Lettering.letter(art, style, poster);
  }

  /** The picture untouched: no shading for words that aren't there. */
  private static byte[] plain(final byte[] art) throws IOException {
    final BufferedImage picture = ImageIO.read(new ByteArrayInputStream(art));
    if (picture == null) throw new IOException("the painted picture can't be read");
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(picture, "png", out);
    return out.toByteArray();
  }
}
