package com.rider.customerservice.admin.controller;

import com.rider.customerservice.admin.AdminCustomerConstants;
import com.rider.customerservice.admin.service.AdminCustomerService;
import com.rider.customerservice.rating.dto.DriverRatingSummaryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Batch driver-rating summaries for Rider_AdminAPI (service-token secured, see SecurityConfig). */
@RestController
@RequestMapping(AdminCustomerConstants.INTERNAL_ADMIN_RATINGS_PATH)
@RequiredArgsConstructor
public class InternalAdminRatingController {

    private final AdminCustomerService adminCustomerService;

    /** driverIds = comma-separated; response keeps request order (deduplicated); unrated drivers get 0/0. */
    @GetMapping("/drivers")
    public List<DriverRatingSummaryResponse> driverRatings(@RequestParam(required = false) String driverIds) {
        return adminCustomerService.driverRatingSummaries(driverIds);
    }
}
