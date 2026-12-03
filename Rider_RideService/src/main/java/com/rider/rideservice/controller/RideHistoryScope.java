package com.rider.rideservice.controller;

import com.rider.rideservice.security.AuthPrincipal;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Whose rides {@code GET /api/v1/ride/rides/history} lists and in which order. A DRIVER caller always lists its own
 * rides (the {@code driverId} parameter is replaced by the token's id), a CUSTOMER caller its own ({@code customerId}
 * replaced), so neither can read another person's bookings; the service identity and staff keep naming the filters.
 * Pages are newest first ({@code createdAt} DESC, then {@code id} DESC for a stable order) with a capped size.
 *
 * @param customerId customer filter to apply, may be null
 * @param driverId   driver filter to apply, may be null
 */
record RideHistoryScope(String customerId, String driverId) {

    /** Applies the caller's identity to the requested filters. */
    static RideHistoryScope of(AuthPrincipal principal, String customerId, String driverId) {
        if (principal != null && principal.userId() != null) {
            if (principal.isDriver()) {
                return new RideHistoryScope(customerId, principal.userId());
            }
            if (principal.isCustomer()) {
                return new RideHistoryScope(principal.userId(), driverId);
            }
        }
        return new RideHistoryScope(customerId, driverId);
    }

    /** Newest-first page with {@code page >= 0} and {@code size} within [MIN_PAGE_SIZE, MAX_PAGE_SIZE]. */
    static Pageable pageable(int page, int size) {
        int safeSize = Math.clamp(size, RideHistoryConstants.MIN_PAGE_SIZE, RideHistoryConstants.MAX_PAGE_SIZE);
        return PageRequest.of(Math.max(page, 0), safeSize, Sort.by(
                Sort.Order.desc(RideHistoryConstants.SORT_CREATED_AT), Sort.Order.desc(RideHistoryConstants.SORT_ID)));
    }
}
