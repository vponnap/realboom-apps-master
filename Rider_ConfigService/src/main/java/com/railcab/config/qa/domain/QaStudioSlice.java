package com.railcab.config.qa.domain;

import java.util.List;

/**
 * One page of studio cases and how many match in all.
 *
 * @param items         the page
 * @param totalElements every match
 */
public record QaStudioSlice(List<QaStudioCase> items, long totalElements) {
}
