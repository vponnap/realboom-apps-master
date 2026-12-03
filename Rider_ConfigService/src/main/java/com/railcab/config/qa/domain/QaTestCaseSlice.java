package com.railcab.config.qa.domain;

import java.util.List;

/**
 * One page of test cases and how many match in all.
 *
 * @param items         the page
 * @param totalElements every match
 */
public record QaTestCaseSlice(List<QaTestCase> items, long totalElements) {
}
