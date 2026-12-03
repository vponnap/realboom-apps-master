/**
 * Queued report dispatch, polling, and locking.
 *
 * <p>This package owns asynchronous execution boundaries: dispatching jobs,
 * consuming queued jobs, and protecting work with locks.
 *
 * <p>Keep the business execution flow in {@code execution.pipeline}. Queue
 * classes should decide when work runs, then hand off to the pipeline.
 */
package com.railcab.reports.execution.queue;
