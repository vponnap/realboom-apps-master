package com.rider.rideservice.dto;


import com.rider.rideservice.shared.Money;
import com.rider.rideservice.client.dto.DriverSummary;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.PaymentMethods;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;

/**
 * Inter-service + rider-app contract for a ride record.
 * `GET /api/v1/ride/rides/{rideId}` returns at least these fields — honored exactly
 * so Dispatch/Payment/Pricing services can integrate against it.
 *
 * `driverSummary` is populated (when `driverId` is non-null) by
 * `RideService`/`RideController` for the single-ride `GET /rides/{rideId}` read only, via a
 * live call to `DispatchServiceClient.getDriverSummary`. `driverId` itself is kept alongside it
 * unchanged — some callers may still only want the bare id. See RideController/RideService for
 * the degradation behavior (Dispatch unreachable -> null, never fails the ride fetch) and for
 * why `GET /rides/history` deliberately does NOT enrich this field (avoids an N+1 of blocking
 * Dispatch calls, one per row).
 *
 * `cityCode` is the operating city of the pickup point (null when unknown); `longPickupFee` is the fee for a far-away
 * driver that is already included in `estimatedFare` (null when none applies).
 *
 * `paymentMethod` is always present and upper case (`CASH`, `UPI`, `CARD`, `WALLET` ...), whatever case the booking
 * stored. The early-drop fields (`earlyDropRequestedAt`, `earlyDropExpiresAt`, ISO-8601 instants) are set while an early
 * drop waits for the customer; `actualDropLat/Lng` is where the trip ended (or the early drop was requested);
 * `arrivalDistanceMeters`/`completionDistanceMeters` are the driver's distance to pickup/drop when arrival/completion
 * was recorded, and `locationOverrideReason` the reason given for proceeding without a usable position (all null when
 * unknown).
 *
 * Waiting (docs/RIDE_FLOW_FIXES_2026-11.md section 4): `arrivedAtPickupAt`, `freeWaitingMinutes` and
 * `waitingChargePerMin` are fixed when the driver arrives (the apps run the waiting timer from them); `waitingMinutes`
 * and `waitingCharge` are fixed when the trip starts, and `waitingCharge` is already included in `estimatedFare`, like
 * `longPickupFee`. `driverNearbyNotifiedAt`, `waitingChargeStartedNotifiedAt` and `earlyDropVoiceCallAt` tell when
 * each once-per-ride notification went out. The dispute fields (`disputeStatus` OPEN / RESOLVED_ACCEPTED /
 * RESOLVED_ADJUSTED / RESOLVED_REFUNDED, `disputeReason`, `disputeOpenedAt`, `disputeResolvedAt`, `disputeResolvedBy`,
 * `disputeNote`) are null for a ride without a dispute.
 *
 * `startedAt`/`completedAt` are the wall-clock times the trip started (RIDE_STARTED) and ended (RIDE_COMPLETED), taken
 * from the ride's lifecycle log. They are null on every read except the single-ride admin read, which fills them with
 * {@link #withTripTimes} (a list never loads each ride's log), and null for a ride that has not reached that step.
 */
