package com.lantz.postermaker;

import com.lantz.appcommons.ArtPainter;
import java.io.IOException;
import java.time.Duration;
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
