package com.rider.pricingservice.controller;

import com.rider.pricingservice.dto.FareConfigResponse;
import com.rider.pricingservice.dto.InternalFareConfigRequest;
import com.rider.pricingservice.service.FareConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Service-to-service fare-config endpoints for Rider_AdminAPI (the admin panel backend),
 * which no longer keeps its own fare_configs copy. Authenticated by the shared
 * X-Rider-Service-Token header (see ServiceTokenAuthFilter), NOT by a user JWT. Every endpoint takes an optional
 * {@code cityCode}: the active card of that city (falling back to the default card), the city's history, and a new
 * card for that city (in the body) that replaces only that city's active card.
 *
 * Success responses are raw JSON (no ResponseObject envelope). Errors (400/404/500) still go
 * through GlobalExceptionHandler and use the {status,object,errorMsg} envelope.
 */
@RestController
@RequestMapping("/api/v1/internal/admin/fare-configs")
@RequiredArgsConstructor
public class InternalAdminFareConfigController {

    private final FareConfigService fareConfigService;

    @GetMapping("/active")
    public FareConfigResponse active(@RequestParam(required = false) String cityCode) {
        return fareConfigService.getActive(cityCode);
    }

    @GetMapping
    public List<FareConfigResponse> history(@RequestParam(required = false) String cityCode) {
        return fareConfigService.list(cityCode);
    }

    @PostMapping
    public FareConfigResponse create(@RequestBody InternalFareConfigRequest request) {
        return fareConfigService.createActiveForAdmin(request);
    }
}
