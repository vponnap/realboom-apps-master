package com.matrimonial.api.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

/**
 * The member journey as a funnel, over a date range.
 *
 * Each stage counts the members who reached it, measured against the *cohort that signed up in
 * the range* - not against everything in the database - so "40% of last month's signups paid"
 * is a question this can actually answer.
 */
@Data
@Builder
public class AnalyticsFunnelResponse {

    private Instant from;
    private Instant to;

    private List<Stage> stages;

    @Data
    @Builder
    public static class Stage {
        private String key;
        private String label;
        private long count;
        /** Percentage of the immediately preceding stage, 0-100; null for the first stage. */
        private Double conversionFromPrevious;
        /** Percentage of the first stage, 0-100. */
        private double conversionFromStart;
    }
}
