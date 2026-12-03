package com.rider.driverearningsservice.incentive.rule;

import com.rider.driverearningsservice.incentive.IncentiveConstants;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/** Ported verbatim (same threshold/bonus) from Rider_BookingsAPI's HighRatingIncentiveRule. */
@Component
public class HighRatingIncentiveRule implements IncentiveRule {

    @Override
    public String getRuleName() {
        return IncentiveConstants.RULE_HIGH_RATING;
    }

    @Override
    public String getDescription() {
        return "Bonus for maintaining 4.8+ rating";
    }

    @Override
    public boolean isEligible(DriverIncentiveContext ctx) {
        return ctx.averageRating() >= IncentiveConstants.HIGH_RATING_THRESHOLD;
    }

    @Override
    public BigDecimal calculateBonus(DriverIncentiveContext ctx) {
        return IncentiveConstants.HIGH_RATING_BONUS;
    }
}
