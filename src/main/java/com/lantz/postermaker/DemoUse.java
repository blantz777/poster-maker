package com.lantz.postermaker;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The {@code poster-maker.demo.*} settings. Poster Maker is open to the outside for demonstrations:
 * a visitor from outside makes a picture only through the demo address (the reverse proxy marks
 * those requests, {@link com.lantz.appcommons.DemoMark}), only so many a day are made that way, and
 * each costs the browser a moment of work so that a script can't make them as fast as it can ask.
 *
 * @param perDay how many pictures all visitors from outside start in a day; 0 closes making from
 *     outside
 * @param proofBits how much work a browser does before a picture from outside is started: the zero
 *     bits its answer's hash starts with (each one more doubles the work); 0 asks for none
 * @param link where the plain address sends a visitor who wants to make something, from the page
 */
@ConfigurationProperties(prefix = "poster-maker.demo")
public record DemoUse(
    @DefaultValue("40") int perDay,
    @DefaultValue("18") int proofBits,
    @DefaultValue("../demo/posters/") String link) {}
