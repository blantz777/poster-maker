package com.lantz.postermaker;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SharedTest {

  @TempDir Path dir;

  @Test
  void picturesAreReadAndWrittenWithoutATemporaryFile() throws IOException {
    final boolean before = ImageIO.getUseCache();
    final java.io.File where = ImageIO.getCacheDirectory();
    try {
      ImageIO.setUseCache(true);
      ImageIO.setCacheDirectory(dir.toFile());
      assertThat(new Shared()).isNotNull();
      assertThat(ImageIO.getUseCache()).isFalse();
      // A photo decoded and a picture written leave nothing where ImageIO would have put them.
      assertThat(Effects.apply("bw", Pictures.png(64, 48), 32, 1)).isNotEmpty();
      try (Stream<Path> files = Files.list(dir)) {
        assertThat(files.toList()).isEqualTo(List.of());
      }
    } finally {
      ImageIO.setCacheDirectory(where);
      ImageIO.setUseCache(before);
    }
  }

  @Test
  void theMakersAndTheFetcherAreMade() {
    final Shared shared = new Shared();
    assertThat(shared.makers(dir.resolve("makers").toString(), 3)).isNotNull();
    assertThat(shared.fetcher(Pictures.props("http://x", dir.toString()))).isNotNull();
  }
}
