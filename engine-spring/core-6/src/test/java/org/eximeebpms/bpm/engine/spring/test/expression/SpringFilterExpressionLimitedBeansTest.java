/*
 * Copyright EximeeBPMS contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.eximeebpms.bpm.engine.spring.test.expression;

import org.eximeebpms.bpm.engine.ProcessEngineException;
import org.springframework.test.context.ContextConfiguration;

/**
 * The other half: with `beans` set, {@code SpringExpressionManager} swaps
 * {@code ApplicationContextElResolver} for {@code ReadOnlyMapELResolver} over that map
 * ("Only expose limited set of beans in expressions"). The manual recommends setting it,
 * so this pins that the recommendation holds on the filter path - and that it
 * discriminates rather than simply breaking every expression.
 */
@ContextConfiguration("classpath:org/eximeebpms/bpm/engine/spring/test/expression/expressionLimitedBeans-context.xml")
public class SpringFilterExpressionLimitedBeansTest extends AbstractSpringFilterExpressionBeansTest {

  public void testBeanOutsideTheAllowlistIsNotReachableFromAStoredFilter() {
    try {
      countTasksMatching("${bean2.sentence}");
      fail("expected the filter to fail: bean2 is not exposed through 'beans'");
    } catch (ProcessEngineException e) {
      // AbstractQuery wraps whatever the expression threw, so the message that says why
      // is on the cause, not on the exception the caller sees
      assertTextPresent("Unable to resolve expression '${bean2.sentence}'", e.getMessage());
      assertTextPresent("Unknown property used in expression", rootCauseMessage(e));
    }
  }

  public void testBeanInsideTheAllowlistStillWorks() {
    assertEquals(1L, countTasksMatching("${bean1.sentence}"));
  }

  protected static String rootCauseMessage(Throwable t) {
    StringBuilder messages = new StringBuilder();
    for (Throwable current = t; current != null; current = current.getCause()) {
      messages.append(current.getMessage()).append('\n');
    }
    return messages.toString();
  }
}
