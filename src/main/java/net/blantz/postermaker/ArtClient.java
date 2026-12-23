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

import java.io.IOException;
import java.time.Duration;
import net.blantz.appcommons.ArtPainter;
import org.springframework.stereotype.Service;

/** Has the router paint a poster's picture from a photo ({@code POST /v1/images/art}). */
@Service
public class ArtClient {

  private final PosterMakerProperties props;
  private final ArtPainter painter;

  public ArtClient(final PosterMakerProperties props) {
    this.props = props;
    this.painter = new ArtPainter(props.artUrl(), Duration.ofSeconds(props.artTimeoutSeconds()));
  }

  /** The longer side of a picture, in pixels. */
  public int longSide() {
    return Math.max(props.width(), props.height());
  }

  /**
   * Paints the people of a photo as the prompt says.
   *
   * @param prompt what to paint
   * @param photo the photo's file bytes
   * @param wide whether the picture lies on its side: the settings' width and height swapped
   * @return the PNG file's bytes
   * @throws IOException if the router refused, failed, took too long or answered no picture
   * @throws InterruptedException if interrupted while waiting
   */
  public byte[] paint(final String prompt, final byte[] photo, final boolean wide)
      throws IOException, InterruptedException {
    return paint(
        prompt,
        photo,
        wide ? props.height() : props.width(),
        wide ? props.width() : props.height());
  }

  /**
   * Paints the people of a photo as the prompt says, in a picture of a size of its own.
   *
   * @param prompt what to paint
   * @param photo the photo's file bytes
   * @param width the picture's width in pixels, a multiple of 16
   * @param height its height
   * @return the PNG file's bytes
   * @throws IOException if the router refused, failed, took too long or answered no picture
   * @throws InterruptedException if interrupted while waiting
   */
  public byte[] paint(final String prompt, final byte[] photo, final int width, final int height)
      throws IOException, InterruptedException {
    return painter.paint(ArtPainter.Picture.of("poster", prompt, width, height).from(photo));
  }
}
