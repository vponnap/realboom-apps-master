package com.rider.driverearningsservice.incentive.rule;

import org.springframework.stereotype.Component;

import java.util.List;

/** Ported from Rider_BookingsAPI's driver/incentive/IncentiveRuleRegistry.java. */
@Component
public class IncentiveRuleRegistry {

    private final List<IncentiveRule> rules;

    public IncentiveRuleRegistry(List<IncentiveRule> rules) {
        this.rules = rules;
    }

    public List<IncentiveRule> getRules() {
        return rules;
    }
}
