package com.rider.admin.analytics.controller;

import com.rider.admin.analytics.service.AnalyticsService;
import com.rider.admin.shared.dto.ResponseObject;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Clock;
import java.time.temporal.ChronoUnit;

@RestController
@RequestMapping("/api/v1/admin/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analyticsService;
    private final Clock legacyClock;

    @GetMapping("/summary")
    public ResponseEntity<ResponseObject> summary() {
        return ResponseEntity.ok(ResponseObject.success(analyticsService.getSummary()));
    }

    @GetMapping("/rides")
    public ResponseEntity<ResponseObject> rides(
            @RequestParam(required = false) String from_date,
            @RequestParam(required = false) String to_date) {
        return ResponseEntity.ok(ResponseObject.success(
                analyticsService.getRideAnalytics(parseFrom(from_date), parseTo(to_date))));
    }

    @GetMapping("/drivers")
    public ResponseEntity<ResponseObject> drivers() {
        return ResponseEntity.ok(ResponseObject.success(analyticsService.getDriverAnalytics()));
    }

    @GetMapping("/revenue")
    public ResponseEntity<ResponseObject> revenue(
            @RequestParam(required = false) String from_date,
            @RequestParam(required = false) String to_date) {
        return ResponseEntity.ok(ResponseObject.success(
                analyticsService.getRevenueAnalytics(parseFrom(from_date), parseTo(to_date))));
    }

    @GetMapping("/vendors")
    public ResponseEntity<ResponseObject> vendors() {
        return ResponseEntity.ok(ResponseObject.success(analyticsService.getVendorAnalytics()));
    }

    @GetMapping("/zones")
    public ResponseEntity<ResponseObject> zones() {
        return ResponseEntity.ok(ResponseObject.success(analyticsService.getZoneAnalytics()));
    }

    @GetMapping("/customers")
    public ResponseEntity<ResponseObject> customers() {
        return ResponseEntity.ok(ResponseObject.success(analyticsService.getCustomerAnalytics()));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
            @RequestParam(defaultValue = "summary") String tab,
            @RequestParam(required = false) String from_date,
            @RequestParam(required = false) String to_date) {
        String csv = analyticsService.exportCsv(tab, parseFrom(from_date), parseTo(to_date));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=analytics-" + tab + ".csv")
                .contentType(MediaType.TEXT_PLAIN)
                .body(csv.getBytes());
    }

    private Instant parseFrom(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) {
            return Instant.now().minus(30, ChronoUnit.DAYS);
        }
        try {
            return LocalDate.parse(dateStr).atStartOfDay(legacyClock.getZone()).toInstant();
        } catch (Exception e) {
            return Instant.now().minus(30, ChronoUnit.DAYS);
        }
    }

    private Instant parseTo(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) {
            return Instant.now();
        }
        try {
            return LocalDate.parse(dateStr).atTime(LocalTime.MAX).atZone(legacyClock.getZone()).toInstant();
        } catch (Exception e) {
            return Instant.now();
        }
    }
}
