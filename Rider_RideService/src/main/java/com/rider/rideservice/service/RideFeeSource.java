package com.rider.rideservice.service;

import com.rider.rideservice.client.SaleSplitClient;
import com.rider.rideservice.client.dto.SaleSplitDtos.SplitAnswer;
import com.rider.rideservice.client.dto.SaleSplitDtos.SplitRequest;
import com.rider.rideservice.config.RideWalletProperties;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.operator.OperatorType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import com.rider.rideservice.time.SaleDayResolver;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Decides how a ride's fare divides between the platform and the driver. The commission plan in force decides, always
 * (Rider_FranchiseService, the one rule): the driver gets the plan's provider share and everything else is the platform's (a
 * franchise owner's part is paid out of it by the franchise ledger). This app never computes a fee of its own: with no plan in
 * force, an outage, or a ride with no organization, no split is returned and the ride is not settled (it retries later). The request
 * names the driver and the ride's ledger event type, so a driver who belongs to a franchise is split by that franchise's plan (D9) and
 * the split agrees with the ledger booking of the same sale.
 */
@Slf4j
@Component
public class RideFeeSource {

    private final SaleSplitClient splits;
    private final RideWalletProperties properties;
    private final SaleDayResolver saleDays;

    /** A fee source that dates a sale on the ride's wall-clock day (no organization time zone). */
    public RideFeeSource(SaleSplitClient splits, RideWalletProperties properties, Clock clock) {
        this(splits, properties, SaleDayResolver.wallClock(clock));
    }

    @org.springframework.beans.factory.annotation.Autowired
    public RideFeeSource(SaleSplitClient splits, RideWalletProperties properties, SaleDayResolver saleDays) {
        this.splits = splits;
        this.properties = properties;
        this.saleDays = saleDays;
    }

    /**
     * @throws RideSplitUnavailableException when the ride has no organization (logged as an alert), no plan is in force, or the
     *                                       plan's driver share is impossible: the ride backs off and retries
     * @throws com.railcab.resilient.DownstreamUnavailableException when the franchise service cannot answer
     */
    public RideFareSplit splitOf(RideRequestEntity ride, BigDecimal fare) {
        if (ride.getTenantId() == null || ride.getTenantId().isBlank()) {
            log.error("{}: ride {} has no organization; it is not split nor settled until an operator fixes it",
                    RideSettlementConstants.ALERT_RIDE_WITHOUT_ORGANIZATION, ride.getId());
            throw new RideSplitUnavailableException(RideSplitUnavailableException.Reason.NO_ORGANIZATION,
                    RideSettlementConstants.NO_ORGANIZATION_MESSAGE + ride.getId());
        }
        BigDecimal scaled = fare.setScale(RideSettlementConstants.MONEY_SCALE, RoundingMode.HALF_UP);
        String franchiseId = OperatorType.FRANCHISE.name().equals(ride.getOperatorType()) ? ride.getOperatorId() : null;
        SplitAnswer answer = splits.split(SplitRequest.on(ride.getTenantId(), franchiseId, properties.getAppCode(), ride.getCityCode(),
                        ride.money(scaled), dayOf(ride), RideSettlementConstants.SALE_EVENT_TYPE, ride.getDriverId()))
                .orElseThrow(() -> new RideSplitUnavailableException(RideSplitUnavailableException.Reason.NO_PLAN,
                        RideSettlementConstants.NO_PLAN_MESSAGE + ride.getId()));
        BigDecimal driverShare = answer.providerShare() == null ? BigDecimal.ZERO : answer.providerShare().value().setScale(RideSettlementConstants.MONEY_SCALE, RoundingMode.HALF_UP);
        if (driverShare.signum() < 0 || driverShare.compareTo(scaled) > 0) {
            throw new RideSplitUnavailableException(RideSplitUnavailableException.Reason.IMPOSSIBLE_SHARE,
                    RideSettlementConstants.IMPOSSIBLE_SHARE_MESSAGE + ride.getId());
        }
        return new RideFareSplit(scaled, scaled.subtract(driverShare), driverShare, answer.planId(), answer.planVersion());
    }

    /**
     * The plan in force on the ride's own day (the day it was booked, in the organization's time zone), so a split the background
     * job fixes days later, and the ledger booking of the same sale, use the same plan as one fixed at once.
     */
    private LocalDate dayOf(RideRequestEntity ride) {
        return saleDays.saleDay(ride.getTenantId(), ride.getCreatedAt());
    }
}
