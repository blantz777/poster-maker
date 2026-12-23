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

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import net.blantz.appcommons.DailyBudget;
import net.blantz.appcommons.DemoMark;
import net.blantz.appcommons.ProofOfWork;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

class DemoGateTest {

  private final AtomicReference<String> answer = new AtomicReference<>();

  private DemoGate gate(final DailyBudget budget, final boolean marked) {
    return new DemoGate(
        new DemoUse(2, 4, "../demo/posters/"),
        budget,
        new ProofOfWork(4, Duration.ofMinutes(10), Clock.systemUTC()),
        () -> marked,
        answer::get);
  }

  @AfterEach
  void noRequest() {
    RequestContextHolder.resetRequestAttributes();
  }

  @Test
  void itIsOpenOnTheDemoAddressWhileTheDayHasSomeLeft() {
    final DailyBudget budget = new DailyBudget(null, 2, Clock.systemUTC());
    assertThat(gate(budget, false).refusal()).isEqualTo(DemoGate.DEMO_ONLY);
    final DemoGate gate = gate(budget, true);
    assertThat(gate.view()).isEqualTo(Map.of("open", true, "link", "../demo/posters/", "left", 2));
    assertThat(gate.refusal()).isNull();
    assertThat(gate.take()).isNull();
    assertThat(gate.take()).isNull();
    assertThat(gate.refusal()).isEqualTo(DemoGate.TODAY);
    assertThat(gate.take()).isEqualTo(DemoGate.TODAY);
    assertThat(gate(budget, false).view()).containsEntry("open", false).containsEntry("left", 0);
  }

  @Test
  void theBrowsersWorkIsGoodOnce() throws Exception {
    final DemoGate gate = gate(new DailyBudget(null, 2, Clock.systemUTC()), true);
    assertThat(gate.challenge()).containsOnlyKeys("challenge", "bits").containsEntry("bits", 4);
    final String challenge = (String) gate.challenge().get("challenge");
    assertThat(gate.proved()).isEqualTo(DemoGate.NO_PROOF);
    for (int n = 0; answer.get() == null; n++) {
      final byte[] hash =
          MessageDigest.getInstance("SHA-256")
              .digest((challenge + ":" + n).getBytes(StandardCharsets.UTF_8));
      if ((hash[0] & 0xF0) == 0) answer.set(challenge + ":" + n);
    }
    assertThat(gate.proved()).isNull();
    assertThat(gate.proved()).isEqualTo(DemoGate.NO_PROOF);
  }

  @Test
  void theGateSpringMakesReadsTheRequestAndKeepsTheDaysCount(@TempDir final Path dir)
      throws Exception {
    final DemoGate real =
        new DemoGate(new DemoUse(3, 4, "../demo/posters/"), dir.resolve("makers").toString());
    // Outside a request there is no mark and no answer.
    assertThat(DemoGate.header()).isNull();
    assertThat(real.refusal()).isEqualTo(DemoGate.DEMO_ONLY);
    assertThat(real.proved()).isEqualTo(DemoGate.NO_PROOF);
    final MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader(DemoMark.HEADER, "1");
    request.addHeader(ProofOfWork.HEADER, "an-answer");
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    assertThat(DemoGate.header()).isEqualTo("an-answer");
    assertThat(real.refusal()).isNull();
    assertThat(real.take()).isNull();
    assertThat(Files.readString(dir.resolve("demo-day"))).endsWith(" 1");
  }
}
