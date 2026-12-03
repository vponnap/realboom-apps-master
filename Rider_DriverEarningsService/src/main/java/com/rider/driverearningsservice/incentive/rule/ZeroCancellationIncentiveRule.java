package com.rider.driverearningsservice.incentive.rule;

import com.rider.driverearningsservice.incentive.IncentiveConstants;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Ported verbatim (same threshold/bonus) from Rider_BookingsAPI's
 * ZeroCancellationIncentiveRule. Only the CONTEXT's tripsWithoutCancellation field changed
 * (now a real streak — see DriverIncentiveContext's javadoc); this rule's own logic is
 * unchanged.
 */
@Component
public class ZeroCancellationIncentiveRule implements IncentiveRule {

    @Override
    public String getRuleName() {
        return IncentiveConstants.RULE_ZERO_CANCELLATION;
    }

    @Override
    public String getDescription() {
        return "Bonus for 20 consecutive trips without cancellation";
    }

    @Override
    public boolean isEligible(DriverIncentiveContext ctx) {
        return ctx.tripsWithoutCancellation() >= IncentiveConstants.ZERO_CANCELLATION_STREAK;
    }

    @Override
    public BigDecimal calculateBonus(DriverIncentiveContext ctx) {
        return IncentiveConstants.ZERO_CANCELLATION_BONUS;
    }
}
