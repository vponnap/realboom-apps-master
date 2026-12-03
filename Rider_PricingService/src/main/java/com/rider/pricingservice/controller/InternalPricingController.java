package com.rider.pricingservice.controller;

import com.rider.pricingservice.dto.FareEstimateRequest;
import com.rider.pricingservice.dto.FareEstimateResponse;
import com.rider.pricingservice.dto.LongPickupFeeRequest;
import com.rider.pricingservice.dto.QuoteVerifyRequest;
import com.rider.pricingservice.dto.QuoteVerifyResponse;
import com.rider.pricingservice.dto.ResponseObject;
import com.rider.pricingservice.service.FareCalculationService;
import com.rider.pricingservice.service.LongPickupFeeService;
import com.rider.pricingservice.service.PricingEstimateService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service pricing API for Rider_RideService, which prices a ride when it is created and has no
 * end-user token to present. Authenticated by the shared service token ({@code X-Rider-Service-Token},
 * see ServiceTokenAuthFilter), never by a user JWT, and not routed through the gateway.
 */
@RestController
@RequestMapping("/api/v1/internal/pricing")
@RequiredArgsConstructor
public class InternalPricingController {

    private final PricingEstimateService pricingEstimateService;
    private final LongPickupFeeService longPickupFeeService;
    private final FareCalculationService fareCalculationService;

    @PostMapping("/estimate")
    public ResponseEntity<ResponseObject> estimate(@Valid @RequestBody FareEstimateRequest request) {
        FareEstimateResponse response = pricingEstimateService.estimateWithPromo(request);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(response).build());
    }

    @PostMapping("/quote/verify")
    public ResponseEntity<ResponseObject> verifyQuote(@Valid @RequestBody QuoteVerifyRequest request) {
        QuoteVerifyResponse response = pricingEstimateService.verifyQuote(request);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(response).build());
    }

    /** Long-pickup fee for the accepted driver's distance (Rider_RideService, on assignment). */
    @PostMapping("/long-pickup-fee")
    @Operation(summary = "Long-pickup fee {fee, freeKm, perKmFee, maxFee} for a city and pickup distance")
    public ResponseEntity<ResponseObject> longPickupFee(@Valid @RequestBody LongPickupFeeRequest request) {
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(longPickupFeeService.compute(request)).build());
    }

    /**
     * Waiting charge per minute for a city and vehicle type (Rider_RideService, when the driver arrives at pickup).
     * Same rate card lookup and fallback as the estimate; 400 for a vehicle type that has no rate at all.
     */
    @GetMapping("/waiting-rate")
    @Operation(summary = "Waiting charge {waitingChargePerMin, cityCode, vehicleType} for a city and vehicle type")
    public ResponseEntity<ResponseObject> waitingRate(@RequestParam(required = false) String cityCode,
                                                      @RequestParam String vehicleType) {
        return ResponseEntity.ok(ResponseObject.builder().status(true)
                .object(fareCalculationService.waitingRate(cityCode, vehicleType)).build());
    }
}
