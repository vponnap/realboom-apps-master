package com.rider.pricingservice.controller;

import com.rider.pricingservice.dto.FareConfigRequest;
import com.rider.pricingservice.dto.FareConfigResponse;
import com.rider.pricingservice.dto.ResponseObject;
import com.rider.pricingservice.service.FareConfigService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin endpoints for managing fare configs — the DB-backed rate cards that keep
 * FareCalculationService free of hard-coded, city-specific numbers (per HLD principle).
 * Fine-grained role-based authorization (e.g. requiring an ADMIN role rather than just
 * any valid bearer token) is left for a later iteration — see README.
 */
@RestController
@RequestMapping("/api/v1/pricing/fare-configs")
@RequiredArgsConstructor
public class FareConfigController {

    private final FareConfigService fareConfigService;

    @GetMapping
    public ResponseEntity<ResponseObject> list(@RequestParam(required = false) String cityCode) {
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(fareConfigService.list(cityCode)).build());
    }

    @PostMapping
    public ResponseEntity<ResponseObject> create(@Valid @RequestBody FareConfigRequest request) {
        FareConfigResponse response = fareConfigService.create(request);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(response).build());
    }

    @PutMapping("/{id}/activate")
    public ResponseEntity<ResponseObject> activate(@PathVariable String id) {
        FareConfigResponse response = fareConfigService.activate(id);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(response).build());
    }
}
