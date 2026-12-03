package com.rider.workflowservice.dto;

import java.util.Date;
import java.util.List;

/**
 * How the approval workflows are doing over a period: volumes, how long each step takes and how often it misses
 * its SLA, what each reviewer has decided, and what is waiting now.
 *
 * @param truncated true when the period held more finished tasks than one report reads, so figures cover the newest ones
 */
public record WorkflowReport(
        Date from,
        Date to,
        boolean truncated,
        Totals totals,
        List<StepStats> steps,
        List<ReviewerStats> reviewers,
        List<OpenStepStats> open
) {

    /** Requests started and finished in the period, how they ended, and the tasks open right now. */
    public record Totals(long started, long finished, long approved, long rejected, long returned,
                         long openTasks, long overdueOpenTasks) {
    }

    /** Tasks completed in the period, per step. {@code withSla} had a deadline; {@code breached} finished after it. */
    public record StepStats(String processKey, String taskKey, String taskName, long completed,
                            long avgDurationMillis, long maxDurationMillis, long withSla, long breached) {
    }

    /** Tasks completed in the period, per person. {@code userId} is null for tasks nobody is recorded against. */
    public record ReviewerStats(String userId, long completed, long approved, long rejected,
                                long avgDurationMillis, long breached) {
    }

    /** Tasks open now, per step. {@code oldestAgeMillis} is how long the longest-waiting one has been open. */
    public record OpenStepStats(String processKey, String taskKey, String taskName, long open, long overdue,
                                long oldestAgeMillis) {
    }
}
