package com.rider.customerservice.invoice.controller;

import com.rider.customerservice.invoice.dto.InvoiceResponse;
import com.rider.customerservice.invoice.service.InvoiceService;
import com.rider.customerservice.security.OwnershipGuard;
import com.rider.customerservice.shared.constants.ApiPathConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ported from Rider_BookingsAPI's {@code GET /invoice/{rideId}} — moved under
 * {@code /customers/{customerId}} so {@link OwnershipGuard} can enforce the same
 * "only the ride's own customer" rule the monolith checked manually.
 */
@RestController
@RequestMapping(ApiPathConstants.CUSTOMER_API_BASE)
@RequiredArgsConstructor
public class InvoiceController {

    private final InvoiceService invoiceService;

    /**
     * The inbound {@code Authorization} header is forwarded to
     * {@code RideServiceClient#getRide} so it can be relayed to Rider_RideService's own
     * {@code GET /rides/{rideId}}, which requires a valid bearer JWT of its own — see that
     * client's javadoc for why this reuses the caller's own token.
     */
    @GetMapping("/customers/{customerId}/rides/{rideId}/invoice")
    public ResponseEntity<InvoiceResponse> getInvoice(
            @PathVariable String customerId,
            @PathVariable String rideId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        OwnershipGuard.requireSelf(customerId);
        return ResponseEntity.ok(invoiceService.getInvoice(customerId, rideId, authorizationHeader));
    }
}
