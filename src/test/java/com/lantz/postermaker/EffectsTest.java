package com.lantz.postermaker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class EffectsTest {

  private static byte[] file(final BufferedImage image, final String format) throws IOException {
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(image, format, out);
    return out.toByteArray();
  }

  private static BufferedImage plain(final int width, final int height, final int rgb) {
    final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    final Graphics2D g = image.createGraphics();
    g.setColor(new Color(rgb));
    g.fillRect(0, 0, width, height);
    g.dispose();
    return image;
  }

  /** A photo lying on its side: red on the left half, blue on the right. */
  private static BufferedImage halves() {
    final BufferedImage image = plain(40, 20, 0x0000FF);
    final Graphics2D g = image.createGraphics();
    g.setColor(Color.RED);
    g.fillRect(0, 0, 20, 20);
    g.dispose();
    return image;
  }

  /** An EXIF block saying which way is up, as a JPEG's APP1 segment. */
  private static byte[] exif(final boolean little, final int orientation) {
    final byte[] tiff = new byte[8 + 2 + 2 * 12 + 4];
    tiff[0] = tiff[1] = (byte) (little ? 'I' : 'M');
    put16(tiff, 2, 42, little);
    put16(tiff, little ? 4 : 6, 8, little);
    put16(tiff, 8, 2, little);
    // Another tag first (the camera's make), then the orientation.
    put16(tiff, 10, 0x010F, little);
    put16(tiff, 12, 3, little);
    put16(tiff, little ? 14 : 16, 1, little);
    put16(tiff, 18, 7, little);
    put16(tiff, 22, 0x0112, little);
    put16(tiff, 24, 3, little);
    put16(tiff, little ? 26 : 28, 1, little);
    put16(tiff, 30, orientation, little);
    final byte[] segment = new byte[4 + 6 + tiff.length];
    segment[0] = (byte) 0xFF;
    segment[1] = (byte) 0xE1;
    put16(segment, 2, segment.length - 2, false);
    System.arraycopy(new byte[] {'E', 'x', 'i', 'f', 0, 0}, 0, segment, 4, 6);
    System.arraycopy(tiff, 0, segment, 10, tiff.length);
    return segment;
  }

  private static void put16(final byte[] b, final int at, final int value, final boolean little) {
    b[at] = (byte) (little ? value : value >> 8);
    b[at + 1] = (byte) (little ? value >> 8 : value);
  }

  /** A JPEG with a segment put in after its first {@code after} bytes. */
  private static byte[] with(final byte[] jpeg, final byte[] segment, final int after) {
    final byte[] out = new byte[jpeg.length + segment.length];
    System.arraycopy(jpeg, 0, out, 0, after);
    System.arraycopy(segment, 0, out, after, segment.length);
    System.arraycopy(jpeg, after, out, after + segment.length, jpeg.length - after);
    return out;
  }

  private static boolean red(final int rgb) {
    return (rgb >> 16 & 0xFF) > 150 && (rgb & 0xFF) < 100;
  }

  private static boolean blue(final int rgb) {
    return (rgb & 0xFF) > 150 && (rgb >> 16 & 0xFF) < 100;
  }

  @Test
  void blackAndWhiteWeighsTheColoursAndANegativeSwapsThem() throws IOException {
    final byte[] photo = file(plain(6, 4, 0xC86432), "png");
    final BufferedImage bw = Pictures.read(Effects.apply("bw", photo, 100, 1));
    assertThat(bw.getWidth()).isEqualTo(6);
    assertThat(bw.getHeight()).isEqualTo(4);
    // (200*299 + 100*587 + 50*114) / 1000 = 124
    for (final int[] at : new int[][] {{0, 0}, {5, 3}, {3, 2}}) {
      assertThat(bw.getRGB(at[0], at[1]) & 0xFFFFFF).isEqualTo(0x7C7C7C);
    }
    final BufferedImage negative = Pictures.read(Effects.apply("negative", photo, 100, 1));
    for (final int[] at : new int[][] {{0, 0}, {5, 3}}) {
      assertThat(negative.getRGB(at[0], at[1]) & 0xFFFFFF).isEqualTo(0x379BCD);
    }
    assertThatThrownBy(() -> Effects.apply("bw", new byte[] {1, 2, 3}, 100, 1))
        .isInstanceOf(IOException.class)
        .hasMessageContaining("can't be read");
  }

  @Test
  void aLargePhotoIsMadeSmallerAndASmallOneKept() throws IOException {
    final BufferedImage small = Effects.load(file(plain(400, 200, 0x808080), "png"), 100);
    assertThat(small.getWidth()).isEqualTo(100);
    assertThat(small.getHeight()).isEqualTo(50);
    assertThat(small.getRGB(50, 25) & 0xFFFFFF).isEqualTo(0x808080);
    assertThat(small.getRGB(0, 0) & 0xFFFFFF).isEqualTo(0x808080);
    assertThat(small.getRGB(99, 49) & 0xFFFFFF).isEqualTo(0x808080);
    final BufferedImage tall = Effects.load(file(plain(200, 400, 0x808080), "png"), 100);
    assertThat(tall.getWidth()).isEqualTo(50);
    assertThat(tall.getHeight()).isEqualTo(100);
    final BufferedImage kept = Effects.load(file(plain(30, 20, 0x808080), "png"), 100);
    assertThat(kept.getWidth()).isEqualTo(30);
    assertThat(kept.getHeight()).isEqualTo(20);
    final BufferedImage exact = Effects.load(file(plain(100, 20, 0x808080), "png"), 100);
    assertThat(exact.getWidth()).isEqualTo(100);
    // Never thinner than a pixel.
    final BufferedImage sliver = Effects.load(file(plain(1000, 1, 0x808080), "png"), 10);
    assertThat(sliver.getWidth()).isEqualTo(10);
    assertThat(sliver.getHeight()).isEqualTo(1);
    final BufferedImage post = Effects.load(file(plain(1, 1000, 0x808080), "png"), 10);
    assertThat(post.getWidth()).isEqualTo(1);
    assertThat(post.getHeight()).isEqualTo(10);
  }

  @Test
  void aPhonesPhotoIsTurnedUpright() throws IOException {
    final byte[] jpeg = file(halves(), "jpg");
    // As taken: red left, blue right.
    final BufferedImage flat = Effects.load(jpeg, 100);
    assertThat(flat.getWidth()).isEqualTo(40);
    assertThat(red(flat.getRGB(5, 10))).isTrue();
    assertThat(blue(flat.getRGB(35, 10))).isTrue();
    // 6: a quarter turn clockwise brings the left to the top.
    final BufferedImage six = Effects.load(with(jpeg, exif(true, 6), 2), 100);
    assertThat(six.getWidth()).isEqualTo(20);
    assertThat(six.getHeight()).isEqualTo(40);
    assertThat(red(six.getRGB(10, 5))).isTrue();
    assertThat(blue(six.getRGB(10, 35))).isTrue();
    // 8: three quarter turns bring the left to the foot.
    final BufferedImage eight = Effects.load(with(jpeg, exif(false, 8), 2), 100);
    assertThat(eight.getWidth()).isEqualTo(20);
    assertThat(blue(eight.getRGB(10, 5))).isTrue();
    assertThat(red(eight.getRGB(10, 35))).isTrue();
    // 3: upside down.
    final BufferedImage three = Effects.load(with(jpeg, exif(true, 3), 2), 100);
    assertThat(three.getWidth()).isEqualTo(40);
    assertThat(blue(three.getRGB(5, 10))).isTrue();
    assertThat(red(three.getRGB(35, 10))).isTrue();
    // Turned and made smaller at once.
    final BufferedImage both = Effects.load(with(jpeg, exif(true, 6), 2), 20);
    assertThat(both.getWidth()).isEqualTo(10);
    assertThat(both.getHeight()).isEqualTo(20);
    assertThat(red(both.getRGB(5, 3))).isTrue();
    assertThat(blue(both.getRGB(5, 17))).isTrue();
  }

  @Test
  void readsTheOrientationWhereverItIs() throws IOException {
    final byte[] jpeg = file(halves(), "jpg");
    assertThat(Effects.orientation(jpeg)).isEqualTo(1);
    assertThat(Effects.orientation(file(halves(), "png"))).isEqualTo(1);
    assertThat(Effects.orientation(new byte[0])).isEqualTo(1);
    assertThat(Effects.orientation(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}))
        .isEqualTo(1);
    assertThat(Effects.orientation(new byte[] {(byte) 0xFF, (byte) 0xD9, 0, 0, 0, 0})).isEqualTo(1);
    assertThat(Effects.orientation(new byte[] {0, (byte) 0xD8, 0, 0, 0, 0})).isEqualTo(1);
    for (int value = 1; value <= 8; value++) {
      assertThat(Effects.orientation(with(jpeg, exif(true, value), 2))).isEqualTo(value);
      assertThat(Effects.orientation(with(jpeg, exif(false, value), 2))).isEqualTo(value);
    }
    assertThat(Effects.orientation(with(jpeg, exif(true, 0), 2))).isEqualTo(1);
    assertThat(Effects.orientation(with(jpeg, exif(false, 9), 2))).isEqualTo(1);
    assertThat(Effects.orientation(with(jpeg, exif(false, 0x0600), 2))).isEqualTo(1);
    // After the JFIF segment a JPEG usually starts with.
    final int jfif = 4 + ((jpeg[4] & 0xFF) << 8 | jpeg[5] & 0xFF);
    assertThat(jpeg[3] & 0xFF).isEqualTo(0xE0);
    assertThat(Effects.orientation(with(jpeg, exif(true, 6), jfif))).isEqualTo(6);
    // Another APP1 that isn't EXIF is passed over.
    final byte[] other = exif(true, 8);
    other[4] = 'X';
    assertThat(Effects.orientation(with(with(jpeg, exif(true, 6), 2), other, 2))).isEqualTo(6);
    for (int at = 5; at <= 7; at++) {
      final byte[] odd = exif(true, 8);
      odd[at] = '?';
      assertThat(Effects.orientation(with(jpeg, odd, 2))).as("letter " + at).isEqualTo(1);
    }
    // Nothing is read past a block that is cut short, or follows the picture's data.
    final byte[] whole = with(jpeg, exif(true, 6), 2);
    final int end = 2 + exif(true, 6).length;
    // (The block's last four bytes, where a next one would be named, are not needed.)
    for (int length = 2; length < end - 4; length++) {
      assertThat(Effects.orientation(Arrays.copyOf(whole, length)))
          .as("cut at " + length)
          .isEqualTo(1);
    }
    assertThat(Effects.orientation(Arrays.copyOf(whole, end - 4))).isEqualTo(6);
    final byte[] late = whole.clone();
    late[3] = (byte) 0xDA;
    assertThat(Effects.orientation(late)).isEqualTo(1);
    // A block without the tag, and one that points outside itself.
    final byte[] none = exif(true, 6);
    none[10 + 22] = 0x13;
    assertThat(Effects.orientation(with(jpeg, none, 2))).isEqualTo(1);
    final byte[] astray = exif(false, 6);
    astray[10 + 4] = (byte) 0x7F;
    assertThat(Effects.orientation(with(jpeg, astray, 2))).isEqualTo(1);
    final byte[] behind = exif(false, 6);
    Arrays.fill(behind, 10 + 4, 10 + 8, (byte) 0xFF);
    assertThat(Effects.orientation(with(jpeg, behind, 2))).isEqualTo(1);
    assertThat(Effects.turns(1)).isZero();
    assertThat(Effects.turns(2)).isZero();
    assertThat(Effects.turns(3)).isEqualTo(2);
    assertThat(Effects.turns(6)).isEqualTo(1);
    assertThat(Effects.turns(8)).isEqualTo(3);
  }

  /** How many of a puzzle's pieces are missing, judged by the middle of each. */
  private static int missing(final BufferedImage puzzle, final int cols, final int rows) {
    int gone = 0;
    for (int r = 0; r < rows; r++) {
      for (int c = 0; c < cols; c++) {
        final int x = (int) ((c + 0.5) * puzzle.getWidth() / cols);
        final int y = (int) ((r + 0.5) * puzzle.getHeight() / rows);
        if ((puzzle.getRGB(x, y) & 0xFFFFFF) == Effects.TABLE) gone++;
      }
    }
    return gone;
  }

  /** Whether no piece of the top row or the left column is missing: the ones the tests probe. */
  private static boolean edgesWhole(final BufferedImage puzzle, final int cols, final int rows) {
    final BufferedImage top =
        puzzle.getSubimage(0, 0, puzzle.getWidth(), puzzle.getHeight() / rows);
    final BufferedImage left =
        puzzle.getSubimage(0, 0, puzzle.getWidth() / cols, puzzle.getHeight());
    return missing(top, cols, 1) == 0 && missing(left, 1, rows) == 0;
  }

  /** A seed whose puzzle of a grey picture this size keeps its top row and left column. */
  private static int seed(final int width, final int height, final int cols, final int rows)
      throws IOException {
    final byte[] photo = file(plain(width, height, 0x808080), "png");
    for (int seed = 1; ; seed++) {
      if (edgesWhole(Pictures.read(Effects.apply("puzzle", photo, 2000, seed)), cols, rows)) {
        return seed;
      }
    }
  }

  @Test
  void aPuzzleIsCutIntoPiecesWithAFewMissing() throws IOException {
    // Standing: six across, and as many down as keeps the pieces square.
    final byte[] photo = file(plain(120, 240, 0x808080), "png");
    final int seven = seed(120, 240, 6, 12);
    final byte[] made = Effects.apply("puzzle", photo, 1000, seven);
    final BufferedImage tall = Pictures.read(made);
    assertThat(tall.getWidth()).isEqualTo(120);
    assertThat(tall.getHeight()).isEqualTo(240);
    assertThat(missing(tall, 6, 12)).isEqualTo(Effects.MISSING).isEqualTo(3);
    // A cut runs down every 20 pixels, and across every 20; between them the picture is whole.
    assertThat(tall.getRGB(20, 5) & 0xFF).isLessThan(0x70);
    assertThat(tall.getRGB(100, 5) & 0xFF).isLessThan(0x70);
    assertThat(tall.getRGB(10, 5) & 0xFF).isEqualTo(0x80);
    assertThat(tall.getRGB(5, 20) & 0xFF).isLessThan(0x70);
    assertThat(tall.getRGB(5, 220) & 0xFF).isLessThan(0x70);
    assertThat(tall.getRGB(5, 10) & 0xFF).isEqualTo(0x80);
    // The same puzzle for the same picture, another for another.
    assertThat(Effects.apply("puzzle", photo, 1000, seven)).isEqualTo(made);
    assertThat(Effects.apply("puzzle", photo, 1000, seven + 1)).isNotEqualTo(made);

    // Lying: six down.
    final BufferedImage wide =
        Pictures.read(
            Effects.apply(
                "puzzle", file(plain(240, 120, 0x808080), "png"), 1000, seed(240, 120, 12, 6)));
    assertThat(missing(wide, 12, 6)).isEqualTo(3);
    assertThat(wide.getRGB(20, 5) & 0xFF).isLessThan(0x70);
    assertThat(wide.getRGB(5, 20) & 0xFF).isLessThan(0x70);
    assertThat(wide.getRGB(10, 5) & 0xFF).isEqualTo(0x80);
    final BufferedImage square =
        Pictures.read(
            Effects.apply(
                "puzzle", file(plain(120, 120, 0x808080), "png"), 1000, seed(120, 120, 6, 6)));
    assertThat(missing(square, 6, 6)).isEqualTo(3);
    assertThat(square.getRGB(20, 5) & 0xFF).isLessThan(0x70);
    assertThat(square.getRGB(5, 20) & 0xFF).isLessThan(0x70);
  }

  @Test
  void aPuzzlesTabsReachIntoTheNextPieceAndItsLinesGrowWithThePicture() throws IOException {
    final BufferedImage puzzle =
        Pictures.read(
            Effects.apply(
                "puzzle", file(plain(1200, 1200, 0x808080), "png"), 1200, seed(1200, 1200, 6, 6)));
    // Each inner side has a tab to one side or the other: the cut leaves the straight line
    // half way along, and shows about a quarter of a piece (56 of 200 pixels) to one side.
    for (int k = 1; k < 6; k++) {
      final int line = 200 * k;
      final boolean left = (puzzle.getRGB(line - 56, 100) & 0xFF) < 0x70;
      final boolean right = (puzzle.getRGB(line + 56, 100) & 0xFF) < 0x70;
      assertThat(left ^ right).as("tab across the cut at x=" + line).isTrue();
      final boolean up = (puzzle.getRGB(100, line - 56) & 0xFF) < 0x70;
      final boolean down = (puzzle.getRGB(100, line + 56) & 0xFF) < 0x70;
      assertThat(up ^ down).as("tab across the cut at y=" + line).isTrue();
    }
    // Two pixels of line for a picture this size, so four of shadow: one each side more than on
    // a small picture.
    assertThat(puzzle.getRGB(202, 20) & 0xFF).isLessThan(0x70);
    final BufferedImage small =
        Pictures.read(
            Effects.apply(
                "puzzle", file(plain(120, 120, 0x808080), "png"), 1200, seed(120, 120, 6, 6)));
    assertThat(small.getRGB(22, 3) & 0xFF).isEqualTo(0x80);
    // The frame has no tabs.
    assertThat(puzzle.getRGB(100, 30) & 0xFF).isEqualTo(0x80);
    assertThat(puzzle.getRGB(30, 100) & 0xFF).isEqualTo(0x80);
    assertThat(puzzle.getRGB(1170, 100) & 0xFF).isEqualTo(0x80);
    assertThat(puzzle.getRGB(100, 1170) & 0xFF).isEqualTo(0x80);
  }
}
