package com.railcab.reports.dashboard.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dashboard.service.DashboardService;
import com.railcab.reports.dashboard.model.DashboardWidgetConfig;

@RestController
@RequestMapping(ReportsConstants.API_DASHBOARD)
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @PostMapping(ReportsConstants.PATH_DASHBOARD_RENDER)
    public ResponseEntity<?> render(
            @RequestBody DashboardWidgetConfig widget) {

        return ResponseEntity.ok(
            dashboardService.render(widget)
        );
    }
}
