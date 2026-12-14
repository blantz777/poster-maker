package com.lantz.postermaker;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;
import org.springframework.stereotype.Service;

/** Has the router paint a poster's picture from a photo ({@code POST /v1/images/art}). */
@Service
public class ArtClient {

  private final PosterMakerProperties props;
  private final ObjectMapper mapper = new ObjectMapper();
  private final HttpClient http;

  public ArtClient(final PosterMakerProperties props) {
    this.props = props;
    this.http =
        HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5))
            .build();
  }

  /**
   * Paints the people of a photo as the prompt says.
   *
   * @param prompt what to paint
   * @param photo the photo's file bytes
   * @return the PNG file's bytes
   * @throws IOException if the router refused, failed, took too long or answered no picture
   * @throws InterruptedException if interrupted while waiting
   */
  public byte[] paint(final String prompt, final byte[] photo)
      throws IOException, InterruptedException {
    final String body =
        mapper.writeValueAsString(
            mapper
                .createObjectNode()
                .put("kind", "poster")
                .put("prompt", prompt)
                .put("width", props.width())
                .put("height", props.height())
                .put("image", Base64.getEncoder().encodeToString(photo)));
    final HttpResponse<byte[]> res =
        http.send(
            HttpRequest.newBuilder(URI.create(props.artUrl()))
                .timeout(Duration.ofSeconds(props.artTimeoutSeconds()))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build(),
            HttpResponse.BodyHandlers.ofByteArray());
    if (res.statusCode() != 200) {
      throw new IOException("art error: HTTP " + res.statusCode() + " from the router");
    }
    if (res.body().length == 0) throw new IOException("art error: no picture");
    return res.body();
  }
}
