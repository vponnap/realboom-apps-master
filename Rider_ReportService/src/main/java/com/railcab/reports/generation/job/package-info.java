/**
 * Report job command and query use cases such as enqueue, status, cancel, and
 * requeue.
 *
 * <p>This package owns the application boundary for report job state. Command
 * services mutate job records, while query services read job status and history.
 *
 * <p>Keep execution pipeline behavior, file generation, and provider delivery in
 * their own packages. Job services should manage job records and expose a clear
 * persistence-facing API.
 */
package com.railcab.reports.generation.job;
