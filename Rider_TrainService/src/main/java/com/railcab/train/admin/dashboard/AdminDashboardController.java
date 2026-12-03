package com.railcab.train.admin.dashboard;

import com.railcab.train.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin train dashboard. */
@RestController
@RequestMapping("/api/v1/train/admin/dashboard")
@Tag(name = "Admin train dashboard", description = "Today's train booking numbers and trend.")
public class AdminDashboardController {

    private final AdminDashboardUseCase dashboard;

    /** @param dashboard the dashboard use case */
    public AdminDashboardController(AdminDashboardUseCase dashboard) {
        this.dashboard = dashboard;
    }

    /** Metrics, status distribution and recent bookings. */
    @Operation(summary = "Dashboard summary")
    @GetMapping("/summary")
    public ResponseEntity<CommonResponseObject> summary() {
        return ResponseEntity.ok(CommonResponseObject.success(dashboard.summary()));
    }

    /** Booking trend over 7, 30 or 90 days. */
    @Operation(summary = "Dashboard booking trend", description = "period is 7d (default), 30d or 90d.")
    @GetMapping("/chart")
    public ResponseEntity<CommonResponseObject> chart(@RequestParam(required = false) String period) {
        return ResponseEntity.ok(CommonResponseObject.success(dashboard.chart(period)));
    }
}
