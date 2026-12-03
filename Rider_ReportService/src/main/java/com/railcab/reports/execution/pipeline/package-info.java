/**
 * End-to-end report execution pipeline and concurrency controls.
 *
 * <p>This package runs the shared execution flow once a manual or scheduled
 * request is ready. It coordinates generation, delivery, status updates, and
 * limiter checks at the pipeline level.
 *
 * <p>Keep queue transport, retry scheduling, and concrete provider integrations
 * in their dedicated execution, storage, delivery, or notification packages.
 */
package com.railcab.reports.execution.pipeline;
