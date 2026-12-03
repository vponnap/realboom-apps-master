/**
 * Report metadata lifecycle persistence and status updates.
 *
 * <p>This package owns metadata required around report generation, such as
 * column details, labels, template metadata, lifecycle persistence, and status
 * values used by writers or execution flows.
 *
 * <p>Keep execution state, queue handling, and provider delivery out of this
 * package. Metadata services should describe and update report metadata, not run
 * the full report.
 */
package com.railcab.reports.generation.metadata;
