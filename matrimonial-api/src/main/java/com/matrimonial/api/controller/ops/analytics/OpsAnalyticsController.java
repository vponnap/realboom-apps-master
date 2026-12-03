package com.matrimonial.api.controller.ops.analytics;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.AnalyticsDemographicsResponse;
import com.matrimonial.api.dto.AnalyticsFunnelResponse;
import com.matrimonial.api.dto.AnalyticsOpsPerformanceResponse;
import com.matrimonial.api.dto.AnalyticsRevenueResponse;
import com.matrimonial.api.dto.AnalyticsSummaryResponse;
import com.matrimonial.api.dto.AnalyticsTimeSeriesResponse;
import com.matrimonial.api.service.ops.AnalyticsRangeService;
import com.matrimonial.api.service.ops.AnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping(ApiPaths.BASE + "/ops/analytics")
@RequiredArgsConstructor
public class OpsAnalyticsController {

    private final AnalyticsService analyticsService;
    private final AnalyticsRangeService analyticsRangeService;

    /** Current totals, no time dimension - the dashboard's tiles. */
    @GetMapping("/summary")
    public ResponseEntity<AnalyticsSummaryResponse> summary() {
        return ResponseEntity.ok(analyticsService.getSummary());
    }

    /**
     * Bucketed trends for every headline metric in one call: one round trip fills a whole tab of
     * charts, and every series shares the same x-axis so the client never has to align them.
     * `from`/`to` are ISO-8601 instants and both default (last 30 days); `interval` is
     * DAY (default), WEEK or MONTH.
     */
    @GetMapping("/timeseries")
    public ResponseEntity<AnalyticsTimeSeriesResponse> timeSeries(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) String interval) {
        return ResponseEntity.ok(analyticsRangeService.timeSeries(from, to, interval));
    }

    /** Sign-up cohort followed forwards through the journey, with drop-off at each step. */
    @GetMapping("/funnel")
    public ResponseEntity<AnalyticsFunnelResponse> funnel(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return ResponseEntity.ok(analyticsRangeService.funnel(from, to));
    }

    /** Decisions per ops user, plus what is still waiting and how long decisions are taking. */
    @GetMapping("/ops-performance")
    public ResponseEntity<AnalyticsOpsPerformanceResponse> opsPerformance(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return ResponseEntity.ok(analyticsRangeService.opsPerformance(from, to));
    }

    /** Revenue with its shape: gross, refunds and net, split by gateway and by product. */
    @GetMapping("/revenue")
    public ResponseEntity<AnalyticsRevenueResponse> revenue(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return ResponseEntity.ok(analyticsRangeService.revenue(from, to));
    }

    /**
     * Who is on the platform right now, across the dimensions matching cares about. Takes no
     * range: this is a snapshot of the current member base, not a flow of events over time.
     */
    @GetMapping("/demographics")
    public ResponseEntity<AnalyticsDemographicsResponse> demographics() {
        return ResponseEntity.ok(analyticsRangeService.demographics());
    }
}
