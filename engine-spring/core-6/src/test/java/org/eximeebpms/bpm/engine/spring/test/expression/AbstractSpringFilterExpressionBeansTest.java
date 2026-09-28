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

import org.eximeebpms.bpm.engine.filter.Filter;
import org.eximeebpms.bpm.engine.spring.test.SpringProcessEngineTestCase;
import org.eximeebpms.bpm.engine.task.Task;
import org.eximeebpms.bpm.engine.task.TaskQuery;

/**
 * Shared fixture for the two halves of the `beans` question on the task-filter path.
 *
 * <p>A task filter stores its query, expressions included, and the engine evaluates them
 * server-side every time anyone runs that filter. The expression language reaches beans,
 * so what the resolver chain exposes decides what a filter author can call. These tests
 * pin both halves, because the documentation that recommends `beans` is only worth
 * writing if it actually holds.
 *
 * <p>The Spring contexts differ in exactly one thing: whether
 * `SpringProcessEngineConfiguration` sets the `beans` property. `bean1` and `bean2` are
 * both in the application context; only `bean1` is ever listed in `beans`.
 */
public abstract class AbstractSpringFilterExpressionBeansTest extends SpringProcessEngineTestCase {

  /** What {@code SentenceGenerator.getSentence()} returns. */
  protected static final String SENTENCE = "Activiti BPMN 2.0 process engine";

  protected String filterId;
  protected String taskId;

  /** Counts through a filter whose query matches on a date the expression computes. */
  protected long countTasksCreatedBefore(String createdBeforeExpression) {
    return countTasks(taskService.createTaskQuery().taskCreatedBeforeExpression(createdBeforeExpression));
  }

  /** Counts through a filter whose query matches on the assignee the expression yields. */
  protected long countTasksMatching(String assigneeExpression) {
    return countTasks(taskService.createTaskQuery().taskAssigneeExpression(assigneeExpression));
  }

  /**
   * Stores the query in a filter and executes it, which is what makes the expression a
   * *stored* one - evaluated server-side on every execution rather than when it was
   * written. The single task is assigned the sentence the bean returns, so counting 1
   * proves the bean was reached and its value used; counting 0 would also be the outcome
   * of an expression that quietly resolved to nothing.
   */
  private long countTasks(TaskQuery query) {
    if (taskId == null) {
      Task task = taskService.newTask();
      task.setAssignee(SENTENCE);
      taskService.saveTask(task);
      taskId = task.getId();
    }

    Filter filter = filterService.newTaskFilter().setName("beans-exposure").setQuery(query);
    filterService.saveFilter(filter);
    filterId = filter.getId();

    return filterService.count(filterId);
  }

  @Override
  protected void tearDown() throws Exception {
    if (filterId != null) {
      filterService.deleteFilter(filterId);
      filterId = null;
    }
    if (taskId != null) {
      taskService.deleteTask(taskId, true);
      taskId = null;
    }
    super.tearDown();
  }
}
