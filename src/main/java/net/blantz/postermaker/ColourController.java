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

import java.io.IOException;
import java.time.Duration;
import java.util.Optional;
import net.blantz.appcommons.Makers;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The answer to a page to colour by number: the same page coloured in. */
@RestController
@RequestMapping("/api")
public class ColourController {

  /** How long a browser may keep an answer: it is made from the painting, which never changes. */
  static final Duration KEPT = Duration.ofDays(1);

  private final PosterStore store;
  private final Safety safety;
  private final Makers makers;

  public ColourController(final PosterStore store, final Safety safety, final Makers makers) {
    this.store = store;
    this.safety = safety;
    this.makers = makers;
  }

  /**
   * A page's answer as a PNG, made from the kept painting when asked for; 404 for a picture that
   * isn't there or isn't a page to colour.
   */
  @GetMapping("/posters/{id}/answer")
  public ResponseEntity<byte[]> answer(@PathVariable final String id) throws IOException {
    final Optional<byte[]> art =
        store
            .find(id)
            .filter(p -> Kind.COLOUR.equals(p.style()))
            // A reported page's answer is hidden with it.
            .filter(p -> makers.admin() || !safety.hidden(id))
            .flatMap(p -> store.art(id));
    if (art.isEmpty()) return ResponseEntity.notFound().build();
    return ResponseEntity.ok()
        .contentType(MediaType.IMAGE_PNG)
        .cacheControl(CacheControl.maxAge(KEPT))
        .body(ColourByNumber.of(art.get(), "").answer());
  }
}
