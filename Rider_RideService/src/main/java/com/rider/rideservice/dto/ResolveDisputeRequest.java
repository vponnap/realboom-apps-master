package com.rider.rideservice.dto;

import com.rider.rideservice.shared.Money;

/**
 * Body of {@code PATCH /api/v1/internal/admin/rides/{rideId}/dispute}.
 *
 * @param resolution ACCEPT, ADJUST or REFUND (case-insensitive)
 * @param finalFare  the new fare, required for ADJUST (0 or more), ignored otherwise
 * @param note       what operations decided and why, at most 500 characters
 */
public record ResolveDisputeRequest(String resolution, Money finalFare, String note) {}
