package com.rider.customerservice.rating.controller;

import com.rider.customerservice.rating.dto.DriverRatingSummaryResponse;
import com.rider.customerservice.rating.dto.RatingResponse;
import com.rider.customerservice.rating.dto.SubmitRatingRequest;
import com.rider.customerservice.rating.service.RatingService;
import com.rider.customerservice.shared.constants.ApiPathConstants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping(ApiPathConstants.CUSTOMER_API_BASE)
@RequiredArgsConstructor
public class RatingController {

    private final RatingService ratingService;

    @PostMapping("/rides/{rideId}/rating")
    public ResponseEntity<RatingResponse> submitRating(
            @PathVariable String rideId,
            @Valid @RequestBody SubmitRatingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ratingService.submitRating(rideId, request));
    }

    @GetMapping("/drivers/{driverId}/ratings/summary")
    public ResponseEntity<DriverRatingSummaryResponse> getDriverRatingSummary(@PathVariable String driverId) {
        return ResponseEntity.ok(ratingService.getDriverRatingSummary(driverId));
    }

    @GetMapping("/customers/{customerId}/ratings")
    public ResponseEntity<List<RatingResponse>> getRatingsByCustomer(@PathVariable String customerId) {
        return ResponseEntity.ok(ratingService.getRatingsByCustomer(customerId));
    }
}
