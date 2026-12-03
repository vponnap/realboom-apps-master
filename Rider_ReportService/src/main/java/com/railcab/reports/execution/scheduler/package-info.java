/**
 * Scheduled report trigger evaluation and dispatch.
 *
 * <p>This package owns scheduler-facing trigger logic for report runs. It should
 * determine when scheduled work is due and pass execution requests to the proper
 * scheduled or queue components.
 *
 * <p>Keep report rendering, delivery, and manual execution request handling in
 * their feature packages.
 */
package com.railcab.reports.execution.scheduler;
