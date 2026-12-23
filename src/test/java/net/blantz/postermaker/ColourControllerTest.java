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

import java.nio.file.Path;
import net.blantz.appcommons.Makers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

class ColourControllerTest {

  private static final byte[] ART = Pictures.png(140, 10);

  @TempDir Path dir;

  private final java.util.concurrent.atomic.AtomicReference<Makers.Visitor> who =
      new java.util.concurrent.atomic.AtomicReference<>(new Makers.Visitor("", "", false));

  private PosterStore store;
  private Safety safety;
  private ColourController controller;

  @BeforeEach
  void setUp() {
    store = new PosterStore(dir.resolve("posters"));
    safety = Pictures.safety(store, dir.resolve("safety"));
    controller =
        new ColourController(store, safety, new Makers(dir.resolve("makers"), 2, who::get));
  }

  @Test
  void aReportedPagesAnswerIsTheOwnersAlone() throws Exception {
    keep(Kind.COLOUR);
    safety.report(Pictures.ID, "203.0.113.7", "");
    assertThat(controller.answer(Pictures.ID).getStatusCode().value()).isEqualTo(404);
    who.set(new Makers.Visitor("", "", true));
    assertThat(controller.answer(Pictures.ID).getStatusCode().value()).isEqualTo(200);
  }

  private void keep(final String style) throws Exception {
    store.save(
        new Poster(Pictures.ID, style, "Us", "", "", 1, "", 0, false, 0, "", Pictures.NOW),
        ART,
        ART);
  }

  @Test
  void aPageToColourHasItsAnswer() throws Exception {
    keep(Kind.COLOUR);
    final ResponseEntity<byte[]> res = controller.answer(Pictures.ID);
    assertThat(res.getStatusCode().value()).isEqualTo(200);
    assertThat(res.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_PNG);
    assertThat(res.getHeaders().getCacheControl()).isEqualTo("max-age=86400");
    // The answer, without the title: made from the kept painting.
    assertThat(res.getBody()).isEqualTo(ColourByNumber.of(ART, "").answer());
    assertThat(Pictures.read(res.getBody()).getRGB(800, 150) & 0xFFFFFF).isEqualTo(0x95918C);
  }

  @Test
  void anotherKindOfPictureHasNone() throws Exception {
    keep("action");
    assertThat(controller.answer(Pictures.ID).getStatusCode().value()).isEqualTo(404);
  }

  @Test
  void aPictureThatIsNotThereHasNone() throws Exception {
    assertThat(controller.answer(Pictures.ID).getStatusCode().value()).isEqualTo(404);
  }
}
