/**
 * Format-specific report writers for CSV, XLSX, PDF, and future output formats.
 *
 * <p>This package owns the plugin-style boundary for converting prepared report
 * data into a concrete file format. New output formats should be added here by
 * implementing the common writer strategy contract.
 *
 * <p>Keep orchestration, validation, storage upload, and delivery logic outside
 * this package. The classes here should focus only on format rules and rendering
 * details.
 */
package com.railcab.reports.generation.reportformats;
