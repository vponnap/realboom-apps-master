package com.matrimonial.api.service.ops;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Interest;
import com.matrimonial.api.domain.MutualMatch;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Refund;
import com.matrimonial.api.domain.Subscription;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.AnalyticsSummaryResponse;
import com.matrimonial.api.repository.BlockRepository;
import com.matrimonial.api.repository.FavoriteRepository;
import com.matrimonial.api.repository.InterestRepository;
import com.matrimonial.api.repository.MutualMatchRepository;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ProfileViewRepository;
import com.matrimonial.api.repository.RefundRepository;
import com.matrimonial.api.repository.ReferralRepository;
import com.matrimonial.api.repository.ReportRepository;
import com.matrimonial.api.repository.SubscriptionRepository;
import com.matrimonial.api.repository.SuccessStoryRepository;
import com.matrimonial.api.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The analytics summary of one organization: the same figures as the platform summary, counted only over the members of that
 * organization. Every figure is built from the organization's own members and their profiles, so another organization's activity
 * never shows up. Message counts are not kept per member, so {@code totalMessages} is 0 here. The result is kept for a minute per
 * organization because it is built from per-member lookups.
 */
@Service
@RequiredArgsConstructor
public class OrganizationAnalytics {

    private record Cached(Instant at, AnalyticsSummaryResponse summary) {
    }

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final InterestRepository interestRepository;
    private final MutualMatchRepository mutualMatchRepository;
    private final ReportRepository reportRepository;
    private final ReferralRepository referralRepository;
    private final FavoriteRepository favoriteRepository;
    private final ProfileViewRepository profileViewRepository;
    private final SuccessStoryRepository successStoryRepository;
    private final BlockRepository blockRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final RefundRepository refundRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final Clock clock;

    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    /** @param tenant the organization ("" for accounts that have none) */
    public AnalyticsSummaryResponse summary(String tenant) {
        return summary(tenant, List.of());
    }

    /**
     * As above, and when {@code franchiseIds} is not empty only the customers of those franchises are counted (a franchise person
     * sees the figures of their own customers, never the whole organization's).
     */
    public AnalyticsSummaryResponse summary(String tenant, List<String> franchiseIds) {
        String key = franchiseIds.isEmpty() ? tenant : tenant + OpsConstants.ANALYTICS_KEY_SEPARATOR + String.join(",", franchiseIds.stream().sorted().toList());
        Cached cached = cache.get(key);
        Instant now = clock.instant();
        if (cached != null && cached.at().plusMillis(OpsConstants.ANALYTICS_CACHE_MILLIS).isAfter(now)) {
            return cached.summary();
        }
        AnalyticsSummaryResponse built = build(tenant, franchiseIds, now);
        cache.put(key, new Cached(now, built));
        return built;
    }

