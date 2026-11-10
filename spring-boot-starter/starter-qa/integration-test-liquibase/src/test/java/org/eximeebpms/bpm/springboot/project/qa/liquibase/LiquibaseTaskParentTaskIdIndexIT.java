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
package org.eximeebpms.bpm.springboot.project.qa.liquibase;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;

import liquibase.Scope;
import liquibase.command.CommandScope;
import liquibase.command.core.RollbackCountCommandStep;
import liquibase.command.core.UpdateCommandStep;
import liquibase.command.core.helpers.DatabaseChangelogCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * The changeset {@code 1.4.3-to-1.4.4} of the engine's Liquibase changelog adds the index on
 * {@code ACT_RU_TASK.PARENT_TASK_ID_}, and its rollback takes it and its schema-log row back out (BPMS-1003).
 */
public class LiquibaseTaskParentTaskIdIndexIT {

  protected static final String CHANGELOG = "org/eximeebpms/bpm/engine/db/liquibase/eximeebpms-changelog.xml";
  protected static final String CHANGE_SET = "1.4.3-to-1.4.4";
  protected static final String SCHEMA_LOG_ID = "1504";
  protected static final String INDEX = "ACT_IDX_TASK_PARENT_TASK_ID";

  protected Connection connection;

  @Before
  public void openDatabase() throws SQLException {
    connection = DriverManager.getConnection("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
  }

  @After
  public void closeDatabase() throws SQLException {
    try (Statement statement = connection.createStatement()) {
      statement.execute("shutdown");
    }
    connection.close();
  }

  @Test
  public void shouldAddTheIndexAndTakeItBackOnRollback() throws Exception {
    // given a database updated with the whole changelog
    update();
    assertThat(indexExists()).isTrue();
    assertThat(schemaLogRowExists()).isTrue();
    assertThat(changeSetRan()).isTrue();

    // when the changeset, and any appended after it, is rolled back
    rollbackChangeSet();

    // then
    assertThat(indexExists()).isFalse();
    assertThat(schemaLogRowExists()).isFalse();
    assertThat(changeSetRan()).isFalse();

    // and a second update adds the index again
    update();
    assertThat(indexExists()).isTrue();
    assertThat(schemaLogRowExists()).isTrue();
  }

  protected Database database() throws Exception {
    return DatabaseFactory.getInstance().findCorrectDatabaseImplementation(new JdbcConnection(connection));
  }

  protected void update() throws Exception {
    Database database = database();
    Scope.child(Map.of(Scope.Attr.resourceAccessor.name(), new ClassLoaderResourceAccessor()), () ->
        new CommandScope(UpdateCommandStep.COMMAND_NAME)
            .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
            .addArgumentValue(UpdateCommandStep.CHANGELOG_FILE_ARG, CHANGELOG)
            .execute());
  }

  /**
   * Rolls back the changeset and every one executed after it: a rollback count is taken from the end of the
   * changelog. A later changeset therefore needs a rollback of its own for this test to pass.
   */
  protected void rollbackChangeSet() throws Exception {
    int count = changeSetsFromChangeSet();
    Database database = database();
    Scope.child(Map.of(Scope.Attr.resourceAccessor.name(), new ClassLoaderResourceAccessor()), () ->
        new CommandScope(RollbackCountCommandStep.COMMAND_NAME)
            .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
            .addArgumentValue(DatabaseChangelogCommandStep.CHANGELOG_FILE_ARG, CHANGELOG)
            .addArgumentValue(RollbackCountCommandStep.COUNT_ARG, count)
            .execute());
  }

  protected int changeSetsFromChangeSet() throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(
        "select count(*) from DATABASECHANGELOG where ORDEREXECUTED >= "
            + "(select ORDEREXECUTED from DATABASECHANGELOG where ID = ?)")) {
      statement.setString(1, CHANGE_SET);
      try (ResultSet resultSet = statement.executeQuery()) {
        assertThat(resultSet.next()).isTrue();
        int count = resultSet.getInt(1);
        assertThat(count).isPositive();
        return count;
      }
    }
  }

  protected boolean indexExists() throws SQLException {
    try (ResultSet resultSet = connection.getMetaData().getIndexInfo(null, null, "ACT_RU_TASK", false, false)) {
      while (resultSet.next()) {
        if (INDEX.equals(resultSet.getString("INDEX_NAME"))) {
          return true;
        }
      }
      return false;
    }
  }

  protected boolean schemaLogRowExists() throws SQLException {
    return exists("select 1 from ACT_GE_SCHEMA_LOG where ID_ = ?", SCHEMA_LOG_ID);
  }

  protected boolean changeSetRan() throws SQLException {
    return exists("select 1 from DATABASECHANGELOG where ID = ?", CHANGE_SET);
  }

  protected boolean exists(String query, String parameter) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(query)) {
      statement.setString(1, parameter);
      try (ResultSet resultSet = statement.executeQuery()) {
        return resultSet.next();
      }
    }
  }

}
