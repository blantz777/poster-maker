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

import io.micrometer.core.instrument.Metrics;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import net.blantz.appcommons.AddressLimiter;
import net.blantz.appcommons.MakerRecords;
import net.blantz.appcommons.Reports;
import net.blantz.appcommons.SafetyCheck;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * What keeps a stranger's photo and words fit for a public page (cluster-build#51): the words, the
 * photo and every painted picture of a visitor from outside are checked before anyone else sees
 * them; anyone may report a picture, which hides it at once; and who made what is recorded for the
 * owner. A check that can't be made refuses: from outside, nothing is shown unchecked.
 */
@Component
public class Safety {

  /** A check that said no, or couldn't be made: its message is the sentence for the maker. */
  public static final class Refused extends IOException {
    private static final long serialVersionUID = 1L;

    Refused(final String sentence) {
      super(sentence);
    }
  }

  static final String WORDS_REFUSED =
      "Those words can't be used here. Please change them and try again.";
  static final String WORDS_UNCHECKED =
      "The words couldn't be checked just now. Please try again in a few minutes.";
  static final String PHOTO_REFUSED = "That photo can't be used here. Please choose another.";
  static final String PHOTO_UNCHECKED =
      "The photo couldn't be checked just now. Please try again in a few minutes.";
  static final String RESULT_REFUSED =
      "The picture that came out can't be shown here. Please try another photo or other words.";
  static final String RESULT_UNCHECKED =
      "The picture couldn't be checked just now. Please try again in a few minutes.";

  private static final Logger log = LoggerFactory.getLogger(Safety.class);
  private static final String APP = "poster-maker";

  private final @Nullable SafetyCheck check;
  private final @Nullable SafetyCheck wordsCheck;
  private final Reports reports;
  private final MakerRecords records;
  private final PosterStore store;
  private final AddressLimiter reporters;

  /**
   * Creates it from the settings.
   *
   * @param use the settings
   * @param store the kept pictures
   */
  @Autowired
  public Safety(final SafetyUse use, final PosterStore store) {
    this(
        use.enabled()
            ? new SafetyCheck(use.url(), Duration.ofSeconds(use.pictureTimeoutSeconds()))
            : null,
        use.enabled()
            ? new SafetyCheck(use.url(), Duration.ofSeconds(use.wordsTimeoutSeconds()))
            : null,
        new Reports(Path.of(use.reportsDir())),
        new MakerRecords(Path.of(use.recordsFile()), Duration.ofDays(use.recordDays())),
        store,
        use.reportsPerAddressPerHour(),
        Clock.systemUTC());
    if (!use.enabled()) log.warn("Safety: checks are off (poster-maker.safety.enabled=false)");
  }

  Safety(
      final @Nullable SafetyCheck pictures,
      final @Nullable SafetyCheck words,
      final Reports reports,
      final MakerRecords records,
      final PosterStore store,
      final int reportsPerHour,
      final Clock clock) {
    this.check = pictures;
    this.wordsCheck = words;
    this.reports = reports;
    this.records = records;
    this.store = store;
    this.reporters = new AddressLimiter(reportsPerHour, Duration.ofHours(1), clock::millis);
    // Counted from zero at startup: the owner's alert reads the counter's rise, and a counter
    // that first appears at 1 shows none.
    Metrics.counter("creations.reported", "app", APP);
  }

  /**
   * Checks what a visitor typed.
   *
   * @param words the words; blank ones are left out
   * @return a sentence for the visitor when they can't be used, else {@code null}
   */
  public @Nullable String words(final String... words) {
    if (wordsCheck == null) return null;
    try {
      return say(wordsCheck.words(words), "words", WORDS_REFUSED, WORDS_UNCHECKED);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return WORDS_UNCHECKED;
    }
  }

  /**
   * Checks a photo a visitor sent.
   *
   * @param file the photo
   * @throws Refused when it can't be used
   * @throws InterruptedException if interrupted while waiting
   */
  public void photo(final byte[] file) throws Refused, InterruptedException {
    if (check == null) return;
    final String no = say(check.picture(file), "photo", PHOTO_REFUSED, PHOTO_UNCHECKED);
    if (no != null) throw new Refused(no);
  }

  /**
   * Checks a picture painted for a visitor.
   *
   * @param file the picture
   * @throws Refused when it can't be shown
   * @throws InterruptedException if interrupted while waiting
   */
  public void result(final byte[] file) throws Refused, InterruptedException {
    if (check == null) return;
    final String no = say(check.picture(file), "result", RESULT_REFUSED, RESULT_UNCHECKED);
    if (no != null) throw new Refused(no);
  }

  private static @Nullable String say(
      final SafetyCheck.Verdict verdict,
      final String what,
      final String refused,
      final String unchecked) {
    if (verdict.ok()) return null;
    final String why = verdict.refused() ? "refused" : "unchecked";
    // What was found and the model's own sentence; never the visitor's words or picture.
    log.warn("Safety: {} {} {} -- {}", what, why, verdict.found(), verdict.note());
    Metrics.counter("creations.refused", "app", APP, "what", what, "why", why).increment();
    return verdict.refused() ? refused : unchecked;
  }

  /**
   * Records who asked for a picture, for the owner alone.
   *
   * @param id the picture's id
   * @param address the address it was asked from
   * @param maker the hash of its maker's browser key
   * @param what its kind
   */
  public void record(final String id, final String address, final String maker, final String what) {
    records.add(id, address, maker, what);
  }

  /**
   * A picture's record.
   *
   * @param id the picture's id
   * @return who asked for it, while that is kept
   */
  public Optional<MakerRecords.Entry> record(final String id) {
    return records.find(id);
  }

  /**
   * Whether one more report may come from an address this hour.
   *
   * @param address the address the report came from
   * @return false when it has reported as many as it may
   */
  public boolean mayReport(final String address) {
    return reporters.allow(address);
  }

  /**
   * Reports a picture: it is hidden from now on.
   *
   * @param id the picture's id
   * @param address the address the report came from
   * @param reason what the visitor wrote
   * @throws IOException if the report can't be kept
   */
  public void report(final String id, final String address, final String reason)
      throws IOException {
    if (reports.report(id, address, reason)) {
      Metrics.counter("creations.reported", "app", APP).increment();
    }
  }

  /**
   * Whether a picture was reported and not put back.
   *
   * @param id the picture's id
   * @return true if only the owner is to see it
   */
  public boolean hidden(final String id) {
    return reports.hidden(id);
  }

  /**
   * The reports waiting for the owner.
   *
   * @return them, newest first
   */
  public List<Reports.Report> reports() {
    return reports.all();
  }

  /**
   * Puts a reported picture back.
   *
   * @param id the picture's id
   * @return whether it was reported
   * @throws IOException if the report can't be removed
   */
  public boolean restore(final String id) throws IOException {
    return reports.clear(id);
  }

  /** Every hour: the reports of pictures that are gone go, and the records past their days. */
  @Scheduled(initialDelayString = "PT3M", fixedDelayString = "PT1H")
  public void tidy() {
    for (final Reports.Report report : reports.all()) {
      if (store.find(report.id()).isPresent()) continue;
      try {
        reports.clear(report.id());
      } catch (IOException e) {
        log.warn("Safety: can't drop the report of {} -- {}", report.id(), e.toString());
      }
    }
    records.prune();
  }
}
