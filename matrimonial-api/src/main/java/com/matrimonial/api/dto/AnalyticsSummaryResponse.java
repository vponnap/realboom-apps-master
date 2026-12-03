package com.matrimonial.api.dto;


import com.matrimonial.api.util.Money;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;


@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AnalyticsSummaryResponse {
    private long totalUsers;
    private long activeUsers;
    private long deactivatedUsers;
    private long deletedUsers;

    private long totalProfiles;
    private long pendingReviewProfiles;
    private long approvedProfiles;
    private long rejectedProfiles;

    private long totalInterests;
    private long pendingInterests;
    private long acceptedInterests;
    private long declinedInterests;

    private long activeMatches;
    private long unmatchedMatches;

    private long totalMessages;

    private long pendingReports;
    private long actionedReports;
    private long dismissedReports;

    private long totalReferrals;

    private long totalFavorites;

    private long totalProfileViews;

    private long pendingSuccessStories;
    private long approvedSuccessStories;
    private long rejectedSuccessStories;

    private long totalActiveBlocks;

    /**
     * Money, which this summary previously had none of. grossCollected is the sum of every
     * SUCCEEDED payment and netCollected takes refunds off it - reported separately rather
     * than only netted, because "we took 50,000 and gave 8,000 back" and "we took 42,000" are
     * very different facts about the business.
     */
    private Money grossCollected;
    private Money totalRefunded;
    private Money netCollected;

    private long succeededPayments;
    private long pendingPayments;
    private long failedPayments;
    private long refundedPayments;

    private long activeSubscriptions;
}
