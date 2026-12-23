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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import net.blantz.appcommons.MakerRecords;
import net.blantz.appcommons.Reports;
import net.blantz.appcommons.SafetyCheck;
import net.blantz.appcommons.SafetyCheck.State;
import net.blantz.appcommons.SafetyCheck.Verdict;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SafetyTest {

  private static final byte[] FILE = {1, 2, 3};

  @TempDir Path dir;

  private final SafetyCheck pictures = mock(SafetyCheck.class);
  private final SafetyCheck reader = mock(SafetyCheck.class);
  private final AtomicReference<Instant> time = new AtomicReference<>(Pictures.NOW);
  private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
  private PosterStore store;
  private Safety safety;

  private final Clock clock =
      new Clock() {
        @Override
        public ZoneId getZone() {
          return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(final ZoneId zone) {
          return this;
        }

        @Override
        public Instant instant() {
          return time.get();
        }

        @Override
        public long millis() {
          return time.get().toEpochMilli();
        }
      };

  @BeforeEach
  void setUp() {
    Metrics.addRegistry(meters);
    store = new PosterStore(dir.resolve("posters"));
    safety = safety(pictures, reader);
  }

  @AfterEach
  void tearDown() {
    Metrics.removeRegistry(meters);
    // The interrupt a test sets must not reach the next one.
    Thread.interrupted();
  }

  private Safety safety(final SafetyCheck eyes, final SafetyCheck words) {
    return new Safety(
        eyes,
        words,
        new Reports(dir.resolve("reports"), clock),
        new MakerRecords(dir.resolve("records.jsonl"), Duration.ofDays(30), clock),
        store,
        2,
        clock);
  }

  private static Verdict verdict(final State state, final String... found) {
    return new Verdict(state, List.of(found), "note");
  }

  private double refused(final String what, final String why) {
    final var counter =
        meters
            .find("creations.refused")
            .tags("app", "poster-maker", "what", what, "why", why)
            .counter();
    return counter == null ? 0 : counter.count();
  }

  @Test
  void wordsThatAreFineSayNothing() throws Exception {
    when(reader.words("a", "b")).thenReturn(verdict(State.OK));
    assertThat(safety.words("a", "b")).isNull();
    assertThat(refused("words", "refused")).isZero();
    assertThat(refused("words", "unchecked")).isZero();
  }

  @Test
  void refusedAndUncheckedWordsEachHaveTheirSentenceAndAreCounted() throws Exception {
    when(reader.words("a")).thenReturn(verdict(State.REFUSED, "hate"));
    assertThat(safety.words("a")).isEqualTo(Safety.WORDS_REFUSED);
    assertThat(refused("words", "refused")).isEqualTo(1.0);
    when(reader.words("a")).thenReturn(verdict(State.UNKNOWN));
    assertThat(safety.words("a")).isEqualTo(Safety.WORDS_UNCHECKED);
    assertThat(refused("words", "unchecked")).isEqualTo(1.0);
    assertThat(refused("words", "refused")).isEqualTo(1.0);
    assertThat(Safety.WORDS_REFUSED).isNotEqualTo(Safety.WORDS_UNCHECKED);
  }

  @Test
  void anInterruptedReadIsUncheckedAndStaysInterrupted() throws Exception {
    when(reader.words("a")).thenThrow(new InterruptedException());
    assertThat(safety.words("a")).isEqualTo(Safety.WORDS_UNCHECKED);
    assertThat(Thread.interrupted()).isTrue();
  }

  @Test
  void aPhotoOrAResultThatIsFinePasses() throws Exception {
    when(pictures.picture(FILE)).thenReturn(verdict(State.OK));
    safety.photo(FILE);
    safety.result(FILE);
    verify(pictures, org.mockito.Mockito.times(2)).picture(FILE);
    verify(reader, never()).picture(any());
  }

  @Test
  void aPhotoAndAResultAreRefusedEachWithItsOwnSentence() throws Exception {
    when(pictures.picture(FILE)).thenReturn(verdict(State.REFUSED, "sexual"));
    assertThatThrownBy(() -> safety.photo(FILE))
        .isInstanceOf(Safety.Refused.class)
        .hasMessage(Safety.PHOTO_REFUSED);
    assertThatThrownBy(() -> safety.result(FILE))
        .isInstanceOf(Safety.Refused.class)
        .hasMessage(Safety.RESULT_REFUSED);
    when(pictures.picture(FILE)).thenReturn(verdict(State.UNKNOWN));
    assertThatThrownBy(() -> safety.photo(FILE)).hasMessage(Safety.PHOTO_UNCHECKED);
    assertThatThrownBy(() -> safety.result(FILE)).hasMessage(Safety.RESULT_UNCHECKED);
    assertThat(refused("photo", "refused")).isEqualTo(1.0);
    assertThat(refused("photo", "unchecked")).isEqualTo(1.0);
    assertThat(refused("result", "refused")).isEqualTo(1.0);
    assertThat(refused("result", "unchecked")).isEqualTo(1.0);
    assertThat(List.of(Safety.PHOTO_REFUSED, Safety.PHOTO_UNCHECKED, Safety.RESULT_REFUSED))
        .doesNotHaveDuplicates()
        .doesNotContain(Safety.RESULT_UNCHECKED);
  }

  @Test
  void withTheChecksOffEverythingPasses() throws Exception {
    final Safety off = safety(null, null);
    assertThat(off.words("anything")).isNull();
    off.photo(FILE);
    off.result(FILE);
    // Reports and records work all the same.
    off.report(Pictures.ID, "a", "");
    assertThat(off.hidden(Pictures.ID)).isTrue();
  }

  @Test
  void aReportHidesCountsOnceAndIsPutBack() throws Exception {
    assertThat(safety.hidden(Pictures.ID)).isFalse();
    // The count is there from the start, at zero, for the alert that reads its rise.
    assertThat(meters.find("creations.reported").tags("app", "poster-maker").counter().count())
        .isZero();
    safety.report(Pictures.ID, "203.0.113.7", "why");
    assertThat(safety.hidden(Pictures.ID)).isTrue();
    assertThat(safety.reports())
        .containsExactly(new Reports.Report(Pictures.ID, Pictures.NOW, "203.0.113.7", "why"));
    safety.report(Pictures.ID, "198.51.100.1", "again");
    assertThat(meters.find("creations.reported").tags("app", "poster-maker").counter().count())
        .isEqualTo(1.0);
    assertThat(safety.restore(Pictures.ID)).isTrue();
    assertThat(safety.hidden(Pictures.ID)).isFalse();
    assertThat(safety.restore(Pictures.ID)).isFalse();
  }

  @Test
  void oneAddressReportsOnlySoManyAnHour() {
    assertThat(safety.mayReport("a")).isTrue();
    assertThat(safety.mayReport("a")).isTrue();
    assertThat(safety.mayReport("a")).isFalse();
    assertThat(safety.mayReport("b")).isTrue();
    time.set(Pictures.NOW.plus(Duration.ofMinutes(61)));
    assertThat(safety.mayReport("a")).isTrue();
  }

  @Test
  void whoMadeWhatIsRecordedAndFound() {
    assertThat(safety.record(Pictures.ID)).isEmpty();
    safety.record(Pictures.ID, "203.0.113.7", "hash", "western");
    assertThat(safety.record(Pictures.ID))
        .contains(
            new MakerRecords.Entry(Pictures.ID, Pictures.NOW, "203.0.113.7", "hash", "western"));
  }

  @Test
  void tidyingDropsReportsOfPicturesThatAreGoneAndOldRecords() throws Exception {
    final String gone = "1f8fad5b-d9cb-469f-a165-70867728950e";
    store.save(Pictures.poster("T", "", ""), new byte[] {1}, new byte[] {2});
    safety.report(Pictures.ID, "a", "");
    safety.report(gone, "a", "");
    safety.record(gone, "a", "m", "action");
    time.set(Pictures.NOW.plus(Duration.ofDays(31)));
    safety.record(Pictures.ID, "a", "m", "action");
    safety.tidy();
    assertThat(safety.hidden(Pictures.ID)).isTrue();
    assertThat(safety.hidden(gone)).isFalse();
    assertThat(Files.readAllLines(dir.resolve("records.jsonl"))).hasSize(1);
  }

  @Test
  void aReportThatCantBeDroppedIsLeftForNextTime() throws Exception {
    safety.report(Pictures.ID, "a", "");
    // A folder where the report's file was: it can't be deleted while it holds something.
    final Path file = dir.resolve("reports").resolve(Pictures.ID + ".json");
    Files.delete(file);
    Files.createDirectories(file.resolve("inside"));
    safety.record("old", "a", "m", "action");
    time.set(Pictures.NOW.plus(Duration.ofDays(31)));
    safety.tidy();
    // The records are pruned all the same.
    assertThat(Files.readString(dir.resolve("records.jsonl"))).isEmpty();
  }

  @Test
  void theSettingsMakeTheChecksTheFoldersAndTheLimit() throws Exception {
    final SafetyUse use =
        new SafetyUse(
            true,
            "http://127.0.0.1:1/v1/chat/completions",
            1,
            1,
            dir.resolve("r").toString(),
            dir.resolve("rec").resolve("records.jsonl").toString(),
            30,
            1);
    final Safety real = new Safety(use, store);
    // Nothing answers there: the check can't be made, so it refuses.
    assertThat(real.words("x")).isEqualTo(Safety.WORDS_UNCHECKED);
    assertThatThrownBy(() -> real.photo(Pictures.png(8, 8))).hasMessage(Safety.PHOTO_UNCHECKED);
    real.report(Pictures.ID, "a", "");
    assertThat(dir.resolve("r").resolve(Pictures.ID + ".json")).exists();
    real.record(Pictures.ID, "a", "m", "action");
    assertThat(dir.resolve("rec").resolve("records.jsonl")).exists();
    assertThat(real.record(Pictures.ID).orElseThrow().when())
        .isAfter(Instant.now().minusSeconds(60));
    assertThat(real.mayReport("a")).isTrue();
    assertThat(real.mayReport("a")).isFalse();

    final Safety off =
        new Safety(
            new SafetyUse(false, use.url(), 1, 1, use.reportsDir(), use.recordsFile(), 30, 1),
            store);
    assertThat(off.words("x")).isNull();
    off.photo(new byte[] {1});
    off.result(new byte[] {1});
  }
}
