package com.lantz.postermaker;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

class ColourControllerTest {

  private static final byte[] ART = Pictures.png(140, 10);

  @TempDir Path dir;

  private PosterStore store;
  private ColourController controller;

  @BeforeEach
  void setUp() {
    store = new PosterStore(dir);
    controller = new ColourController(store);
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
