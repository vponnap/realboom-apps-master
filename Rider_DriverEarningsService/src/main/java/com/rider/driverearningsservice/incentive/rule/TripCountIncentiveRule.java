package com.rider.driverearningsservice.incentive.rule;

import com.rider.driverearningsservice.incentive.IncentiveConstants;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/** Ported verbatim (same thresholds/bonuses) from Rider_BookingsAPI's TripCountIncentiveRule. */
@Component
public class TripCountIncentiveRule implements IncentiveRule {

    @Override
    public String getRuleName() {
        return IncentiveConstants.RULE_TRIP_COUNT;
    }

    @Override
    public String getDescription() {
        return "Bonus for completing 10/20/30 trips per week";
    }

    @Override
    public boolean isEligible(DriverIncentiveContext ctx) {
        return ctx.tripsThisWeek() >= IncentiveConstants.TRIP_COUNT_TIER_1_TRIPS;
    }

    @Override
    public BigDecimal calculateBonus(DriverIncentiveContext ctx) {
        int trips = ctx.tripsThisWeek();
        if (trips >= IncentiveConstants.TRIP_COUNT_TIER_3_TRIPS) {
            return IncentiveConstants.TRIP_COUNT_TIER_3_BONUS;
        } else if (trips >= IncentiveConstants.TRIP_COUNT_TIER_2_TRIPS) {
            return IncentiveConstants.TRIP_COUNT_TIER_2_BONUS;
        } else if (trips >= IncentiveConstants.TRIP_COUNT_TIER_1_TRIPS) {
            return IncentiveConstants.TRIP_COUNT_TIER_1_BONUS;
        }
        return IncentiveConstants.NO_BONUS;
    }
}
