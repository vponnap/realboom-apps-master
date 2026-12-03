package com.rider.driverearningsservice.earnings.service;

import com.rider.driverearningsservice.client.RideServiceClient;
import com.rider.driverearningsservice.client.WalletEarningsClient;
import org.springframework.beans.factory.annotation.Autowired;
import com.rider.driverearningsservice.client.dto.RideStatuses;
import com.rider.driverearningsservice.client.dto.RideSummary;
import com.rider.driverearningsservice.payout.repository.DriverPayoutRepository;
import com.rider.driverearningsservice.shared.money.Money;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Objects;

/**
 * Shared earnings math used by both the earnings read endpoint and the payout-request
 * validation (a requested amount must not exceed what's actually available). Computed live
 * from Rider_RideService's ride history rather than a locally-duplicated ledger — see
 * RideServiceClient's javadoc for why.
 */
@Component
public class EarningsCalculator {

    private static final int MONEY_SCALE = 2;

    private final RideServiceClient rideServiceClient;
    private final DriverPayoutRepository payoutRepository;
    private final DriverEarningsProperties properties;
    private final WalletEarningsClient wallet;

    /** Without Wallet payouts (they stay worked out from ride history). */
    public EarningsCalculator(RideServiceClient rideServiceClient, DriverPayoutRepository payoutRepository,
                              DriverEarningsProperties properties) {
        this(rideServiceClient, payoutRepository, properties, null);
    }

    @Autowired
    public EarningsCalculator(RideServiceClient rideServiceClient, DriverPayoutRepository payoutRepository,
                              DriverEarningsProperties properties, WalletEarningsClient wallet) {
        this.rideServiceClient = rideServiceClient;
        this.payoutRepository = payoutRepository;
        this.properties = properties;
        this.wallet = wallet;
    }

    /** True when payouts come out of the driver's Wallet earnings ({@code rider.driver-earnings.wallet-payouts-enabled}). */
    public boolean walletPayouts() {
        return properties.isWalletPayoutsEnabled() && wallet != null;
    }

    /** Every ride for this driver that actually finished and generated a fare. */
    public List<RideSummary> completedRides(String driverId, String authorizationHeader) {
        return rideServiceClient.getDriverRideHistory(driverId, authorizationHeader).stream()
                .filter(r -> r.status() != null && RideStatuses.COMPLETED_LIKE.contains(r.status()))
                .toList();
    }

    public BigDecimal grossSum(List<RideSummary> rides) {
        return round(rides.stream().map(RideSummary::chargedAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    /**
     * What the driver earned from these rides: the sum of each ride's own driver share, fixed by Rider_RideService from the
     * central commission plan. A ride whose share is not fixed yet counts nothing here (see {@link #pendingSplit}); this service
     * never estimates a commission.
     */
    public BigDecimal netSum(List<RideSummary> rides) {
        return round(rides.stream().map(RideSummary::driverShareAmount).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    /** The platform's part of these rides: fare minus the fixed driver share, over the rides whose split is fixed only. */
    public BigDecimal platformFeeSum(List<RideSummary> rides) {
        List<RideSummary> split = rides.stream().filter(r -> r.driverShareAmount() != null).toList();
        return round(grossSum(split).subtract(netSum(split)));
    }

    /** The rides whose split (driver share) Rider_RideService has not fixed yet: shown as "pending split", never estimated. */
    public List<RideSummary> pendingSplit(List<RideSummary> rides) {
        return rides.stream().filter(r -> r.driverShareAmount() == null).toList();
    }

    public boolean isOnOrAfter(RideSummary ride, LocalDateTime cutoff) {
        if (ride.createdAt() == null) return false;
        try {
            return !LocalDateTime.parse(ride.createdAt()).isBefore(cutoff);
        } catch (Exception e) {
            return false;
        }
    }

    public LocalDateTime startOfToday() {
        return LocalDate.now().atStartOfDay();
    }

    /** Week starts Monday, same as the monolith's DriverEarningsService. */
    public LocalDateTime startOfWeek() {
        return LocalDate.now().with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)).atStartOfDay();
    }

    public LocalDateTime startOfMonth() {
        return LocalDate.now().withDayOfMonth(1).atStartOfDay();
    }

    /**
     * Ported rule from Rider_BookingsAPI's DriverEarningsService#getDriverEarnings:
     * availableForPayout = max(0, all-time net earnings - all-time completed payout amount).
     */
    public BigDecimal availableForPayout(String driverId, String authorizationHeader) {
        if (walletPayouts()) {
            return wallet.payable(driverId);
        }
        return availableForPayoutFrom(driverId, completedRides(driverId, authorizationHeader));
    }

    /**
     * Same rule as {@link #availableForPayout(String, String)}, over a ride list the caller already fetched with
     * {@link #completedRides} for this request (so the same history page is not fetched twice).
     */
    public BigDecimal availableForPayoutFrom(String driverId, List<RideSummary> completedRides) {
        if (walletPayouts()) {
            // Wallet holds every ride's earnings, net of dues and of payouts already booked: one balance, nothing counted twice
            return wallet.payable(driverId);
        }
        BigDecimal allTimeNet = netSum(completedRides);
        BigDecimal completedPayouts = payoutRepository.sumCompletedAmountByDriverId(driverId);
        return round(allTimeNet.subtract(completedPayouts)).max(round(BigDecimal.ZERO));
    }

    /** An amount of this deployment as it goes on the wire: {@code {code, value}} in {@code rider.driver-earnings.currency}. */
    public Money money(BigDecimal value) {
        return Money.of(value, properties.getCurrency());
    }

    /** The deployment currency (rider.driver-earnings.currency). */
    public String currency() {
        return properties.getCurrency();
    }

    /** Money rounding: 2 decimals, half-up. */
    public BigDecimal round(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    /** Rounds a non-monetary ratio/percentage (e.g. acceptance rate) to 2 decimals. */
    public double roundRate(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
