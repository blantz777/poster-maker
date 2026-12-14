package com.lantz.postermaker;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class PosterMakerApplicationTest {

  @TempDir static Path posters;

  @DynamicPropertySource
  static void props(final DynamicPropertyRegistry registry) {
    registry.add("cluster.config", () -> "/nonexistent/cluster.properties");
    registry.add("poster-maker.posters-dir", posters::toString);
    registry.add("poster-maker.makers-dir", () -> posters.resolve("../makers").toString());
  }

  @Autowired private PosterController controller;
  @Autowired private PosterMakerProperties props;

  @Test
  void startsWithTheStylesAndAnEmptyWall() {
    assertThat(controller.choices()).containsKey("styles");
    assertThat(controller.posters()).isEmpty();
    assertThat(controller.poster("nope").getStatusCode().value()).isEqualTo(404);
  }

  @Test
  void thePictureUrlComesFromTheClusterKeys() {
    assertThat(props.artUrl()).isEqualTo("http://defiant.blantz.net:8080/v1/images/art");
    assertThat(props.width()).isEqualTo(1024);
    assertThat(props.height()).isEqualTo(1504);
    assertThat(props.maxPosters()).isEqualTo(200);
    assertThat(props.maxWaiting()).isEqualTo(10);
    assertThat(props.maxPhotoBytes()).isEqualTo(10_485_760);
    assertThat(props.artTimeoutSeconds()).isEqualTo(900);
  }
}
