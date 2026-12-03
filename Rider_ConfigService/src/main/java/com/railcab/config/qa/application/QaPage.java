package com.railcab.config.qa.application;

import java.util.List;

import com.railcab.config.qa.domain.QaRunSummary;

/**
 * One page of run summaries.
 *
 * @param items         summaries on this page
 * @param totalElements all runs matching the filter
 * @param page          zero-based page served
 * @param size          page size served (after the cap)
 */
public record QaPage(List<QaRunSummary> items, long totalElements, int page, int size) {
}
