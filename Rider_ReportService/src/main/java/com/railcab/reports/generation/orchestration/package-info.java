/**
 * Top-level report generation orchestration and delegation.
 *
 * <p>This package coordinates the major generation steps: configuration lookup,
 * data preparation, file writing, artifact staging, and downstream execution
 * handoff. It should express flow, not provider-specific details.
 *
 * <p>Keep CSV/XLSX/PDF rendering in {@code generation.format}, file writing in
 * {@code generation.writer}, and delivery/provider code in the delivery,
 * storage, or notification packages.
 */
package com.railcab.reports.generation.orchestration;
