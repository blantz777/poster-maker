package com.lantz.postermaker;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.function.Predicate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Downloads a photo from a web link, to make a picture from.
 *
 * <p>The page is open to anyone, so a link is only followed to a public address: an {@code http} or
 * {@code https} link whose host resolves to nothing on this machine or the home network. Every
 * redirect is checked the same way, and a download stops at the largest photo taken.
 */
@Component
public class PhotoFetcher {

  /** How many redirects one link may go through. */
  static final int MAX_HOPS = 3;

  private static final Duration TIMEOUT = Duration.ofSeconds(30);

  private final HttpClient http =
      HttpClient.newBuilder()
          .version(HttpClient.Version.HTTP_1_1)
          .followRedirects(HttpClient.Redirect.NEVER)
          .connectTimeout(Duration.ofSeconds(10))
          .build();
  private final Predicate<InetAddress> refused;
  private final long max;

  /** Creates the fetcher; a photo from a link may be as large as an uploaded one. */
  @Autowired
  public PhotoFetcher(final PosterMakerProperties props) {
    this(PhotoFetcher::internal, props.maxPhotoBytes());
  }

  PhotoFetcher(final Predicate<InetAddress> refused, final long max) {
    this.refused = refused;
    this.max = max;
  }

  /** A link that can't be used; the message is a sentence for the page. */
  public static final class Refused extends IOException {
    private static final long serialVersionUID = 1L;

    Refused(final String message) {
      super(message);
    }

    Refused(final String message, final Throwable cause) {
      super(message, cause);
    }
  }

  /**
   * The bytes of what a link points at, held in memory only: nothing is written to disk.
   *
   * @param link the link the maker gave
   * @throws Refused if the link is not a public web address, doesn't answer with a file, or the
   *     file is too large
   */
  public byte[] photo(final String link) throws Refused {
    URI uri = parse(link);
    for (int hop = 0; hop <= MAX_HOPS; hop++) {
      check(uri);
      final HttpResponse<InputStream> res = get(uri);
      try (InputStream body = res.body()) {
        final String next = res.headers().firstValue("Location").orElse("");
        if (res.statusCode() / 100 == 3 && !next.isEmpty()) {
          uri = parse(uri.resolve(next).toString());
          continue;
        }
        if (res.statusCode() != 200) throw new Refused("That link didn’t answer with a file.");
        return read(body);
      } catch (Refused e) {
        throw e;
      } catch (IOException | IllegalArgumentException e) {
        throw new Refused("That link couldn’t be downloaded.", e);
      }
    }
    throw new Refused("That link redirects too many times.");
  }

  private static URI parse(final String link) throws Refused {
    try {
      final URI uri = new URI(link.strip());
      final String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
      if (uri.getHost() != null && ("http".equals(scheme) || "https".equals(scheme))) return uri;
    } catch (URISyntaxException e) {
      // said below
    }
    throw new Refused("That isn’t a web link. It should start with http:// or https://.");
  }

  /** Refuses a host that is, or may be, on this machine or the home network. */
  private void check(final URI uri) throws Refused {
    try {
      for (final InetAddress address : InetAddress.getAllByName(uri.getHost())) {
        if (refused.test(address)) throw new Refused("That link isn’t on the public internet.");
      }
    } catch (java.net.UnknownHostException e) {
      throw new Refused("That link’s site couldn’t be found.", e);
    }
  }

  private HttpResponse<InputStream> get(final URI uri) throws Refused {
    try {
      return http.send(
          HttpRequest.newBuilder(uri).timeout(TIMEOUT).GET().build(),
          HttpResponse.BodyHandlers.ofInputStream());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new Refused("That link couldn’t be downloaded.", e);
    } catch (IOException | IllegalArgumentException e) {
      throw new Refused("That link couldn’t be downloaded.", e);
    }
  }

  private byte[] read(final InputStream body) throws IOException {
    final byte[] buffer = new byte[64 * 1024];
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    for (int n = body.read(buffer); n >= 0; n = body.read(buffer)) {
      if (out.size() + n > max) throw new Refused("That file is too large.");
      out.write(buffer, 0, n);
    }
    return out.toByteArray();
  }

  /** Whether an address is on this machine or a private network. */
  static boolean internal(final InetAddress address) {
    final byte[] b = address.getAddress();
    final boolean carrierNat = b.length == 4 && (b[0] & 0xff) == 100 && (b[1] & 0xc0) == 64;
    final boolean uniqueLocal = b.length == 16 && (b[0] & 0xfe) == 0xfc;
    return address.isAnyLocalAddress()
        || address.isLoopbackAddress()
        || address.isLinkLocalAddress()
        || address.isSiteLocalAddress()
        || address.isMulticastAddress()
        || carrierNat
        || uniqueLocal;
  }
}
