/**
 * Runtime execution tracking and correlation state.
 *
 * <p>This package records and publishes execution progress, status transitions,
 * and tracking events that other parts of the system observe.
 *
 * <p>Keep job persistence commands in {@code job} and keep pipeline business
 * flow in {@code execution.pipeline}. Tracking should report state, not own the
 * full execution.
 */
package com.railcab.reports.execution.tracking;