public record RideResponse(
        String id,
        String status,
        String customerId,
        String driverId,
        DriverSummary driverSummary,
        Double pickupLat,
        Double pickupLng,
        String pickupAddress,
        Double dropLat,
        Double dropLng,
        String dropAddress,
        String vehicleType,
        Money estimatedFare,
        Money finalFare,
        LocalDateTime createdAt,
        LocalDateTime scheduledAt,
        String paymentMethod,
        String paymentStatus,
        String cancellationReason,
        String cancelledBy,
        Money cancellationFee,
        String otp,
        Boolean otpVerified,
        Double distanceKm,
        String cityCode,
        Money longPickupFee,
        Instant earlyDropRequestedAt,
        Instant earlyDropExpiresAt,
        Double actualDropLat,
        Double actualDropLng,
        Integer arrivalDistanceMeters,
        Integer completionDistanceMeters,
        String locationOverrideReason,
        Instant arrivedAtPickupAt,
        Integer freeWaitingMinutes,
        BigDecimal waitingChargePerMin,
        Integer waitingMinutes,
        Money waitingCharge,
        Instant driverNearbyNotifiedAt,
        Instant waitingChargeStartedNotifiedAt,
        Instant earlyDropVoiceCallAt,
        String disputeStatus,
        String disputeReason,
        Instant disputeOpenedAt,
        Instant disputeResolvedAt,
        String disputeResolvedBy,
        String disputeNote,
        LocalDateTime startedAt,
        LocalDateTime completedAt,
        Money platformFee,
        Money driverShare
) {
    /** No driver-summary enrichment (bulk/list reads — see class javadoc). */
    public static RideResponse from(RideRequestEntity ride) {
        return from(ride, null);
    }

    public static RideResponse from(RideRequestEntity ride, DriverSummary driverSummary) {
        return new RideResponse(
                ride.getId(),
                ride.getStatus() != null ? ride.getStatus().name() : null,
                ride.getCustomerId(),
                ride.getDriverId(),
                driverSummary,
                ride.getPickupLat(),
                ride.getPickupLng(),
                ride.getPickupAddress(),
                ride.getDropLat(),
                ride.getDropLng(),
                ride.getDropAddress(),
                ride.getVehicleType(),
                ride.money(ride.getEstimatedFare()),
                ride.money(ride.getFinalFare()),
                ride.getCreatedAt(),
                ride.getScheduledAt(),
                PaymentMethods.display(ride.getPaymentMethod()),
                ride.getPaymentStatus() != null ? ride.getPaymentStatus().name() : null,
                ride.getCancellationReason(),
                ride.getCancelledBy(),
                ride.money(ride.getCancellationFee()),
                ride.getOtp(),
                ride.getOtpVerified(),
                ride.getDistanceKm(),
                ride.getCityCode(),
                ride.money(ride.getLongPickupFee()),
                ride.getEarlyDropRequestedAt(),
                ride.getEarlyDropExpiresAt(),
                ride.getActualDropLat(),
                ride.getActualDropLng(),
                ride.getArrivalDistanceMeters(),
                ride.getCompletionDistanceMeters(),
                ride.getLocationOverrideReason(),
                ride.getArrivedAtPickupAt(),
                ride.getFreeWaitingMinutes(),
                ride.getWaitingChargePerMin(),
                ride.getWaitingMinutes(),
                ride.money(ride.getWaitingCharge()),
                ride.getDriverNearbyNotifiedAt(),
                ride.getWaitingChargeStartedNotifiedAt(),
                ride.getEarlyDropVoiceCallAt(),
                ride.getDisputeStatus() != null ? ride.getDisputeStatus().name() : null,
                ride.getDisputeReason() != null ? ride.getDisputeReason().name() : null,
                ride.getDisputeOpenedAt(),
                ride.getDisputeResolvedAt(),
                ride.getDisputeResolvedBy(),
                ride.getDisputeNote(),
                null,
                null,
                null,
                null
        );
    }

    /** A copy carrying the trip's start and end times (either may be null). */
    public RideResponse withTripTimes(LocalDateTime started, LocalDateTime completed) {
        return new RideResponse(id, status, customerId, driverId, driverSummary, pickupLat, pickupLng, pickupAddress,
                dropLat, dropLng, dropAddress, vehicleType, estimatedFare, finalFare, createdAt, scheduledAt,
                paymentMethod, paymentStatus, cancellationReason, cancelledBy, cancellationFee, otp, otpVerified,
                distanceKm, cityCode, longPickupFee, earlyDropRequestedAt, earlyDropExpiresAt, actualDropLat,
                actualDropLng, arrivalDistanceMeters, completionDistanceMeters, locationOverrideReason,
                arrivedAtPickupAt, freeWaitingMinutes, waitingChargePerMin, waitingMinutes, waitingCharge,
                driverNearbyNotifiedAt, waitingChargeStartedNotifiedAt, earlyDropVoiceCallAt, disputeStatus,
                disputeReason, disputeOpenedAt, disputeResolvedAt, disputeResolvedBy, disputeNote,
                started, completed, platformFee, driverShare);
    }

    /**
     * A copy carrying how the fare divides (the platform's fee and the driver's share, fixed once per completed ride). Only for
     * the ride's own driver and for staff (internal admin API): a customer never sees the platform's commission.
     */
    public RideResponse withSplit(Money fee, Money share) {
        return new RideResponse(id, status, customerId, driverId, driverSummary, pickupLat, pickupLng, pickupAddress,
                dropLat, dropLng, dropAddress, vehicleType, estimatedFare, finalFare, createdAt, scheduledAt,
                paymentMethod, paymentStatus, cancellationReason, cancelledBy, cancellationFee, otp, otpVerified,
                distanceKm, cityCode, longPickupFee, earlyDropRequestedAt, earlyDropExpiresAt, actualDropLat,
                actualDropLng, arrivalDistanceMeters, completionDistanceMeters, locationOverrideReason,
                arrivedAtPickupAt, freeWaitingMinutes, waitingChargePerMin, waitingMinutes, waitingCharge,
                driverNearbyNotifiedAt, waitingChargeStartedNotifiedAt, earlyDropVoiceCallAt, disputeStatus,
                disputeReason, disputeOpenedAt, disputeResolvedAt, disputeResolvedBy, disputeNote,
                startedAt, completedAt, fee, share);
    }
}
