package com.railcab.config.coverage.application;

import java.util.List;

import com.railcab.config.coverage.domain.CoverageRunSummary;

/**
 * One page of run summaries.
 *
 * @param items         the summaries on this page
 * @param totalElements all stored runs
 * @param page          zero-based page index served
 * @param size          page size served (after the cap)
 */
public record CoveragePage(List<CoverageRunSummary> items, long totalElements, int page, int size) {
}
