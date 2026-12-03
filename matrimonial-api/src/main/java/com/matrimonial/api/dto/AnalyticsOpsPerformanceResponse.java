package com.matrimonial.api.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

/** "Is the team keeping up, and who is carrying the load" - decisions made, and what's still waiting. */
@Data
@Builder
public class AnalyticsOpsPerformanceResponse {

    private Instant from;
    private Instant to;

    private List<Reviewer> reviewers;
    private List<Queue> queues;

    @Data
    @Builder
    public static class Reviewer {
        private String opsUserId;
        /** Email, or the raw id when the account no longer exists (a deactivated reviewer's past work still counts). */
        private String email;
        private long profilesApproved;
        private long profilesRejected;
        private long reportsActioned;
        private long reportsDismissed;
        private long successStoriesReviewed;
        private long paymentInterventions;
        private long totalDecisions;
    }

    @Data
    @Builder
    public static class Queue {
        private String key;
        private String label;
        private long pending;
        /** When the oldest still-waiting item arrived - null when the queue is empty. */
        private Instant oldestPendingSince;
        /**
         * Median wall-clock minutes from arrival to decision, over decisions made in the range.
         * Null when nothing was decided in the range. Median, not mean, so one holiday weekend
         * doesn't make a healthy queue look broken.
         */
        private Long medianDecisionMinutes;
    }
}