    private AnalyticsSummaryResponse build(String tenant, List<String> franchiseIds, Instant now) {
        // The members of this organization, by account status.
        Map<DomainEnums.AccountStatus, Long> usersByStatus = new ConcurrentHashMap<>();
        Set<String> memberIds = new HashSet<>();
        for (DomainEnums.AccountStatus status : DomainEnums.AccountStatus.values()) {
            List<User> inOrganization = userRepository.findByAccountStatus(status).stream()
                    .filter(user -> Objects.equals(tenant, user.getTenantId() == null ? "" : user.getTenantId().trim()))
                    .filter(user -> franchiseIds.isEmpty() || franchiseIds.contains(user.getFranchiseId()))
                    .toList();
            usersByStatus.put(status, (long) inOrganization.size());
            inOrganization.forEach(user -> memberIds.add(user.getId()));
        }
        long totalUsers = usersByStatus.values().stream().mapToLong(Long::longValue).sum();

        // Their profiles.
        Map<DomainEnums.ReviewStatus, Long> profilesByStatus = new ConcurrentHashMap<>();
        Set<String> profileIds = new HashSet<>();
        for (DomainEnums.ReviewStatus status : DomainEnums.ReviewStatus.values()) {
            List<Profile> mine = profileRepository.findByReviewStatus(status).stream()
                    .filter(profile -> memberIds.contains(profile.getUserId()))
                    .toList();
            profilesByStatus.put(status, (long) mine.size());
            mine.forEach(profile -> profileIds.add(profile.getId()));
        }

        long[] interests = new long[DomainEnums.InterestStatus.values().length];
        for (DomainEnums.InterestStatus status : DomainEnums.InterestStatus.values()) {
            interests[status.ordinal()] = interestRepository.findByStatus(status).stream()
                    .filter((Interest interest) -> profileIds.contains(interest.getSenderProfileId())).count();
        }

        Set<String> countedMatches = new HashSet<>();
        long activeMatches = 0;
        long unmatched = 0;
        long referrals = 0;
        long favorites = 0;
        long views = 0;
        long blocks = 0;
        BigDecimal gross = BigDecimal.ZERO;
        int succeeded = 0;
        int pendingPayments = 0;
        int failedPayments = 0;
        for (String profileId : profileIds) {
            for (MutualMatch match : mutualMatchRepository.findByProfileAIdOrProfileBId(profileId, profileId)) {
                if (countedMatches.add(match.getId())) {
                    if (match.getStatus() == DomainEnums.MutualMatchStatus.ACTIVE) {
                        activeMatches++;
                    } else {
                        unmatched++;
                    }
                }
            }
            referrals += referralRepository.findByReferrerProfileId(profileId).size();
            favorites += favoriteRepository.findByProfileId(profileId).size();
            views += profileViewRepository.findByViewedProfileId(profileId, PageRequest.of(0, 1)).getTotalElements();
            blocks += blockRepository.findByBlockerProfileId(profileId).size();
            for (PaymentTransaction payment : paymentTransactionRepository.findByProfileIdOrderByCreatedAtDesc(profileId)) {
                if (payment.getStatus() == DomainEnums.PaymentStatus.SUCCEEDED) {
                    succeeded++;
                    gross = gross.add(payment.getAmount() == null ? BigDecimal.ZERO : payment.getAmount());
                } else if (payment.getStatus() == DomainEnums.PaymentStatus.PENDING) {
                    pendingPayments++;
                } else if (payment.getStatus() == DomainEnums.PaymentStatus.FAILED) {
                    failedPayments++;
                }
            }
        }

        List<Refund> refunds = refundRepository.findAll().stream().filter(refund -> profileIds.contains(refund.getProfileId())).toList();
        BigDecimal refunded = refunds.stream().filter(refund -> refund.getStatus() != DomainEnums.RefundStatus.FAILED)
                .map(Refund::getAmount).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        long activeSubscriptions = subscriptionRepository.findByStatus(DomainEnums.SubscriptionStatus.ACTIVE).stream()
                .filter((Subscription sub) -> profileIds.contains(sub.getProfileId())
                        && sub.getExpiresAt() != null && sub.getExpiresAt().isAfter(now)).count();

        return AnalyticsSummaryResponse.builder()
                .totalUsers(totalUsers)
                .activeUsers(usersByStatus.getOrDefault(DomainEnums.AccountStatus.ACTIVE, 0L))
                .deactivatedUsers(usersByStatus.getOrDefault(DomainEnums.AccountStatus.DEACTIVATED, 0L))
                .deletedUsers(usersByStatus.getOrDefault(DomainEnums.AccountStatus.DELETED, 0L))
                .totalProfiles(profileIds.size())
                .pendingReviewProfiles(profilesByStatus.getOrDefault(DomainEnums.ReviewStatus.PENDING_REVIEW, 0L))
                .approvedProfiles(profilesByStatus.getOrDefault(DomainEnums.ReviewStatus.APPROVED, 0L))
                .rejectedProfiles(profilesByStatus.getOrDefault(DomainEnums.ReviewStatus.REJECTED, 0L))
                .totalInterests(interests[0] + interests[1] + interests[2])
                .pendingInterests(interests[DomainEnums.InterestStatus.PENDING.ordinal()])
                .acceptedInterests(interests[DomainEnums.InterestStatus.ACCEPTED.ordinal()])
                .declinedInterests(interests[DomainEnums.InterestStatus.DECLINED.ordinal()])
                .activeMatches(activeMatches)
                .unmatchedMatches(unmatched)
                .totalMessages(0)
                .pendingReports(reportsOf(DomainEnums.ReportStatus.PENDING, profileIds))
                .actionedReports(reportsOf(DomainEnums.ReportStatus.ACTIONED, profileIds))
                .dismissedReports(reportsOf(DomainEnums.ReportStatus.DISMISSED, profileIds))
                .totalReferrals(referrals)
                .totalFavorites(favorites)
                .totalProfileViews(views)
                .pendingSuccessStories(storiesOf(DomainEnums.ReviewStatus.PENDING_REVIEW, profileIds))
                .approvedSuccessStories(storiesOf(DomainEnums.ReviewStatus.APPROVED, profileIds))
                .rejectedSuccessStories(storiesOf(DomainEnums.ReviewStatus.REJECTED, profileIds))
                .totalActiveBlocks(blocks)
                .grossCollected(Money.of(gross, OpsConstants.REPORTING_CURRENCY))
                .totalRefunded(Money.of(refunded, OpsConstants.REPORTING_CURRENCY))
                .netCollected(Money.of(gross.subtract(refunded), OpsConstants.REPORTING_CURRENCY))
                .succeededPayments(succeeded)
                .pendingPayments(pendingPayments)
                .failedPayments(failedPayments)
                .refundedPayments(refunds.size())
                .activeSubscriptions(activeSubscriptions)
                .build();
    }

    private long reportsOf(DomainEnums.ReportStatus status, Set<String> profileIds) {
        return reportRepository.findByStatus(status).stream().filter(report -> profileIds.contains(report.getReportedProfileId())).count();
    }

    private long storiesOf(DomainEnums.ReviewStatus status, Set<String> profileIds) {
        return successStoryRepository.findByStatus(status).stream().filter(story -> profileIds.contains(story.getSubmitterProfileId())).count();
    }
}
