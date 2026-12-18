package com.lantz.postermaker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/** Poster Maker: a poster from a photo of someone and a few words. */
@SpringBootApplication
@org.springframework.scheduling.annotation.EnableScheduling
@EnableConfigurationProperties({
  PosterMakerProperties.class,
  Keep.class,
  DemoUse.class,
  SafetyUse.class
})
// Not a utility class: Spring instantiates (and CGLIB-proxies) it as a @Configuration, so it needs
// a non-private constructor. Same targeted suppression as the other apps in this workspace.
@SuppressWarnings("PMD.UseUtilityClass")
public class PosterMakerApplication {

  public static void main(final String[] args) {
    SpringApplication.run(PosterMakerApplication.class, args);
  }
}
