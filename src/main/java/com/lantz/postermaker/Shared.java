package com.lantz.postermaker;

import com.lantz.appcommons.GuardedFetcher;
import com.lantz.appcommons.Makers;
import java.nio.file.Path;
import java.time.Duration;
import javax.imageio.ImageIO;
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
