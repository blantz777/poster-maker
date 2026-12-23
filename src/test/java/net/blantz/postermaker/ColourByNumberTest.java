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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class ColourByNumberTest {

  private static final int LIGHT_BLUE = 0xC6E4F7;
  private static final int RED = 0xE0283C;

  private static int index(final String name) {
    for (int c = 0; c < ColourByNumber.CRAYONS.size(); c++) {
      if (ColourByNumber.CRAYONS.get(c).name().equals(name)) return c;
    }
    throw new IllegalArgumentException(name);
  }

  // ── Colours ─────────────────────────────────────────────────────────────────

  @Test
  void labMeasuresLightnessAndHue() {
    assertThat(ColourByNumber.lab(0xFFFFFF)[0]).isCloseTo(100f, within(0.01f));
    assertThat(ColourByNumber.lab(0xFFFFFF)[1]).isCloseTo(0f, within(0.01f));
    assertThat(ColourByNumber.lab(0xFFFFFF)[2]).isCloseTo(0f, within(0.02f));
    assertThat(ColourByNumber.lab(0x000000)).containsExactly(0f, 0f, 0f);
    // The reference values for the primaries.
    assertThat(ColourByNumber.lab(0xFF0000)[0]).isCloseTo(53.24f, within(0.05f));
    assertThat(ColourByNumber.lab(0xFF0000)[1]).isCloseTo(80.09f, within(0.05f));
    assertThat(ColourByNumber.lab(0xFF0000)[2]).isCloseTo(67.2f, within(0.05f));
    assertThat(ColourByNumber.lab(0x00FF00)[0]).isCloseTo(87.73f, within(0.05f));
    assertThat(ColourByNumber.lab(0x00FF00)[1]).isCloseTo(-86.18f, within(0.05f));
    assertThat(ColourByNumber.lab(0x00FF00)[2]).isCloseTo(83.18f, within(0.05f));
    assertThat(ColourByNumber.lab(0x0000FF)[0]).isCloseTo(32.3f, within(0.05f));
    assertThat(ColourByNumber.lab(0x0000FF)[1]).isCloseTo(79.19f, within(0.05f));
    assertThat(ColourByNumber.lab(0x0000FF)[2]).isCloseTo(-107.86f, within(0.05f));
    // A dark colour, on the straight part of both curves.
    assertThat(ColourByNumber.lab(0x0A0A0A)[0]).isCloseTo(2.74f, within(0.05f));
    assertThat(ColourByNumber.lab(0x050505)[0]).isCloseTo(1.37f, within(0.05f));
  }

  @Test
  void nearestIsTheClosestAndTheFirstOfEquals() {
    final float[][] set = {{0, 0, 0}, {10, 0, 0}, {0, 10, 0}, {0, 0, 10}, {10, 0, 0}};
    assertThat(ColourByNumber.nearest(set, new float[] {1, 0, 0})).isZero();
    assertThat(ColourByNumber.nearest(set, new float[] {9, 1, 0})).isEqualTo(1);
    assertThat(ColourByNumber.nearest(set, new float[] {1, 9, 0})).isEqualTo(2);
    assertThat(ColourByNumber.nearest(set, new float[] {0, 1, 9})).isEqualTo(3);
    assertThat(ColourByNumber.nearest(set, new float[] {5, 0, 0})).isZero();
  }

  @Test
  void everyCrayonIsItsOwnNearest() {
    final float[][] crayons = new float[ColourByNumber.CRAYONS.size()][];
    for (int c = 0; c < crayons.length; c++) {
      crayons[c] = ColourByNumber.lab(ColourByNumber.CRAYONS.get(c).rgb());
    }
    for (int c = 0; c < crayons.length; c++) {
      assertThat(ColourByNumber.nearest(crayons, crayons[c])).isEqualTo(c);
    }
    assertThat(ColourByNumber.CRAYONS)
        .extracting(ColourByNumber.Crayon::name)
        .doesNotHaveDuplicates();
  }

  @Test
  void aPicturesColoursAreGatheredAndMovedToCrayons() {
    // Three colours near red, blue and white, forty pixels of each, in stripes.
    final int[] rgb = new int[120];
    for (int i = 0; i < 120; i++) rgb[i] = i < 40 ? 0xE02030 : i < 80 ? 0x2070F0 : 0xFAFAFA;
    final int[] label = ColourByNumber.crayons(rgb, new boolean[120], 3);
    for (int i = 0; i < 120; i++) {
      assertThat(label[i])
          .as("pixel " + i)
          .isEqualTo(index(i < 40 ? "red" : i < 80 ? "blue" : "white"));
    }
  }

  @Test
  void gatheringMovesEachColourToTheMiddleOfItsPixels() {
    // One colour asked for of a picture half black and half white: the grey between them.
    final int[] rgb = new int[120];
    for (int i = 60; i < 120; i++) rgb[i] = 0xFFFFFF;
    assertThat(ColourByNumber.crayons(rgb, new boolean[120], 1)).containsOnly(index("grey"));
  }

  @Test
  void aPictureWhoseLengthIsAMultipleOfTheSamplingStepIsGathered() {
    final int[] rgb = new int[74];
    Arrays.fill(rgb, RED);
    assertThat(ColourByNumber.crayons(rgb, new boolean[74], 2)).containsOnly(index("red"));
  }

  @Test
  void aSkippedFirstPixelIsNotGatheredWhenOthersAre() {
    // Green, skipped, then red and blue: with three colours asked for green would get its own.
    final int[] rgb = new int[120];
    final boolean[] skip = new boolean[120];
    for (int i = 0; i < 120; i++) rgb[i] = i < 60 ? RED : 0x1F75FE;
    rgb[0] = 0x1CAC78;
    skip[0] = true;
    final int[] label = ColourByNumber.crayons(rgb, skip, 3);
    assertThat(label[0]).isIn(index("red"), index("blue"));
    assertThat(label[30]).isEqualTo(index("red"));
    assertThat(label[90]).isEqualTo(index("blue"));
  }

  @Test
  void skippedPixelsAreNotGatheredButStillGetACrayon() {
    // Every sampled pixel (0, 37, 74, 111) is red or blue; the white ones are skipped.
    final int[] rgb = new int[120];
    final boolean[] skip = new boolean[120];
    for (int i = 0; i < 120; i++) {
      rgb[i] = i < 40 ? 0xE02030 : i < 80 ? 0x2070F0 : 0xFAFAFA;
      skip[i] = i >= 80;
    }
    final int[] label = ColourByNumber.crayons(rgb, skip, 2);
    assertThat(label[0]).isEqualTo(index("red"));
    assertThat(label[60]).isEqualTo(index("blue"));
    // White is nearer the blue than the red.
    assertThat(label[100]).isEqualTo(index("blue"));
  }

  @Test
  void aPictureThatIsAllSkippedStillGetsCrayons() {
    final int[] rgb = new int[10];
    Arrays.fill(rgb, RED);
    final boolean[] skip = new boolean[10];
    Arrays.fill(skip, true);
    assertThat(ColourByNumber.crayons(rgb, skip, 3)).containsOnly(index("red"));
  }

  @Test
  void moreColoursAskedForThanThePictureHasIsNoTrouble() {
    final int[] rgb = new int[80];
    for (int i = 0; i < 80; i++) rgb[i] = i < 40 ? RED : LIGHT_BLUE;
    final int[] label = ColourByNumber.crayons(rgb, new boolean[80], 5);
    assertThat(label[0]).isEqualTo(index("red"));
    assertThat(label[79]).isEqualTo(index("light blue"));
  }

  // ── Distances ───────────────────────────────────────────────────────────────

  @Test
  void distanceCountsThreeAcrossAndFourOnTheSlant() {
    final boolean[] seed = new boolean[25];
    seed[12] = true;
    assertThat(ColourByNumber.away(seed, 5, 5))
        .containsExactly(8, 7, 6, 7, 8, 7, 4, 3, 4, 7, 6, 3, 0, 3, 6, 7, 4, 3, 4, 7, 8, 7, 6, 7, 8);
  }

  @Test
  void distanceReachesFromEveryCorner() {
    for (final int corner : new int[] {0, 3, 8, 11}) {
      final boolean[] seed = new boolean[12];
      seed[corner] = true;
      final int[] away = ColourByNumber.away(seed, 4, 3);
      final int cx = corner % 4;
      final int cy = corner / 4;
      for (int i = 0; i < 12; i++) {
        final int dx = Math.abs(i % 4 - cx);
        final int dy = Math.abs(i / 4 - cy);
        assertThat(away[i])
            .as(corner + " to " + i)
            .isEqualTo(4 * Math.min(dx, dy) + 3 * Math.abs(dx - dy));
      }
    }
  }

  @Test
  void withNoSeedEverywhereIsFar() {
    for (final int d : ColourByNumber.away(new boolean[6], 3, 2)) {
      assertThat(d).isGreaterThanOrEqualTo(1 << 20);
    }
  }

  @Test
  void nearIsWithinADistance() {
    final boolean[] seed = new boolean[25];
    seed[12] = true;
    assertThat(ColourByNumber.near(seed, 5, 5, 3))
        .containsExactly(
            false, false, false, false, false, false, false, true, false, false, false, true, true,
            true, false, false, false, true, false, false, false, false, false, false, false);
    assertThat(ColourByNumber.near(seed, 5, 5, 2)[7]).isFalse();
    assertThat(ColourByNumber.near(seed, 5, 5, 4)[6]).isTrue();
  }

  // ── Line work ───────────────────────────────────────────────────────────────

  @Test
  void aThinDarkStrokeIsInkAndAWideDarkPatchIsNot() {
    final int w = 40;
    final int h = 30;
    final int[] rgb = new int[w * h];
    Arrays.fill(rgb, 0xFFFFFF);
    // A stroke two pixels wide down column 3 and 4, and a patch 16 by 16.
    for (int y = 0; y < h; y++) {
      rgb[y * w + 3] = 0x101010;
      rgb[y * w + 4] = 0x101010;
    }
    for (int y = 8; y < 24; y++) for (int x = 16; x < 32; x++) rgb[y * w + x] = 0x101010;
    final boolean[] ink = ColourByNumber.ink(rgb, w, h, 2);
    for (int y = 0; y < h; y++) {
      for (int x = 0; x < w; x++) {
        assertThat(ink[y * w + x]).as(x + "," + y).isEqualTo(x == 3 || x == 4);
      }
    }
  }

  @Test
  void aStrokeIsInkUpToTwiceTheHalfWidthLessOne() {
    final int w = 20;
    final int[] rgb = new int[w * 12];
    Arrays.fill(rgb, 0xFFFFFF);
    for (int y = 0; y < 12; y++) for (int x = 5; x < 8; x++) rgb[y * w + x] = 0;
    // Three wide: its middle is two pixels from the light.
    assertThat(ColourByNumber.ink(rgb, w, 12, 3)[6 * w + 6]).isTrue();
    assertThat(ColourByNumber.ink(rgb, w, 12, 2)[6 * w + 6]).isFalse();
    assertThat(ColourByNumber.ink(rgb, w, 12, 2)[6 * w + 5]).isFalse();
  }

  @Test
  void whatIsDarkIsDarkerThanTheLine() {
    // Lightness 31.x is line work, 32.x is a colour.
    final int[] rgb = {0x4A4A4A, 0x4D4D4D, 0xFFFFFF};
    assertThat(ColourByNumber.lab(0x4A4A4A)[0]).isLessThan(ColourByNumber.DARK);
    assertThat(ColourByNumber.lab(0x4D4D4D)[0]).isGreaterThan(ColourByNumber.DARK);
    assertThat(ColourByNumber.ink(rgb, 3, 1, 2)).containsExactly(true, false, false);
  }

  // ── Areas ───────────────────────────────────────────────────────────────────

  @Test
  void openPixelsTakeTheLabelThatReachesThemFirst() {
    final int[] label = {1, 9, 9, 9, 2};
    ColourByNumber.spread(label, new boolean[] {false, true, true, true, false}, 5);
    assertThat(label).containsExactly(1, 1, 1, 2, 2);
  }

  @Test
  void spreadingStaysInItsRowAtTheEdges() {
    // The pixel at the end of the first row is reached from below, not from the start of the
    // next row.
    final int[] label = {1, 9, 9, 2, 7, 7};
    final boolean[] open = {false, true, true, false, false, false};
    ColourByNumber.spread(label, open, 3);
    assertThat(label).containsExactly(1, 1, 7, 2, 7, 7);
    assertThat(open).containsExactly(false, true, true, false, false, false);
    // And the pixel at the start of the second row from its own row, not from the end of the
    // first.
    final int[] pairs = {9, 3, 9, 4};
    ColourByNumber.spread(pairs, new boolean[] {true, false, true, false}, 2);
    assertThat(pairs).containsExactly(3, 3, 4, 4);
  }

  @Test
  void spreadingGoesUpAndLeftToo() {
    final int[] label = {9, 9, 9, 9, 9, 9, 9, 9, 4};
    final boolean[] open = {true, true, true, true, true, true, true, true, false};
    ColourByNumber.spread(label, open, 3);
    assertThat(label).containsOnly(4);
  }

  @Test
  void spreadingGoesDownAndRightToo() {
    final int[] label = {4, 9, 9, 9, 9, 9, 9, 9, 9};
    final boolean[] open = {false, true, true, true, true, true, true, true, true};
    ColourByNumber.spread(label, open, 3);
    assertThat(label).containsOnly(4);
  }

  @Test
  void openPixelsNothingReachesKeepTheirOwn() {
    final int[] label = {5, 6, 7};
    ColourByNumber.spread(label, new boolean[] {true, true, true}, 3);
    assertThat(label).containsExactly(5, 6, 7);
  }

  @Test
  void smoothingTakesTheCommonestLabelRoundAPixel() {
    final int[] label = new int[49];
    label[24] = 3;
    assertThat(ColourByNumber.mode(label, 7, 7, 1)).containsOnly(0);
    // A pixel keeps its own label when that is as common as any.
    final int[] halves = {2, 2, 1, 1};
    assertThat(ColourByNumber.mode(halves, 4, 1, 1)).containsExactly(2, 2, 1, 1);
    assertThat(ColourByNumber.mode(halves, 2, 2, 1)).containsExactly(2, 2, 1, 1);
  }

  @Test
  void smoothingLooksARadiusRoundAndNoFurther() {
    // Row: the middle pixel's own label is rare within radius 2 and absent at radius... 3 wins.
    final int[] row = {3, 3, 0, 5, 0, 3, 3};
    assertThat(ColourByNumber.mode(row, 7, 1, 1)[3]).isEqualTo(0);
    assertThat(ColourByNumber.mode(row, 7, 1, 3)[3]).isEqualTo(3);
    // A column the same.
    assertThat(ColourByNumber.mode(row, 1, 7, 1)[3]).isEqualTo(0);
    assertThat(ColourByNumber.mode(row, 1, 7, 3)[3]).isEqualTo(3);
    // Round, not square: the corners of the square are outside the radius.
    final int[] square = {7, 0, 7, 0, 1, 0, 7, 0, 7};
    assertThat(ColourByNumber.mode(square, 3, 3, 1)[4]).isEqualTo(0);
  }

  @Test
  void smoothingIsRoundAndKeepsAPixelsOwnLabelInATie() {
    // Within two pixels of the middle are thirteen: itself, the four beside it, the four on its
    // corners and the four two away in a line. Seven of those are 0 and six are 1; the twelve
    // further off in the square are 7.
    final int[] label = {
      7, 7, 0, 7, 7,
      7, 0, 1, 0, 7,
      1, 1, 0, 1, 1,
      7, 0, 1, 0, 7,
      7, 7, 0, 7, 7
    };
    assertThat(ColourByNumber.mode(label, 5, 5, 2)[12]).isZero();
    // With a radius of one only the four beside it count.
    assertThat(ColourByNumber.mode(label, 5, 5, 1)[12]).isEqualTo(1);
    // Every label once round each pixel: each keeps its own.
    assertThat(ColourByNumber.mode(new int[] {1, 2, 3, 4}, 2, 2, 1)).containsExactly(1, 2, 3, 4);
    assertThat(ColourByNumber.mode(new int[] {4, 3, 2, 1}, 2, 2, 1)).containsExactly(4, 3, 2, 1);
  }

  @Test
  void smoothingReachesEveryPixelWithinTheRadiusInBothDirections() {
    // A row of 1s under and over a row of 0s, and the same in columns: the 1s win by one.
    assertThat(ColourByNumber.mode(new int[] {1, 1, 0, 0, 0, 1, 1}, 7, 1, 3)[3]).isEqualTo(1);
    assertThat(ColourByNumber.mode(new int[] {1, 1, 0, 0, 0, 1, 1}, 1, 7, 3)[3]).isEqualTo(1);
    assertThat(ColourByNumber.mode(new int[] {1, 1, 0, 0, 0, 0, 0}, 7, 1, 3)[3]).isZero();
    assertThat(ColourByNumber.mode(new int[] {0, 0, 0, 0, 0, 1, 1}, 1, 7, 3)[3]).isZero();
    // At the ends the pixels there are count and none beyond.
    assertThat(ColourByNumber.mode(new int[] {5, 5, 2}, 3, 1, 2)).containsExactly(5, 5, 5);
    assertThat(ColourByNumber.mode(new int[] {2, 5, 5}, 1, 3, 2)).containsExactly(5, 5, 5);
  }

  @Test
  void anAreaDoesNotReachBackToTheEndOfTheRowAbove() {
    final int[] label = {1, 2, 1, 1, 2, 2};
    final int[] area = new int[6];
    assertThat(ColourByNumber.areas(label, area, 3)).isEqualTo(3);
    assertThat(area).containsExactly(0, 1, 2, 0, 1, 1);
  }

  @Test
  void pixelsOfOneLabelThatTouchAreOneArea() {
    final int[] label = {
      1, 1, 2, 1,
      2, 1, 2, 1,
      2, 2, 2, 1
    };
    final int[] area = new int[12];
    assertThat(ColourByNumber.areas(label, area, 4)).isEqualTo(3);
    assertThat(area).containsExactly(0, 0, 1, 2, 1, 0, 1, 2, 1, 1, 1, 2);
  }

  @Test
  void areasDoNotJoinAcrossTheEndOfARow() {
    final int[] label = {0, 1, 1, 0};
    final int[] area = new int[4];
    assertThat(ColourByNumber.areas(label, area, 2)).isEqualTo(4);
    assertThat(area).containsExactly(0, 1, 2, 3);
  }

  @Test
  void roomIsTheDistanceToAnAreasEdge() {
    final int[] area = new int[35];
    assertThat(ColourByNumber.room(area, new boolean[35], 7, 5))
        .containsExactly(
            0, 0, 0, 0, 0, 0, 0, 0, 3, 3, 3, 3, 3, 0, 0, 3, 6, 6, 6, 3, 0, 0, 3, 3, 3, 3, 3, 0, 0,
            0, 0, 0, 0, 0, 0);
    // A second area down the middle column: its neighbours on both sides are edge too.
    for (int y = 0; y < 5; y++) area[y * 7 + 3] = 1;
    assertThat(ColourByNumber.room(area, new boolean[35], 7, 5)).containsOnly(0, 3).contains(3);
    assertThat(ColourByNumber.room(area, new boolean[35], 7, 5)[15]).isEqualTo(3);
    assertThat(ColourByNumber.room(area, new boolean[35], 7, 5)[16]).isZero();
    assertThat(ColourByNumber.room(area, new boolean[35], 7, 5)[18]).isZero();
    // And one across the middle row: above and below it are edge.
    final int[] rows = new int[35];
    for (int x = 0; x < 7; x++) rows[2 * 7 + x] = 1;
    assertThat(ColourByNumber.room(rows, new boolean[35], 7, 5)).containsOnly(0);
    final int[] tall = new int[63];
    for (int x = 0; x < 7; x++) tall[4 * 7 + x] = 1;
    assertThat(ColourByNumber.room(tall, new boolean[63], 7, 9)[2 * 7 + 3]).isEqualTo(3);
    assertThat(ColourByNumber.room(tall, new boolean[63], 7, 9)[3 * 7 + 3]).isZero();
    assertThat(ColourByNumber.room(tall, new boolean[63], 7, 9)[5 * 7 + 3]).isZero();
    assertThat(ColourByNumber.room(tall, new boolean[63], 7, 9)[6 * 7 + 3]).isEqualTo(3);
  }

  @Test
  void aBlockedPixelIsAnEdgeWhateverItsArea() {
    final boolean[] blocked = new boolean[35];
    blocked[17] = true;
    assertThat(ColourByNumber.room(new int[35], blocked, 7, 5))
        .containsExactly(
            0, 0, 0, 0, 0, 0, 0, 0, 3, 3, 3, 3, 3, 0, 0, 3, 3, 0, 3, 3, 0, 0, 3, 3, 3, 3, 3, 0, 0,
            0, 0, 0, 0, 0, 0);
  }

  @Test
  void areasTooSmallOrTooThinAreSharedOut() {
    final int w = 30;
    final int h = 20;
    final int[] label = new int[w * h];
    // A speck of four pixels, a strip two wide and long, and a block ten by ten.
    label[2 * w + 2] = 1;
    label[2 * w + 3] = 1;
    label[3 * w + 2] = 1;
    label[3 * w + 3] = 1;
    for (int x = 2; x < 28; x++) {
      label[16 * w + x] = 2;
      label[17 * w + x] = 2;
    }
    for (int y = 4; y < 14; y++) for (int x = 15; x < 25; x++) label[y * w + x] = 3;
    final int[] settled = label.clone();
    ColourByNumber.settle(settled, w, h, 20, 3);
    for (int i = 0; i < settled.length; i++) {
      assertThat(settled[i]).as("pixel " + i).isEqualTo(label[i] == 3 ? 3 : 0);
    }
    // The strip has pixels enough; it goes only for being thin.
    final int[] kept = label.clone();
    ColourByNumber.settle(kept, w, h, 20, 0);
    assertThat(kept[16 * w + 10]).isEqualTo(2);
    assertThat(kept[2 * w + 2]).isZero();
    // And an area of exactly the smallest size, with exactly the least room, stays.
    final int[] exact = new int[w * h];
    for (int y = 5; y < 10; y++) for (int x = 5; x < 10; x++) exact[y * w + x] = 4;
    final int[] same = exact.clone();
    ColourByNumber.settle(same, w, h, 25, 2);
    assertThat(same).isEqualTo(exact);
    ColourByNumber.settle(same, w, h, 26, 2);
    assertThat(same).containsOnly(0);
    final int[] thin = exact.clone();
    ColourByNumber.settle(thin, w, h, 25, 3);
    assertThat(thin).containsOnly(0);
  }

  @Test
  void aPictureOfOneSmallAreaIsLeftAlone() {
    final int[] label = {7, 7, 7, 7};
    ColourByNumber.settle(label, 2, 2, 100, 5);
    assertThat(label).containsOnly(7);
  }

  // ── The legend's order and the sizes ────────────────────────────────────────

  @Test
  void theCrayonsUsedAreListedMostFirst() {
    assertThat(ColourByNumber.used(new int[] {4, 2, 2, 9, 9, 9, 2, 9})).containsExactly(9, 2, 4);
    // Equal cover: in the crayons' own order.
    assertThat(ColourByNumber.used(new int[] {5, 1, 5, 1})).containsExactly(1, 5);
    assertThat(ColourByNumber.used(new int[] {28, 0})).containsExactly(0, 28);
  }

  @Test
  void theSheetGrowsARowOfLegendForEveryFourCrayons() {
    assertThat(ColourByNumber.sheetHeight(1000, 1)).isEqualTo(1280);
    assertThat(ColourByNumber.sheetHeight(1000, 4)).isEqualTo(1280);
    assertThat(ColourByNumber.sheetHeight(1000, 5)).isEqualTo(1360);
    assertThat(ColourByNumber.sheetHeight(2000, 12)).isEqualTo(2440);
  }

  @Test
  void aNumberIsSetLargerWithMoreRoomAndSmallerForTwoFigures() {
    assertThat(ColourByNumber.figureSize(3, 1)).isEqualTo(10f);
    assertThat(ColourByNumber.figureSize(30, 1)).isEqualTo(13f);
    assertThat(ColourByNumber.figureSize(30, 2)).isEqualTo(10f);
    assertThat(ColourByNumber.figureSize(60, 2)).isEqualTo(19f);
    assertThat(ColourByNumber.figureSize(60, 1)).isEqualTo(26f);
    assertThat(ColourByNumber.figureSize(600, 2)).isEqualTo(26f);
  }

  @Test
  void aTitleIsSetLargeUnlessItIsTooWide() {
    assertThat(ColourByNumber.titleSize(5)).isEqualTo(56f);
    assertThat(ColourByNumber.titleSize(25)).isEqualTo(56f);
    assertThat(ColourByNumber.titleSize(28)).isEqualTo(50f);
    assertThat(ColourByNumber.titleSize(70)).isEqualTo(20f);
  }

  @Test
  void theSecondStartIsTheFurthestColourNotTheLastOneLooked() {
    // Every 37th pixel is looked at: black, black, white, black, white. The first start is the
    // middle one (white); the second must be black, though the last looked at is white.
    final int[] rgb = new int[37 * 5];
    java.util.Arrays.fill(rgb, 0xFFFFFF);
    rgb[0] = 0x000000;
    rgb[37] = 0x000000;
    rgb[111] = 0x000000;
    final int[] label = ColourByNumber.crayons(rgb, new boolean[rgb.length], 2);
    assertThat(label[0]).isNotEqualTo(label[74]);
    assertThat(label[111]).isEqualTo(label[0]);
    assertThat(label[148]).isEqualTo(label[74]);
  }
}
