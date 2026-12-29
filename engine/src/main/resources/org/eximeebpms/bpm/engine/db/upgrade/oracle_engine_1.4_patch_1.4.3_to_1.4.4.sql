insert into ACT_GE_SCHEMA_LOG
values ('1504', CURRENT_TIMESTAMP, '1.4.4');

-- tasks: completing or deleting a task looks up its subtasks by PARENT_TASK_ID_ instead of scanning the table --
create index ACT_IDX_TASK_PARENT_TASK_ID on ACT_RU_TASK(PARENT_TASK_ID_);
