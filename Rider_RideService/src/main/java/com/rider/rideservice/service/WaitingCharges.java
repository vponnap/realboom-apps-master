package com.rider.rideservice.service;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.shared.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;

/**
 * The waiting charge of docs/RIDE_FLOW_FIXES_2026-11.md section 4, as pure functions:
 * {@code waitingMinutes = max(0, ceil((startedAt - arrivedAt) / 60 s) - freeMinutes)} and
 * {@code waitingCharge = waitingMinutes x waitingChargePerMin} (HALF_UP, 2 decimals). {@link #apply} folds it into the
 * ride's {@code estimatedFare} once, the way {@link LongPickupFees} folds the long-pickup fee, so every payment path
 * (cash, wallet, gateway, early drop) charges it.
 */
final class WaitingCharges {

    /** Decimal places of the per-minute rate snapshot ({@code waiting_charge_per_min NUMERIC(12,4)}). */
    static final int RATE_SCALE = 4;

    private static final long MILLIS_PER_MINUTE = 60_000L;

    private WaitingCharges() {
    }

    /** Started minutes waited beyond the free minutes; 0 when either time is unknown or the start is not later. */
    static int waitingMinutes(Instant arrivedAt, Instant startedAt, int freeMinutes) {
        if (arrivedAt == null || startedAt == null || !startedAt.isAfter(arrivedAt)) {
            return 0;
        }
        // Milliseconds, so a part-second over a minute still counts as a started minute (60.4 s = 2 started minutes).
        long millis = Duration.between(arrivedAt, startedAt).toMillis();
        long startedMinutes = (millis + MILLIS_PER_MINUTE - 1) / MILLIS_PER_MINUTE;
        long charged = startedMinutes - Math.max(0, freeMinutes);
        return (int) Math.max(0, Math.min(Integer.MAX_VALUE, charged));
    }

    /** {@code minutes x rate}, HALF_UP to 2 decimals; 0.00 for no minutes or no (or a negative) rate. */
    static BigDecimal charge(int minutes, BigDecimal ratePerMinute) {
        if (minutes <= 0 || ratePerMinute == null || ratePerMinute.signum() <= 0) {
            return BigDecimal.ZERO.setScale(Money.SCALE);
        }
        return ratePerMinute.multiply(BigDecimal.valueOf(minutes)).setScale(Money.SCALE, RoundingMode.HALF_UP);
    }

    /** The rate as stored: scale 4, never negative, 0 for null. */
    static BigDecimal rateSnapshot(BigDecimal ratePerMinute) {
        BigDecimal rate = ratePerMinute == null ? BigDecimal.ZERO : ratePerMinute.max(BigDecimal.ZERO);
        return rate.setScale(RATE_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Fixes the ride's waiting minutes and charge at {@code startedAt} and adds the charge to {@code estimatedFare}.
     * Idempotent: a ride whose charge is already fixed is left alone, so a retried start never adds it twice. A ride
     * without an arrival time (arrival not recorded) is charged 0; a ride without an estimate keeps none here: the
     * charge is recorded and {@link TripFareResolver} adds it to the fare it quotes at completion.
     */
    static void apply(RideRequestEntity ride, Instant startedAt) {
        if (ride.getWaitingCharge() != null) {
            return;
        }
        int free = ride.getFreeWaitingMinutes() == null ? 0 : ride.getFreeWaitingMinutes();
        int minutes = waitingMinutes(ride.getArrivedAtPickupAt(), startedAt, free);
        BigDecimal charge = charge(minutes, ride.getWaitingChargePerMin());
        ride.setWaitingMinutes(minutes);
        ride.setWaitingCharge(charge);
        if (ride.getEstimatedFare() != null && charge.signum() > 0) {
            ride.setEstimatedFare(Money.scale(ride.getEstimatedFare().add(charge)));
        }
    }

    /** Clears every waiting field (a driver reassigned before the trip starts begins a new wait). */
    static void reset(RideRequestEntity ride) {
        ride.setArrivedAtPickupAt(null);
        ride.setFreeWaitingMinutes(null);
        ride.setWaitingChargePerMin(null);
        ride.setWaitingChargeStartedNotifiedAt(null);
    }
}
