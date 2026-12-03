package com.railcab.config.qa.domain;

import java.util.List;

/**
 * One page of endpoints and how many match in all.
 *
 * @param items         the page
 * @param totalElements every match
 */
public record QaEndpointSlice(List<QaEndpoint> items, long totalElements) {
}
