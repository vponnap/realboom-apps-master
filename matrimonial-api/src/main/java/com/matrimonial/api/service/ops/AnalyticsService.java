package com.matrimonial.api.service.ops;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Refund;
import com.matrimonial.api.dto.AnalyticsSummaryResponse;
import com.matrimonial.api.repository.BlockRepository;
import com.matrimonial.api.repository.FavoriteRepository;
import com.matrimonial.api.repository.InterestRepository;
import com.matrimonial.api.repository.MessageRepository;
import com.matrimonial.api.repository.MutualMatchRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.repository.ProfileViewRepository;
import com.matrimonial.api.repository.RefundRepository;
import com.matrimonial.api.repository.ReferralRepository;
import com.matrimonial.api.repository.ReportRepository;
import com.matrimonial.api.repository.SubscriptionRepository;
import com.matrimonial.api.repository.SuccessStoryRepository;
import com.matrimonial.api.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Basic ops-facing metrics computed directly over existing repositories via simple
 * Spring Data count queries - no new domain model, no time-series/charting, just current
 * totals. Revisit with a richer model only if a real reporting need shows up.
 */
@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final InterestRepository interestRepository;
    private final MutualMatchRepository mutualMatchRepository;
    private final MessageRepository messageRepository;
    private final ReportRepository reportRepository;
    private final ReferralRepository referralRepository;
    private final FavoriteRepository favoriteRepository;
    private final ProfileViewRepository profileViewRepository;
    private final SuccessStoryRepository successStoryRepository;
    private final BlockRepository blockRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final RefundRepository refundRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;
    private final OrganizationAnalytics organizationAnalytics;

    public AnalyticsSummaryResponse getSummary() {
        // Staff of an organization see that organization's figures only; a trusted service sees the whole platform.
        var restricted = organizationVisibility.restrictedTenant();
        if (restricted.isPresent()) {
            return organizationAnalytics.summary(restricted.get(), organizationVisibility.callerFranchises());
        }
        List<Refund> refunds = refundRepository.findAll();
        // The database sum of no rows is null: an empty platform has collected zero, not "unknown".
        BigDecimal grossCollected = java.util.Objects.requireNonNullElse(
                paymentTransactionRepository.sumAmountByStatus(DomainEnums.PaymentStatus.SUCCEEDED), BigDecimal.ZERO);
        BigDecimal totalRefunded = refunds.stream()
                .filter(refund -> refund.getStatus() != DomainEnums.RefundStatus.FAILED)
                .map(Refund::getAmount)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return AnalyticsSummaryResponse.builder()
                .totalUsers(userRepository.count())
                .activeUsers(userRepository.countByAccountStatus(DomainEnums.AccountStatus.ACTIVE))
                .deactivatedUsers(userRepository.countByAccountStatus(DomainEnums.AccountStatus.DEACTIVATED))
                .deletedUsers(userRepository.countByAccountStatus(DomainEnums.AccountStatus.DELETED))
                .totalProfiles(profileRepository.count())
                .pendingReviewProfiles(profileRepository.countByReviewStatus(DomainEnums.ReviewStatus.PENDING_REVIEW))
                .approvedProfiles(profileRepository.countByReviewStatus(DomainEnums.ReviewStatus.APPROVED))
                .rejectedProfiles(profileRepository.countByReviewStatus(DomainEnums.ReviewStatus.REJECTED))
                .totalInterests(interestRepository.count())
                .pendingInterests(interestRepository.countByStatus(DomainEnums.InterestStatus.PENDING))
                .acceptedInterests(interestRepository.countByStatus(DomainEnums.InterestStatus.ACCEPTED))
                .declinedInterests(interestRepository.countByStatus(DomainEnums.InterestStatus.DECLINED))
                .activeMatches(mutualMatchRepository.countByStatus(DomainEnums.MutualMatchStatus.ACTIVE))
                .unmatchedMatches(mutualMatchRepository.countByStatus(DomainEnums.MutualMatchStatus.UNMATCHED))
                .totalMessages(messageRepository.count())
                .pendingReports(reportRepository.findByStatus(DomainEnums.ReportStatus.PENDING).size())
                .actionedReports(reportRepository.findByStatus(DomainEnums.ReportStatus.ACTIONED).size())
                .dismissedReports(reportRepository.findByStatus(DomainEnums.ReportStatus.DISMISSED).size())
                .totalReferrals(referralRepository.count())
                .totalFavorites(favoriteRepository.count())
                .totalProfileViews(profileViewRepository.count())
                .pendingSuccessStories(successStoryRepository.findByStatus(DomainEnums.ReviewStatus.PENDING_REVIEW).size())
                .approvedSuccessStories(successStoryRepository.findByStatus(DomainEnums.ReviewStatus.APPROVED).size())
                .rejectedSuccessStories(successStoryRepository.findByStatus(DomainEnums.ReviewStatus.REJECTED).size())
                .totalActiveBlocks(blockRepository.count())
                .grossCollected(Money.of(grossCollected, OpsConstants.REPORTING_CURRENCY))
                .totalRefunded(Money.of(totalRefunded, OpsConstants.REPORTING_CURRENCY))
                .netCollected(Money.of(grossCollected.subtract(totalRefunded), OpsConstants.REPORTING_CURRENCY))
                .succeededPayments(paymentTransactionRepository.countByStatus(DomainEnums.PaymentStatus.SUCCEEDED))
                .pendingPayments(paymentTransactionRepository.countByStatus(DomainEnums.PaymentStatus.PENDING))
                .failedPayments(paymentTransactionRepository.countByStatus(DomainEnums.PaymentStatus.FAILED))
                .refundedPayments(refunds.size())
                .activeSubscriptions(activeSubscriptions())
                .build();
    }

    /**
     * Counted the same way SubscriptionService decides entitlement - ACTIVE *and* not yet
     * expired - rather than by status alone, which would report subscriptions that lapsed
     * without anything having flipped their status.
     */
    private long activeSubscriptions() {
        Instant now = Instant.now();
        return subscriptionRepository.findByStatus(DomainEnums.SubscriptionStatus.ACTIVE).stream()
                // A subscription without an expiry date is not counted as active (and does not break the summary).
                .filter(sub -> sub.getExpiresAt() != null && sub.getExpiresAt().isAfter(now))
                .count();
    }
}
