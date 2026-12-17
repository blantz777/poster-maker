package com.lantz.postermaker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lantz.appcommons.Makers;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ShelfTest {

  private final PosterStore store = mock(PosterStore.class);
  private final Makers makers = mock(Makers.class);
  private final Shelf shelf = Pictures.shelf(store, makers);

  private static Poster poster(final String id, final long hoursOld) {
    return new Poster(
        id,
        "action",
        "T",
        "",
        "",
        1,
        "",
        0,
        false,
        0,
        "",
        Pictures.NOW.minus(Duration.ofHours(hoursOld)));
  }

  @Test
  void anOutsidePicturePastItsDayIsSpareAndAHomeOneNeverIs() {
    when(store.all())
        .thenReturn(
            List.of(poster("new", 23), poster("day", 24), poster("old", 90), poster("home", 900)));
    for (final String id : List.of("new", "day", "old")) when(makers.outside(id)).thenReturn(true);
    assertThat(shelf.spare()).containsExactly("old", "day");
    assertThat(shelf.safeHours()).isEqualTo(24);
  }

  @Test
  void droppingForgetsTheMaker() throws Exception {
    shelf.drop("p");
    verify(store).delete("p");
    verify(makers).forget("p");
  }

  @Test
  void theSweepDropsOutsidePicturesPastAWeek() throws Exception {
    when(store.all())
        .thenReturn(
            List.of(
                poster("day", 30), poster("stuck", 200), poster("week", 168), poster("home", 900)));
    for (final String id : List.of("day", "stuck", "week"))
      when(makers.outside(id)).thenReturn(true);
    doThrow(new IOException("busy")).when(store).delete("stuck");
    shelf.sweep();
    // One that couldn't be dropped stops nothing else.
    verify(store).delete("stuck");
    verify(store).delete("week");
    verify(makers).forget("week");
    verify(store, never()).delete("day");
    verify(store, never()).delete("home");
  }

  @Test
  void theShelfSpringMakesReadsTheRealClock() {
    final Shelf real = new Shelf(store, makers, new Keep(24, 7));
    when(store.all())
        .thenReturn(
            List.of(
                new Poster("old", "action", "T", "", "", 1, "", 0, false, 0, "", Instant.EPOCH)));
    when(makers.outside("old")).thenReturn(true);
    assertThat(real.spare()).containsExactly("old");
  }
}
