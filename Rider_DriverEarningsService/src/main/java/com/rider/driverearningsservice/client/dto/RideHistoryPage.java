package com.rider.driverearningsservice.client.dto;

import java.util.List;

/**
 * Mirrors the subset of Spring Data's Page JSON shape this service reads — just
 * {@code content}; pagination metadata (totalElements/totalPages/etc) is unused since this
 * service requests one large-enough page (see RideServiceClient) rather than paging through
 * a driver's full ride history.
 */
public record RideHistoryPage(List<RideSummary> content) {
}
