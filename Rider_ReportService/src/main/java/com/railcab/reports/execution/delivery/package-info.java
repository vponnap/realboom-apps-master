/**
 * Execution-level delivery coordination for completed report artifacts.
 *
 * <p>This package connects a completed execution to the delivery use cases that
 * send, stage, or expose the generated artifact.
 *
 * <p>Keep report file rendering and provider clients outside this package. The
 * classes here should decide delivery flow during execution and delegate the
 * actual transport.
 */
package com.railcab.reports.execution.delivery;
