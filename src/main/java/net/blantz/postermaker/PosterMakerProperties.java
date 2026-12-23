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

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Poster Maker's settings ({@code poster-maker.*}).
 *
 * @param artUrl the router's picture endpoint
 * @param artTimeoutSeconds how long one picture may take, waiting in the router's line included
 * @param width the painted picture's width in pixels
 * @param height the painted picture's height in pixels
 * @param postersDir where finished posters are kept
 * @param maxPosters how many posters are kept, for everyone together, before a new one is refused
 * @param maxWaiting how many posters may wait to be painted at once
 * @param maxWaitingPerMaker how many of them may be one maker's (the owner is not held to it)
 * @param maxPerAddressPerHour how many posters one outside address may start in an hour, whatever
 *     keys it sends (the owner is not held to it)
 * @param maxPhotoBytes the largest photo taken
 * @param maxPhotoPixels the most pixels (width times height) a photo may declare; read from its
 *     header before anything is decoded
 */
@ConfigurationProperties(prefix = "poster-maker")
public record PosterMakerProperties(
    @DefaultValue("http://localhost:8080/v1/images/art") String artUrl,
    @DefaultValue("900") long artTimeoutSeconds,
    @DefaultValue("1024") int width,
    @DefaultValue("1504") int height,
    @DefaultValue("posters") String postersDir,
    @DefaultValue("200") int maxPosters,
    @DefaultValue("10") int maxWaiting,
    @DefaultValue("2") int maxWaitingPerMaker,
    @DefaultValue("12") int maxPerAddressPerHour,
    @DefaultValue("10485760") int maxPhotoBytes,
    @DefaultValue("50000000") long maxPhotoPixels) {}
