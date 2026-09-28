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

import org.springframework.test.context.ContextConfiguration;

/**
 * Without the `beans` property, {@code SpringExpressionManager} adds
 * {@code ApplicationContextElResolver}, whose own comment in the engine reads "Expose full
 * application-context in expressions" - it answers any name with
 * {@code applicationContext.getBean(key)}. {@code ProcessEngineConfigurationImpl.beans} has
 * no initialiser, so this is the default a Spring Boot deployment gets.
 *
 * <p>This test states the consequence rather than leaving it to be inferred: a stored task
 * filter can call a bean that was never meant to be reachable from a task list.
 */
@ContextConfiguration("classpath:org/eximeebpms/bpm/engine/spring/test/expression/expressionUnlimitedBeans-context.xml")
public class SpringFilterExpressionUnlimitedBeansTest extends AbstractSpringFilterExpressionBeansTest {

  public void testAnyApplicationContextBeanIsReachableFromAStoredFilter() {
    // bean2 is in the application context and is listed in no allowlist anywhere
    assertEquals(1L, countTasksMatching("${bean2.sentence}"));
  }
}
