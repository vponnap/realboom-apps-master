package com.matrimonial.api.dto;


import com.matrimonial.api.util.Money;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

/**
 * Revenue with its shape, not just its total: where it came from, what it was for, and how much
 * of it came back. Gross and refunds are always reported alongside net - "took 50,000, gave 8,000
 * back" and "took 42,000" are different facts about the business.
 */
@Data
@Builder
public class AnalyticsRevenueResponse {

    private Instant from;
    private Instant to;

    private Money grossCollected;
    private Money totalRefunded;
    private Money netCollected;

    /** Successful payments in the range, and what the average one was worth. */
    private long succeededCount;
    private Money averageTransactionValue;

    private List<Breakdown> byGateway;
    private List<Breakdown> byProductType;

    private long activeSubscriptions;
    /** Active today, expiring inside the next 30 days - the renewal conversation ops should be having. */
    private long subscriptionsExpiringIn30Days;

    @Data
    @Builder
    public static class Breakdown {
        private String key;
        private Money gross;
        private Money refunded;
        private Money net;
        private long succeeded;
        private long failed;
        /** Succeeded / (succeeded + failed) as a percentage, 0-100; null when nothing was attempted. */
        private Double successRate;
    }
}
