/**
 * Report data read and row-count use cases.
 *
 * <p>This package retrieves the rows and datasets used during generation. It is
 * responsible for data access and shaping data into the structure expected by the
 * report writers.
 *
 * <p>Keep output-format rendering and external delivery out of this package so
 * data preparation remains reusable for preview, manual, and scheduled flows.
 */
package com.railcab.reports.generation.data;
