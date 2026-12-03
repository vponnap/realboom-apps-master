/**
 * This service owns no JPA entities, repositories, or Flyway migrations of its own — the only
 * persistent state it deals with is Flowable's own ACT_* schema, managed entirely by the engine
 * itself (flowable.database-schema-update=true) and accessed exclusively through Flowable's own
 * engine service APIs (RuntimeService, TaskService, HistoryService, RepositoryService — see
 * com.rider.workflowservice.service.WorkflowService). This package holds the one piece of
 * custom Flowable wiring this service adds on top of that: the completion callback listener.
 */
package com.rider.workflowservice.flowable;
