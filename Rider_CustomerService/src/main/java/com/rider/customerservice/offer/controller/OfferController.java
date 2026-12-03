package com.rider.customerservice.offer.controller;

import com.rider.customerservice.offer.OfferConstants;
import com.rider.customerservice.offer.dto.OfferResponse;
import com.rider.customerservice.offer.service.OfferService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Ported from Rider_BookingsAPI's {@code GET /booking/offers?userId=} — mounted at
 * {@code /offers} here (this service owns no other {@code /booking/*} surface, so the
 * monolith's module-scoping prefix doesn't apply); plain {@code List<OfferResponse>}
 * response, no {status,object} envelope.
 */
@RestController
@RequestMapping(OfferConstants.OFFERS_PATH)
@RequiredArgsConstructor
public class OfferController {

    private final OfferService offerService;

    @GetMapping
    public ResponseEntity<List<OfferResponse>> listOffers(@RequestParam String userId) {
        return ResponseEntity.ok(offerService.listOffers(userId));
    }
}
