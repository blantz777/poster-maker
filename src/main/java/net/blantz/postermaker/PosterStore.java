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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Finished posters on disk, one folder each: {@code poster.json} (the words), {@code art.png} (the
 * painted picture, kept so the words can be changed without painting again) and {@code poster.png}
 * (the lettered poster). The photo a poster was painted from is never kept.
 */
@Service
public class PosterStore {

  private static final Logger log = LoggerFactory.getLogger(PosterStore.class);
  private static final Pattern ID = Pattern.compile("[0-9a-f-]{36}");
  private static final String JSON = "poster.json";
  private static final String ART = "art.png";
  private static final String SHEET = "poster.png";

  private final Path dir;
  private final ObjectMapper mapper;

  @Autowired
  public PosterStore(final PosterMakerProperties props) {
    this(Path.of(props.postersDir()));
  }

  PosterStore(final Path dir) {
    this.dir = dir;
    this.mapper =
        new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
  }

  /**
   * Keeps a poster, new or changed.
   *
   * @param poster the words
   * @param art the painted picture's PNG
   * @param sheet the lettered poster's PNG
   */
  public void save(final Poster poster, final byte[] art, final byte[] sheet) throws IOException {
    final Path folder = dir.resolve(poster.id());
    Files.createDirectories(folder);
    Files.write(folder.resolve(ART), art);
    Files.write(folder.resolve(SHEET), sheet);
    // Written last: a poster is there once its words are.
    Files.write(folder.resolve(JSON), mapper.writeValueAsBytes(poster));
  }

  /** A kept poster's words. */
  public Optional<Poster> find(final String id) {
    if (!ID.matcher(id).matches()) return Optional.empty();
    return read(dir.resolve(id).resolve(JSON));
  }

  /** A kept poster's painted picture, without words. */
  public Optional<byte[]> art(final String id) {
    return file(id, ART);
  }

  /** A kept poster's lettered PNG. */
  public Optional<byte[]> sheet(final String id) {
    return file(id, SHEET);
  }

  /** Every kept poster, newest first. */
  public List<Poster> all() {
    if (!Files.isDirectory(dir)) return List.of();
    try (Stream<Path> folders = Files.list(dir)) {
      return folders
          .map(f -> read(f.resolve(JSON)))
          .flatMap(Optional::stream)
          .sorted(Comparator.comparing(Poster::created).reversed())
          .toList();
    } catch (IOException e) {
      log.warn("PosterStore: can't list {} -- {}", dir, e.toString());
      return List.of();
    }
  }

  /**
   * Removes a poster and its pictures.
   *
   * @return whether there was one
   */
  public boolean delete(final String id) throws IOException {
    if (find(id).isEmpty()) return false;
    final Path folder = dir.resolve(id);
    for (final String name : List.of(JSON, ART, SHEET)) Files.deleteIfExists(folder.resolve(name));
    Files.deleteIfExists(folder);
    return true;
  }

  private Optional<byte[]> file(final String id, final String name) {
    if (find(id).isEmpty()) return Optional.empty();
    try {
      return Optional.of(Files.readAllBytes(dir.resolve(id).resolve(name)));
    } catch (IOException e) {
      log.warn("PosterStore: can't read {} of {} -- {}", name, id, e.toString());
      return Optional.empty();
    }
  }

  private Optional<Poster> read(final Path json) {
    try {
      return Optional.of(mapper.readValue(Files.readAllBytes(json), Poster.class));
    } catch (NoSuchFileException e) {
      return Optional.empty();
    } catch (IOException e) {
      log.warn("PosterStore: can't read {} -- {}", json, e.toString());
      return Optional.empty();
    }
  }
}
