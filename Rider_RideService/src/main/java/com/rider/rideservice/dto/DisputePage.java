package com.rider.rideservice.dto;

import java.util.List;

/** One page of the ops dispute queue (same shape as the admin ride list). */
public record DisputePage(List<RideResponse> content, long totalElements, int totalPages, int currentPage, int pageSize) {}
