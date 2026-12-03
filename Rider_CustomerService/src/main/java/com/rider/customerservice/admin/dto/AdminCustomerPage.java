package com.rider.customerservice.admin.dto;

import java.util.List;

/** Same page shape as Rider_RideService's InternalAdminRideController.AdminRidePage. */
public record AdminCustomerPage(List<AdminCustomerResponse> content, long totalElements, int totalPages,
                                int currentPage, int pageSize) {
}
