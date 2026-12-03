package com.rider.admin.dashboard.controller;

import com.rider.admin.analytics.service.AnalyticsService;
import com.rider.admin.dashboard.service.RidesTrendService;
import com.rider.admin.shared.dto.ResponseObject;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final AnalyticsService analyticsService;
    private final RidesTrendService ridesTrendService;

    @GetMapping("/summary")
    public ResponseEntity<ResponseObject> summary() {
        return ResponseEntity.ok(ResponseObject.success(analyticsService.getDashboardSummary()));
    }

    /** Rides requested, completed and cancelled, and the fare of the completed ones, per day (zero-filled, oldest first). */
    @GetMapping("/rides-trend")
    public ResponseEntity<ResponseObject> ridesTrend(@RequestParam(required = false) Integer days) {
        return ResponseEntity.ok(ResponseObject.success(ridesTrendService.trend(days)));
    }
}
