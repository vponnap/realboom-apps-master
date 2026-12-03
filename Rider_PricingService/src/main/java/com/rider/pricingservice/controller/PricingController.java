package com.rider.pricingservice.controller;

import com.rider.pricingservice.dto.FareEstimateRequest;
import com.rider.pricingservice.dto.FareEstimateResponse;
import com.rider.pricingservice.dto.PromoValidateRequest;
import com.rider.pricingservice.dto.PromoValidateResponse;
import com.rider.pricingservice.dto.QuoteVerifyRequest;
import com.rider.pricingservice.dto.QuoteVerifyResponse;
import com.rider.pricingservice.dto.ResponseObject;
import com.rider.pricingservice.service.PricingEstimateService;
import com.rider.pricingservice.service.PromoCodeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/pricing")
@RequiredArgsConstructor
public class PricingController {

    private final PricingEstimateService pricingEstimateService;
    private final PromoCodeService promoCodeService;

    @GetMapping("/health")
    public ResponseEntity<ResponseObject> health() {
        return ResponseEntity.ok(ResponseObject.builder()
                .status(true)
                .object(Map.of("service", "RealBoom-PricingService", "status", "UP"))
                .build());
    }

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

    @PostMapping("/promo/validate")
    public ResponseEntity<ResponseObject> validatePromo(@Valid @RequestBody PromoValidateRequest request) {
        PromoValidateResponse response = promoCodeService.validate(
                request.code(), request.userId(), request.vehicleType(), request.fareAmount());
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(response).build());
    }
}
