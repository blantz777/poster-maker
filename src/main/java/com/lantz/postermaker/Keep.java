package com.lantz.postermaker;

import com.lantz.appcommons.Retention;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The {@code poster-maker.keep.*} settings: how long a picture a visitor from outside the home
 * network made is kept ({@link Shelf}). What the home network made is kept.
 *
 * @param safeHours how long an outside picture is guaranteed; after that it gives way when room is
 *     needed
 * @param longestDays how long one is kept at most
 */
@ConfigurationProperties(prefix = "poster-maker.keep")
public record Keep(@DefaultValue("24") int safeHours, @DefaultValue("7") int longestDays) {

  /**
   * The same as a rule.
   *
   * @return the guaranteed time and the longest
   */
  public Retention retention() {
    return new Retention(Duration.ofHours(safeHours), Duration.ofDays(longestDays));
  }
}
