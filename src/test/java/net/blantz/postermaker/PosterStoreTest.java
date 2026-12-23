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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PosterStoreTest {

  private static final String OTHER = "1f8fad5b-d9cb-469f-a165-70867728950e";

  @TempDir Path dir;

  private PosterStore store() {
    return new PosterStore(dir.resolve("posters"));
  }

  @Test
  void keepsAPosterWithBothPictures() throws IOException {
    final Poster poster = Pictures.poster("Title", "Tagline", "Credit");
    store().save(poster, new byte[] {1}, new byte[] {2, 3});
    assertThat(store().find(Pictures.ID)).contains(poster);
    assertThat(store().art(Pictures.ID)).hasValue(new byte[] {1});
    assertThat(store().sheet(Pictures.ID)).hasValue(new byte[] {2, 3});
    // Saved again with other words, it is replaced.
    final Poster worded = poster.worded("New", "", "");
    store().save(worded, new byte[] {1}, new byte[] {9});
    assertThat(store().find(Pictures.ID)).contains(worded);
    assertThat(worded.about()).isEqualTo(poster.about());
    assertThat(worded.people()).isEqualTo(1);
    assertThat(worded.created()).isEqualTo(poster.created());
    assertThat(worded.style()).isEqualTo("action");
    assertThat(store().sheet(Pictures.ID)).hasValue(new byte[] {9});
  }

  @Test
  void theSettingsNameTheFolder() throws IOException {
    final PosterStore fromProps =
        new PosterStore(Pictures.props("http://x", dir.resolve("p").toString()));
    fromProps.save(Pictures.poster("T", "", ""), new byte[] {1}, new byte[] {2});
    assertThat(dir.resolve("p").resolve(Pictures.ID).resolve("poster.json")).exists();
  }

  @Test
  void nothingIsFoundForAnUnknownOrOddId() throws IOException {
    assertThat(store().all()).isEmpty();
    assertThat(store().find(Pictures.ID)).isEmpty();
    assertThat(store().find("../" + Pictures.ID)).isEmpty();
    assertThat(store().art(Pictures.ID)).isEmpty();
    assertThat(store().sheet("nope")).isEmpty();
    assertThat(store().delete(Pictures.ID)).isFalse();
  }

  @Test
  void listsNewestFirstAndSkipsWhatItCantRead() throws IOException {
    final Poster older = Pictures.poster("Older", "", "");
    final Poster newer =
        new Poster(
            OTHER,
            "western",
            "Newer",
            "",
            "",
            2,
            "",
            0,
            false,
            0,
            "",
            Pictures.NOW.plusSeconds(60));
    store().save(older, new byte[] {1}, new byte[] {2});
    store().save(newer, new byte[] {1}, new byte[] {2});
    Files.createDirectories(dir.resolve("posters").resolve("empty"));
    final Path broken = dir.resolve("posters").resolve("2f8fad5b-d9cb-469f-a165-70867728950e");
    Files.createDirectories(broken);
    Files.writeString(broken.resolve("poster.json"), "{not json");
    assertThat(store().all()).containsExactly(newer, older);
    assertThat(store().find(broken.getFileName().toString())).isEmpty();
  }

  @Test
  void aPosterKeptBeforeTheWallChoiceIsOnTheWall() throws IOException {
    final Poster hidden = Pictures.poster("T", "", "");
    final Poster off =
        new Poster(hidden.id(), "action", "T", "", "", 1, "", 0, false, 0, "", Pictures.NOW, true);
    store().save(off, new byte[] {1}, new byte[] {2});
    assertThat(store().find(Pictures.ID)).contains(off);
    // The same file as it was written before the choice existed.
    final Path json = dir.resolve("posters").resolve(Pictures.ID).resolve("poster.json");
    Files.writeString(
        json, Files.readString(json).replaceAll(",\\s*\"unlisted\"\\s*:\\s*true", ""));
    assertThat(Files.readString(json)).doesNotContain("unlisted");
    assertThat(store().find(Pictures.ID)).contains(hidden);
  }

  @Test
  void aMissingPictureIsNoPicture() throws IOException {
    store().save(Pictures.poster("T", "", ""), new byte[] {1}, new byte[] {2});
    Files.delete(dir.resolve("posters").resolve(Pictures.ID).resolve("art.png"));
    assertThat(store().art(Pictures.ID)).isEmpty();
    assertThat(store().sheet(Pictures.ID)).isPresent();
  }

  @Test
  void aFolderThatIsAFileListsNothing() throws IOException {
    Files.writeString(dir.resolve("posters"), "a file");
    assertThat(store().all()).isEmpty();
  }

  @Test
  void deletesAPosterAndItsFolder() throws IOException {
    store().save(Pictures.poster("T", "", ""), new byte[] {1}, new byte[] {2});
    assertThat(store().delete(Pictures.ID)).isTrue();
    assertThat(dir.resolve("posters").resolve(Pictures.ID)).doesNotExist();
    assertThat(store().all()).isEmpty();
    assertThat(store().delete(Pictures.ID)).isFalse();
  }

  @Test
  void aPosterKeptBeforeAnimalsHasNone() throws Exception {
    final PosterStore store = new PosterStore(dir);
    store.save(Pictures.poster("Old", "", ""), Pictures.png(4, 4), Pictures.png(4, 4));
    final java.nio.file.Path json = dir.resolve(Pictures.ID).resolve("poster.json");
    java.nio.file.Files.writeString(
        json, java.nio.file.Files.readString(json).replaceAll("\"animal\":\"[^\"]*\",", ""));
    assertThat(java.nio.file.Files.readString(json)).doesNotContain("\"animal\":");
    final Poster kept = store.find(Pictures.ID).orElseThrow();
    assertThat(kept.animal()).isNull();
    assertThat(kept.pet()).isEmpty();
    assertThat(Pictures.poster("New", "", "").pet()).isEmpty();
  }

  @Test
  void anIdThatIsAPathFindsNothingEvenWhereAPosterIs() throws IOException {
    // A poster kept by another store, in a folder beside this store's.
    new PosterStore(dir.resolve("other"))
        .save(Pictures.poster("T", "", ""), new byte[] {1}, new byte[] {2});
    Files.createDirectories(dir.resolve("posters"));
    final String outside = "../other/" + Pictures.ID;
    assertThat(dir.resolve("posters").resolve(outside).resolve("poster.json")).exists();
    assertThat(store().find(outside)).isEmpty();
    assertThat(store().art(outside)).isEmpty();
  }

  @Test
  void aPictureWithoutItsWordsIsNotAPoster() throws IOException {
    store().save(Pictures.poster("T", "", ""), new byte[] {1}, new byte[] {2});
    Files.delete(dir.resolve("posters").resolve(Pictures.ID).resolve("poster.json"));
    assertThat(store().art(Pictures.ID)).isEmpty();
    assertThat(store().sheet(Pictures.ID)).isEmpty();
  }
}
