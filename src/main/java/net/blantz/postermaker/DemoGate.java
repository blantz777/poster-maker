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

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.blantz.appcommons.DailyBudget;
import net.blantz.appcommons.DemoMark;
import net.blantz.appcommons.ProofOfWork;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * What a visitor from outside the home network must bring to make a picture ({@link DemoUse}): the
 * demo address, a moment of the browser's work, and a day that still has some left. The home
 * network is asked for none of it.
 */
@Component
public class DemoGate {

  /** Said to a visitor from outside who asks to make something at the plain address. */
  static final String DEMO_ONLY =
      "From outside, pictures are made on the demo page only. Please open Poster Maker from there.";

  /** Said when visitors from outside have started as many as a day allows. */
  static final String TODAY = "That's all the demo makes today. Please come back tomorrow.";

  /** Said when a request from outside doesn't carry the moment of work the page does first. */
  static final String NO_PROOF = "This page wasn't ready. Please reload it and try again.";

  private final DemoUse demo;
  private final DailyBudget budget;
  private final ProofOfWork proof;
  private final BooleanSupplier marked;
  private final Supplier<@Nullable String> answer;

  /**
   * Creates the gate; the day's count is kept in a file beside the makers' folder, so that a
   * restart doesn't hand out the day again.
   *
   * @param demo what the demo address allows
   * @param makersDir where the makers' files are kept
   */
  @Autowired
  public DemoGate(
      final DemoUse demo, @Value("${poster-maker.makers-dir:makers}") final String makersDir) {
    this(
        demo,
        new DailyBudget(
            Path.of(makersDir).resolveSibling("demo-day"),
            demo.perDay(),
            Clock.system(ZoneId.systemDefault())),
        new ProofOfWork(demo.proofBits(), Duration.ofMinutes(10), Clock.systemUTC()),
        DemoMark::current,
        DemoGate::header);
  }

  DemoGate(
      final DemoUse demo,
      final DailyBudget budget,
      final ProofOfWork proof,
      final BooleanSupplier marked,
      final Supplier<@Nullable String> answer) {
    this.demo = demo;
    this.budget = budget;
    this.proof = proof;
    this.marked = marked;
    this.answer = answer;
  }

  /**
   * Whether a visitor from outside may be making anything here and now, asked before anything is
   * counted or used up.
   *
   * @return a sentence for the page if not, else {@code null}
   */
  public @Nullable String refusal() {
    if (!marked.getAsBoolean()) return DEMO_ONLY;
    return budget.left() <= 0 ? TODAY : null;
  }

  /**
   * Whether the current request carries the work a browser does first, and uses that work up.
   *
   * @return a sentence for the page if it doesn't, else {@code null}
   */
  public @Nullable String proved() {
    return proof.spend(answer.get()) ? null : NO_PROOF;
  }

  /**
   * Takes one of the day's.
   *
   * @return a sentence for the page if the day ran out meanwhile, else {@code null}
   */
  public @Nullable String take() {
    return budget.take() ? null : TODAY;
  }

  /**
   * A challenge for the page to answer before it starts a picture.
   *
   * @return the challenge and how many zero bits its answer's hash starts with
   */
  public Map<String, Object> challenge() {
    return Map.of("challenge", proof.challenge(), "bits", proof.bits());
  }

  /**
   * What the page tells a visitor from outside about making things.
   *
   * @return whether this is the demo address, where it is, and how many more are made today
   */
  public Map<String, Object> view() {
    return Map.of("open", marked.getAsBoolean(), "link", demo.link(), "left", budget.left());
  }

  /** The current request's answer to its challenge; none outside a request. */
  static @Nullable String header() {
    return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes web
        ? web.getRequest().getHeader(ProofOfWork.HEADER)
        : null;
  }
}
