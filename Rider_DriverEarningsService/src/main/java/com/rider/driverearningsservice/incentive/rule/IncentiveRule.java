package com.rider.driverearningsservice.incentive.rule;

import java.math.BigDecimal;

/** Ported from Rider_BookingsAPI's driver/incentive/IncentiveRule.java. */
public interface IncentiveRule {
    String getRuleName();
    String getDescription();
    boolean isEligible(DriverIncentiveContext ctx);
    BigDecimal calculateBonus(DriverIncentiveContext ctx);
}
