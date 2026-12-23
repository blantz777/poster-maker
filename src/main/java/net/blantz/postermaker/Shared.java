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

import java.nio.file.Path;
import java.time.Duration;
import javax.imageio.ImageIO;
import net.blantz.appcommons.GuardedFetcher;
import net.blantz.appcommons.Makers;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** What Poster Maker takes from the apps' shared library, set up with its own settings. */
@Configuration
public class Shared {

  /**
   * Pictures are decoded and written in memory. ImageIO otherwise copies each one it reads or
   * writes to a temporary file ({@code imageio*.tmp}) meanwhile, and a photo is to be nowhere on
   * disk (#4).
   */
  public Shared() {
    ImageIO.setUseCache(false);
  }

  /**
   * Who made each poster, so that only its maker can change its words or delete it.
   *
   * @param dir where the makers' files are kept
   * @param most how many posters one maker keeps
   * @return the makers
   */
  @Bean
  public Makers makers(
      @Value("${poster-maker.makers-dir:makers}") final String dir,
      @Value("${poster-maker.max-per-maker:10}") final int most) {
    return new Makers(Path.of(dir), most);
  }

  /**
   * Downloads a photo from a public web link; it may be as large as an uploaded one.
   *
   * @param props the largest photo taken
   * @return the fetcher
   */
  @Bean
  public GuardedFetcher fetcher(final PosterMakerProperties props) {
    return new GuardedFetcher(props.maxPhotoBytes(), Duration.ofSeconds(30));
  }
}
