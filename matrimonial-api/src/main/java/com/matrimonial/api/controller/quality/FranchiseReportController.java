package com.matrimonial.api.controller.quality;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.engagement.FunnelReportResponse;
import com.matrimonial.api.service.identity.CallerTenant;
import com.matrimonial.api.service.quality.FunnelReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Reports for a franchise person (their franchises) or HQ (the whole organization). Which privilege allows each call is in the gateway's catalogue. */
@RestController
@RequestMapping(ApiPaths.BASE + "/agent/franchise/reports")
@RequiredArgsConstructor
public class FranchiseReportController {

    private final FunnelReportService service;

    /** How proposals created in the last {@code days} days progressed. */
    @GetMapping("/funnel")
    public ResponseEntity<FunnelReportResponse> funnel(Authentication authentication, @RequestParam(defaultValue = "90") int days) {
        return ResponseEntity.ok(service.funnel(CallerTenant.of(authentication), days));
    }
}
