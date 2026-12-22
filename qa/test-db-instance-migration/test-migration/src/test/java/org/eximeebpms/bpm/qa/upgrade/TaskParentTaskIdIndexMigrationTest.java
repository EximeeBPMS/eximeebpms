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
package org.eximeebpms.bpm.qa.upgrade;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import javax.sql.DataSource;
import org.eximeebpms.bpm.engine.test.ProcessEngineRule;
import org.junit.Rule;
import org.junit.Test;

/**
 * The 1.4.3-to-1.4.4 patch adds the index a freshly created schema has on ACT_RU_TASK.PARENT_TASK_ID_: completing or
 * deleting a task looks up its subtasks by it. SQL Server has had it since 7.21 and must still have it.
 */
public class TaskParentTaskIdIndexMigrationTest {

  @Rule
  public ProcessEngineRule rule = new ProcessEngineRule("eximeebpms.cfg.xml");

  @Test
  public void shouldIndexTheParentTaskId() throws Exception {
    assertThat(indexesOf("ACT_RU_TASK")).contains("ACT_IDX_TASK_PARENT_TASK_ID");
  }

  /**
   * Index names of the table, upper-cased: unquoted identifiers are folded to uppercase by
   * H2/Oracle/DB2 but to lowercase by PostgreSQL/MySQL, so both spellings of the table are asked.
   */
  private Set<String> indexesOf(String table) throws Exception {
    DataSource ds = rule.getProcessEngine().getProcessEngineConfiguration().getDataSource();
    Set<String> indexes = new HashSet<>();
    try (Connection conn = ds.getConnection()) {
      DatabaseMetaData meta = conn.getMetaData();
      for (String name : new String[] {table, table.toLowerCase(Locale.ROOT)}) {
        try (ResultSet rs = meta.getIndexInfo(null, null, name, false, false)) {
          while (rs.next()) {
            String index = rs.getString("INDEX_NAME");
            if (index != null) {
              indexes.add(index.toUpperCase(Locale.ROOT));
            }
          }
        }
      }
    }
    return indexes;
  }
}
