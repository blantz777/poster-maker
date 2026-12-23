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

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.WireMockServer;
import java.io.IOException;
import net.blantz.appcommons.testing.TestNet;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ArtClientTest {

  private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G'};

  private WireMockServer router;
  private ArtClient art;

  @BeforeEach
  void setUp() {
    router = new WireMockServer(options().bindAddress(TestNet.LOOPBACK).dynamicPort());
    router.start();
    art =
        new ArtClient(
            Pictures.props(
                "http://" + TestNet.LOOPBACK + ":" + router.port() + "/v1/images/art", "posters"));
  }

  @AfterEach
  void tearDown() {
    router.stop();
  }

  @Test
  void asksForAPosterFromThePhotoAndAnswersThePng() throws Exception {
    router.stubFor(post("/v1/images/art").willReturn(aResponse().withStatus(200).withBody(PNG)));

    assertThat(art.paint("a western poster", new byte[] {'A', 'B', 'C'}, false)).isEqualTo(PNG);

    router.verify(
        postRequestedFor(urlEqualTo("/v1/images/art"))
            .withHeader("Content-Type", equalTo("application/json"))
            .withRequestBody(
                equalToJson(
                    "{\"kind\":\"poster\",\"prompt\":\"a western poster\","
                        + "\"width\":320,\"height\":480,\"image\":\"QUJD\"}"))
            .withoutHeader("Upgrade"));
  }

  @Test
  void aRefusalIsAnError() {
    router.stubFor(post("/v1/images/art").willReturn(aResponse().withStatus(503)));
    assertThatThrownBy(() -> art.paint("p", new byte[] {1}, false))
        .isInstanceOf(IOException.class)
        .hasMessage("art error: HTTP 503 from the router");
  }

  @Test
  void noPictureIsAnError() {
    router.stubFor(post("/v1/images/art").willReturn(aResponse().withStatus(200)));
    assertThatThrownBy(() -> art.paint("p", new byte[] {1}, false))
        .isInstanceOf(IOException.class)
        .hasMessage("art error: no picture");
  }

  @Test
  void aRouterSlowerThanTheTimeoutIsAnError() {
    router.stubFor(
        post("/v1/images/art")
            .willReturn(aResponse().withStatus(200).withBody(PNG).withFixedDelay(7000)));
    assertThatThrownBy(() -> art.paint("p", new byte[] {1}, false)).isInstanceOf(IOException.class);
  }

  @Test
  void aWidePictureSwapsTheSides() throws Exception {
    router.stubFor(post("/v1/images/art").willReturn(aResponse().withStatus(200).withBody(PNG)));
    art.paint("a postcard", new byte[] {'A', 'B', 'C'}, true);
    router.verify(
        postRequestedFor(urlEqualTo("/v1/images/art"))
            .withRequestBody(
                equalToJson(
                    "{\"kind\":\"poster\",\"prompt\":\"a postcard\","
                        + "\"width\":480,\"height\":320,\"image\":\"QUJD\"}")));
    assertThat(art.longSide()).isEqualTo(480);
    assertThat(
            new ArtClient(
                    new PosterMakerProperties(
                        "http://x", 5, 640, 480, "p", 3, 2, 1, 3, 4096, 1_000_000))
                .longSide())
        .isEqualTo(640);
  }

  @Test
  void aPictureMayHaveASizeOfItsOwn() throws Exception {
    router.stubFor(post("/v1/images/art").willReturn(aResponse().withStatus(200).withBody(PNG)));
    assertThat(art.paint("a frame", new byte[] {'A', 'B', 'C'}, 640, 704)).isEqualTo(PNG);
    router.verify(
        postRequestedFor(urlEqualTo("/v1/images/art"))
            .withRequestBody(
                equalToJson(
                    "{\"kind\":\"poster\",\"prompt\":\"a frame\","
                        + "\"width\":640,\"height\":704,\"image\":\"QUJD\"}")));
  }
}
