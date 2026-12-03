package com.rider.admin.ridedispute.adapter.in.web;

import com.rider.admin.ridedispute.domain.DisputedRide;
import com.rider.admin.ridedispute.domain.DisputedRidePage;
import com.rider.admin.shared.money.Money;

import java.time.Instant;
import java.util.List;

/**
 * A disputed ride as the admin API shows it: the domain {@link DisputedRide} with its amounts as {@link Money}
 * {@code {code, value}} (money stage 3); every other field is passed through unchanged.
 */
public record DisputedRideView(
        String id,
        String status,
        String cityCode,
        String vehicleType,
        String customerId,
        String driverId,
        String pickupAddress,
        String dropAddress,
        Double pickupLat,
        Double pickupLng,
        Double dropLat,
        Double dropLng,
        Double actualDropLat,
        Double actualDropLng,
        Money estimatedFare,
        Money finalFare,
        Money waitingCharge,
        String paymentMethod,
        String paymentStatus,
        String disputeStatus,
        String disputeReason,
        Instant disputeOpenedAt,
        Instant disputeResolvedAt,
        String disputeResolvedBy,
        String disputeNote,
        Instant earlyDropRequestedAt,
        Instant createdAt,
        Instant arrivedAtPickupAt,
        Instant startedAt,
        Instant completedAt) {

    /** The view of one ride; null stays null. */
    public static DisputedRideView of(DisputedRide ride) {
        if (ride == null) {
            return null;
        }
        String code = ride.currency();
        return new DisputedRideView(ride.id(), ride.status(), ride.cityCode(), ride.vehicleType(), ride.customerId(),
                ride.driverId(), ride.pickupAddress(), ride.dropAddress(), ride.pickupLat(), ride.pickupLng(), ride.dropLat(),
                ride.dropLng(), ride.actualDropLat(), ride.actualDropLng(),
                Money.ofNullable(ride.estimatedFare(), code), Money.ofNullable(ride.finalFare(), code),
                Money.ofNullable(ride.waitingCharge(), code),
                ride.paymentMethod(), ride.paymentStatus(), ride.disputeStatus(), ride.disputeReason(), ride.disputeOpenedAt(),
                ride.disputeResolvedAt(), ride.disputeResolvedBy(), ride.disputeNote(), ride.earlyDropRequestedAt(),
                ride.createdAt(), ride.arrivedAtPickupAt(), ride.startedAt(), ride.completedAt());
    }

    /** One page of the queue as the API shows it (same page fields as {@link DisputedRidePage}). */
    public record Page(List<DisputedRideView> content, long totalElements, int totalPages, int page, int size) {

        /** The view of a page. */
        public static Page of(DisputedRidePage page) {
            return new Page(page.content().stream().map(DisputedRideView::of).toList(), page.totalElements(),
                    page.totalPages(), page.page(), page.size());
        }
    }
}
