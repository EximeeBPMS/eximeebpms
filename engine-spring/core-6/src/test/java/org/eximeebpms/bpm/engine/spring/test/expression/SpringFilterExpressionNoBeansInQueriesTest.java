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
 * `enableBeansInQueryExpressions=false` narrows query expressions to what they actually
 * need. The engine-wide `beans` property cannot express this: one list governs delegates
 * and filters alike, so a bean a service task needs is reachable from a filter too.
 *
 * <p>The context here leaves the application context fully exposed - no `beans` property -
 * so what these tests isolate is the new flag rather than the old one. The point of the
 * flag is that it costs nothing a filter legitimately uses: built-in functions come from
 * the function mapper, which is untouched.
 */
@ContextConfiguration("classpath:org/eximeebpms/bpm/engine/spring/test/expression/expressionNoBeansInQueries-context.xml")
public class SpringFilterExpressionNoBeansInQueriesTest extends AbstractSpringFilterExpressionBeansTest {

  public void testBeansAreNotReachableFromAStoredFilter() {
    try {
      countTasksMatching("${bean2.sentence}");
      fail("expected the filter to fail: query expressions must not resolve beans");
    } catch (ProcessEngineException e) {
      assertTextPresent("Unable to resolve expression '${bean2.sentence}'", e.getMessage());
    }
  }

  public void testBuiltInFunctionsStillWork() {
    // ${dateTime()} comes from the function mapper, not from the bean resolvers, so the
    // restriction must leave it alone - otherwise it would break every real filter
    assertEquals(1L, countTasksCreatedBefore("${dateTime().plusDays(1)}"));
  }
}
