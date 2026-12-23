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

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

/**
 * The finished picture: lettered when it has words (a poster across its picture, a strip or a sheet
 * of ages at its foot, a watercolour under it), else the picture as it is. A painting made to be
 * coloured in becomes its page to colour by number.
 */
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
    if (Kind.COLOUR.equals(style.id())) return ColourByNumber.of(art, poster.title()).page();
    final boolean wordless =
        poster.title().isEmpty() && poster.tagline().isEmpty() && poster.credit().isEmpty();
    if (wordless) return plain(art);
    // A strip or a sheet of ages keeps its words off its pictures, in the room at its foot.
    if (Kind.WATERCOLOUR.equals(style.id())) return Montage.caption(art, poster);
    final int foot = Montage.foot(style.id());
    return foot > 0 ? Montage.words(art, foot, poster) : Lettering.letter(art, style, poster);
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
