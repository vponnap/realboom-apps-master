/**
 * Scheduled and queued report execution use cases.
 *
 * <p>This package contains the entry points that execute reports from configured
 * schedules. It should prepare scheduled execution context and delegate common
 * work to the shared generation and execution packages.
 *
 * <p>Keep manual-request handling and scheduler infrastructure separate so
 * scheduled report behavior remains clear and testable.
 */
package com.railcab.reports.generation.scheduled;
