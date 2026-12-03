package com.matrimonial.api.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/** The figures at the top of the Ops plans screen: how many plans there are and how many members are on them. */
@Data
@Builder
public class SubscriptionPlanSummaryResponse {
    private int totalPlans;
    private int activePlans;
    /** Members with a running subscription (of the caller's organization). */
    private int activeMembers;
    /** Of those, how many end within {@link #expiringWithinDays} days. */
    private int expiringSoon;
    private int expiringWithinDays;
    private List<PlanMembers> perPlan;

    @Data
    @Builder
    public static class PlanMembers {
        private String planId;
        private int activeMembers;
        private int expiringSoon;
    }
}
