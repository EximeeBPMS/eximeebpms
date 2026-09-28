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
package org.eximeebpms.bpm.spring.boot.starter.configuration.impl;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.eximeebpms.bpm.engine.spring.SpringProcessEngineConfiguration;
import org.eximeebpms.bpm.spring.boot.starter.property.EximeeBpmsBpmProperties;
import org.junit.Before;
import org.junit.Test;

/**
 * Spring Boot is the one distribution where restricting query expressions actually has
 * something to restrict: its expression manager resolves beans by name against the whole
 * application context, whereas on a shared engine the process application delegates that
 * would be reachable are inert on the filter path.
 *
 * <p>It is also the distribution whose binding differs most from the others. Tomcat,
 * WildFly, the WildFly subsystem, Quarkus and Run all reach the configuration through the
 * engine's own {@code PropertyHelper}; the starter instead binds through Spring Boot's
 * {@code Binder} against the bean's accessors, which is a different mechanism with
 * different rules - relaxed names, and its own idea of what is bindable.
 *
 * <p>So the property being read correctly by {@code PropertyHelper}, which
 * {@code ProcessEngineConfigurationQueryExpressionBeansTest} pins, says nothing about it
 * being reachable here. That is what these tests are for.
 */
public class QueryExpressionBeansPropertyBindingTest {

  private SpringProcessEngineConfiguration processEngineConfiguration;
  private GenericPropertiesConfiguration genericPropertiesConfiguration;
  private EximeeBpmsBpmProperties eximeeBpmsBpmProperties;

  @Before
  public void init() {
    processEngineConfiguration = new SpringProcessEngineConfiguration();
    genericPropertiesConfiguration = new GenericPropertiesConfiguration();
    eximeeBpmsBpmProperties = new EximeeBpmsBpmProperties();
    genericPropertiesConfiguration.eximeeBpmsBpmProperties = eximeeBpmsBpmProperties;
  }

  @Test
  public void bindsFromTheKebabCaseNameUsedInYaml() {
    bind("enable-beans-in-query-expressions", false);

    assertFalse(processEngineConfiguration.isEnableBeansInQueryExpressions());
  }

  @Test
  public void bindsFromTheCamelCaseNameUsedEverywhereElse() {
    // the name bpm-platform.xml and the engine's own PropertyHelper use, which someone
    // moving a configuration to Spring Boot will copy across unchanged
    bind("enableBeansInQueryExpressions", false);

    assertFalse(processEngineConfiguration.isEnableBeansInQueryExpressions());
  }

  @Test
  public void bindsWhenTheValueArrivesAsAString() {
    // how it arrives from application.properties, an environment variable or a ConfigMap,
    // as opposed to a YAML boolean
    bind("enable-beans-in-query-expressions", "false");

    assertFalse(processEngineConfiguration.isEnableBeansInQueryExpressions());
  }

  @Test
  public void bindsBackToTrue() {
    processEngineConfiguration.setEnableBeansInQueryExpressions(false);

    bind("enable-beans-in-query-expressions", true);

    assertTrue(processEngineConfiguration.isEnableBeansInQueryExpressions());
  }

  @Test
  public void leavesBeansAvailableWhenNothingIsConfigured() {
    // the restriction is opt-in: an existing filter expression that calls a bean has to
    // keep working across an upgrade that carries no configuration change
    genericPropertiesConfiguration.preInit(processEngineConfiguration);

    assertTrue(processEngineConfiguration.isEnableBeansInQueryExpressions());
  }

  private void bind(String name, Object value) {
    eximeeBpmsBpmProperties.getGenericProperties().getProperties().put(name, value);
    genericPropertiesConfiguration.preInit(processEngineConfiguration);
  }
}
