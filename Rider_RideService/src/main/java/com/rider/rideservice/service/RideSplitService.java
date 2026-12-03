package com.rider.rideservice.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.repository.RideRequestRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Fixes how each finished ride's fare divides, once (docs/OPERATING_MODEL_DESIGN.md, section 6). Wallet settlement, Payment's
 * record and the driver's earnings all read the stored split, so they can never disagree. The split is decided by
 * {@link RideFeeSource} (the commission plan in force, the only source) with no transaction open, then stored by a conditional
 * update: a second caller that raced it keeps the first one's split. When no split can be decided the ride keeps none (no fee
 * is ever guessed) and is tried again by the next run.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RideSplitService {

    private final RideRequestRepository rides;
    private final RideFeeSource fees;
    private final RideSplitProperties properties;
    private final Clock clock;

    /**
     * The ride's split, fixing it first when none is stored.
     *
     * @throws com.rider.rideservice.shared.exception.RideRuleException when the ride has no fare at all
     * @throws RideSplitUnavailableException when no plan is in force, the plan is impossible or the ride has no organization
     *                                       (nothing stored; fixed later)
     * @throws DownstreamUnavailableException when the franchise service cannot answer
     */
    public RideFareSplit splitOf(RideRequestEntity ride) {
        if (ride.getDriverShare() != null) {
            return stored(ride);
        }
        BigDecimal fare = ride.getFinalFare() != null ? ride.getFinalFare() : ride.getEstimatedFare();
        if (fare == null) {
            throw TripFareResolver.noFareToCollect();
        }
        RideFareSplit split = fare.signum() <= 0 ? free(fare) : fees.splitOf(ride, fare);
        if (rides.fixSplit(ride.getId(), split.platformFee(), split.driverShare(), split.planId(), split.planVersion(),
                LocalDateTime.now(clock)) == 0) {
            // Another caller fixed it in between: its split is the ride's.
            return rides.findById(ride.getId()).filter(r -> r.getDriverShare() != null).map(RideSplitService::stored).orElse(split);
        }
        return split;
    }

    /**
     * The split of a finished ride by id (fixing it when missing); empty for an unknown ride, one of another organization or
     * one whose trip is not over yet (its fare may still change).
     */
    public Optional<RideFareSplit> splitOf(String rideId) {
        return rides.findById(rideId)
                .filter(ride -> RideSettlementConstants.FINISHED_STATUSES.contains(ride.getStatus()))
                .map(this::splitOf);
    }

    /**
     * Fills in the split of finished rides that have none (cash and gateway rides, and wallet rides not settled yet), oldest
     * first. A franchise-service outage ends the run; any other failure (no plan in force) leaves that ride for a later run.
     *
     * @return how many rides got their split
     */
    public int fillMissing() {
        LocalDateTime now = LocalDateTime.now(clock);
        List<RideRequestEntity> missing = rides.findCompletedWithoutSplit(now.minus(properties.getWindow()), properties.getBatchSize());
        int fixed = 0;
        int failed = 0;
        for (RideRequestEntity ride : missing) {
            try {
                splitOf(ride);
                fixed++;
            } catch (DownstreamUnavailableException e) {
                log.warn("Franchise service unavailable; {} ride(s) keep waiting for their fare split: {}", missing.size() - fixed, e.getMessage());
                return fixed;
            } catch (RuntimeException e) {
                failed++;
                log.debug("Fare split of ride {} not fixed yet: {}", ride.getId(), e.getMessage());
            }
        }
        if (failed > 0) {
            log.warn("{} finished ride(s) still have no fare split (no commission plan in force?)", failed);
        }
        return fixed;
    }

    /** A ride with no charge: nobody takes a fee. */
    private static RideFareSplit free(BigDecimal fare) {
        BigDecimal scaled = fare.setScale(RideSettlementConstants.MONEY_SCALE, RoundingMode.HALF_UP);
        return new RideFareSplit(scaled, BigDecimal.ZERO.setScale(RideSettlementConstants.MONEY_SCALE), scaled);
    }

    private static RideFareSplit stored(RideRequestEntity ride) {
        BigDecimal fee = ride.getPlatformFee() == null ? BigDecimal.ZERO : ride.getPlatformFee();
        return new RideFareSplit(fee.add(ride.getDriverShare()), fee, ride.getDriverShare(), ride.getFeePlanId(), ride.getFeePlanVersion());
    }
}
