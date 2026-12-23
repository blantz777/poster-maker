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

import java.time.Duration;
import net.blantz.appcommons.Retention;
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
