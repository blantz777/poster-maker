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
