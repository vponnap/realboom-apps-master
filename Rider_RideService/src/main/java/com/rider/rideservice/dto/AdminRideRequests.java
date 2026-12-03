package com.rider.rideservice.dto;

import com.rider.rideservice.shared.Money;

/**
 * Request bodies for the service-authenticated admin ride mutations under
 * {@code /api/v1/internal/admin/rides/{rideId}/...} (called by Rider_AdminAPI only).
 * {@code adminUserId}/{@code reason} are recorded on the ride_lifecycle_entries audit row.
 */
public final class AdminRideRequests {

    private AdminRideRequests() {}

    /** POST /{rideId}/cancel */
    public record Cancel(String reason, String adminUserId) {}

    /** POST /{rideId}/reassign — {@code driverId} is required. */
    public record Reassign(String driverId, String reason, String adminUserId) {}

    /** POST /{rideId}/override-fare — {@code amount} is required and must be >= 0. */
    public record OverrideFare(Money amount, String reason, String adminUserId) {}

    /** POST /{rideId}/force-complete — {@code finalFare} optional (falls back to final, then estimated fare). */
    /** Sets the cancellation fee of a cancelled ride; {@code amount} must be >= 0. */
    public record OverrideCancellationFee(Money amount, String reason, String adminUserId) {}

    public record ForceComplete(Money finalFare, String reason, String adminUserId) {}

    /**
     * POST /{rideId}/payment-status — {@code paymentStatus} required: SUCCESS|COMPLETED, FAILED, PENDING
     * (case-insensitive). {@code paymentMethod} applied only when non-blank. {@code reason}/{@code adminUserId}
     * are optional audit fields.
     */
    public record PaymentStatusUpdate(String paymentStatus, String paymentMethod, String reason, String adminUserId) {}
}
