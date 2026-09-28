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
package org.eximeebpms.bpm.engine.impl.cfg;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;

import org.eximeebpms.bpm.engine.ProcessEngine;
import org.eximeebpms.bpm.engine.ProcessEngineConfiguration;
import org.eximeebpms.bpm.container.impl.metadata.PropertyHelper;
import org.eximeebpms.bpm.engine.impl.scripting.security.ScriptSecurityAware;
import org.junit.After;
import org.junit.Test;

/**
 * `enableBeansInQueryExpressions` has to survive the route a distribution actually
 * configures it by. On Spring Boot that route is covered end to end in `engine-spring`;
 * here it is the shared-engine one, where `bpm-platform.xml` on Tomcat and the WildFly
 * subsystem both funnel through `PropertyHelper.applyProperties`, which resolves a
 * camelCase name to a setter and converts the string to a boolean - and which runs before
 * the engine is built, so before the flag is read.
 */
public class ProcessEngineConfigurationQueryExpressionBeansTest {

  protected ProcessEngine engine;

  @After
  public void closeEngine() {
    if (engine != null) {
      engine.close();
      engine = null;
    }
  }

  @Test
  public void shouldShareOneExpressionManagerByDefault() {
    ProcessEngineConfigurationImpl configuration = inMemConfiguration();

    engine = configuration.buildProcessEngine();

    assertThat(configuration.isEnableBeansInQueryExpressions()).isTrue();
    assertThat(configuration.getQueryExpressionManager()).isSameAs(configuration.getExpressionManager());
  }

  @Test
  public void shouldSeparateTheQueryManagerWhenBeansAreDisabled() {
    ProcessEngineConfigurationImpl configuration = inMemConfiguration();
    configuration.setEnableBeansInQueryExpressions(false);

    engine = configuration.buildProcessEngine();

    assertThat(configuration.getQueryExpressionManager()).isNotSameAs(configuration.getExpressionManager());
  }

  /**
   * The name and the string-to-boolean conversion are what a platform descriptor depends
   * on, and a mismatch there fails silently: the property is simply never applied.
   */
  @Test
  public void shouldAcceptThePropertyAsAPlatformDescriptorSpellsIt() {
    ProcessEngineConfigurationImpl configuration = inMemConfiguration();
    Map<String, String> asWrittenInBpmPlatformXml = new HashMap<>();
    asWrittenInBpmPlatformXml.put("enableBeansInQueryExpressions", "false");

    PropertyHelper.applyProperties(configuration, asWrittenInBpmPlatformXml);

    assertThat(configuration.isEnableBeansInQueryExpressions()).isFalse();

    engine = configuration.buildProcessEngine();

    assertThat(configuration.getQueryExpressionManager()).isNotSameAs(configuration.getExpressionManager());
  }

  /**
   * The restricted manager loses beans, not Script Guard - otherwise enabling this would
   * trade one protection for another.
   */
  @Test
  public void shouldKeepScriptGuardOnTheRestrictedManager() {
    ProcessEngineConfigurationImpl configuration = inMemConfiguration();
    configuration.setEnableBeansInQueryExpressions(false);

    engine = configuration.buildProcessEngine();

    assertThat(configuration.getQueryExpressionManager()).isInstanceOf(ScriptSecurityAware.class);
  }

  protected ProcessEngineConfigurationImpl inMemConfiguration() {
    ProcessEngineConfigurationImpl configuration =
        (ProcessEngineConfigurationImpl) ProcessEngineConfiguration.createStandaloneInMemProcessEngineConfiguration();
    configuration.setProcessEngineName(getClass().getSimpleName());
    configuration.setJdbcUrl("jdbc:h2:mem:" + getClass().getSimpleName() + ";DB_CLOSE_DELAY=1000");
    configuration.setEnforceHistoryTimeToLive(false);
    return configuration;
  }
}
