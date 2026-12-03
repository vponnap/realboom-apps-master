package com.matrimonial.api.service.ops;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Interest;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.AnalyticsSummaryResponse;
import com.matrimonial.api.repository.BlockRepository;
import com.matrimonial.api.repository.FavoriteRepository;
import com.matrimonial.api.repository.InterestRepository;
import com.matrimonial.api.repository.MutualMatchRepository;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ProfileViewRepository;
import com.matrimonial.api.repository.ReferralRepository;
import com.matrimonial.api.repository.RefundRepository;
import com.matrimonial.api.repository.ReportRepository;
import com.matrimonial.api.repository.SubscriptionRepository;
import com.matrimonial.api.repository.SuccessStoryRepository;
import com.matrimonial.api.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** An organization's analytics count only that organization's members and what they did. */
class OrganizationAnalyticsTest {
    private final UserRepository users = mock(UserRepository.class);
    private final ProfileRepository profiles = mock(ProfileRepository.class);
    private final InterestRepository interests = mock(InterestRepository.class);
    private final MutualMatchRepository matches = mock(MutualMatchRepository.class);
    private final ProfileViewRepository views = mock(ProfileViewRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-10-17T10:00:00Z"), ZoneOffset.UTC);
    private final OrganizationAnalytics analytics = new OrganizationAnalytics(users, profiles, interests, matches,
            mock(ReportRepository.class), mock(ReferralRepository.class), mock(FavoriteRepository.class), views,
            mock(SuccessStoryRepository.class), mock(BlockRepository.class), mock(PaymentTransactionRepository.class),
            mock(RefundRepository.class), mock(SubscriptionRepository.class), clock);

    private static User user(String id, String tenant) {
        return User.builder().id(id).tenantId(tenant).build();
    }

    private static Profile profile(String id, String userId) {
        return Profile.builder().id(id).userId(userId).build();
    }

    @Test
    void onlyTheOrganizationsMembersProfilesAndInterestsAreCounted() {
        when(users.findByAccountStatus(DomainEnums.AccountStatus.ACTIVE)).thenReturn(List.of(user("a1", "org-a"), user("a2", "org-a"), user("b1", "org-b")));
        when(users.findByAccountStatus(DomainEnums.AccountStatus.DEACTIVATED)).thenReturn(List.of(user("a3", "org-a")));
        for (DomainEnums.AccountStatus status : DomainEnums.AccountStatus.values()) {
            if (status != DomainEnums.AccountStatus.ACTIVE && status != DomainEnums.AccountStatus.DEACTIVATED) {
                when(users.findByAccountStatus(status)).thenReturn(List.of());
            }
        }
        when(profiles.findByReviewStatus(DomainEnums.ReviewStatus.APPROVED)).thenReturn(List.of(profile("pa1", "a1"), profile("pb1", "b1")));
        when(profiles.findByReviewStatus(DomainEnums.ReviewStatus.PENDING_REVIEW)).thenReturn(List.of(profile("pa2", "a2")));
        when(profiles.findByReviewStatus(DomainEnums.ReviewStatus.REJECTED)).thenReturn(List.of());
        when(interests.findByStatus(DomainEnums.InterestStatus.PENDING)).thenReturn(List.of(
                Interest.builder().senderProfileId("pa1").build(), Interest.builder().senderProfileId("pb1").build()));
        when(interests.findByStatus(DomainEnums.InterestStatus.ACCEPTED)).thenReturn(List.of());
        when(interests.findByStatus(DomainEnums.InterestStatus.DECLINED)).thenReturn(List.of());
        when(matches.findByProfileAIdOrProfileBId(anyString(), anyString())).thenReturn(List.of());
        when(views.findByViewedProfileId(anyString(), any())).thenReturn(Page.empty());

        AnalyticsSummaryResponse summary = analytics.summary("org-a");

        assertThat(summary.getTotalUsers()).isEqualTo(3);
        assertThat(summary.getActiveUsers()).isEqualTo(2);
        assertThat(summary.getDeactivatedUsers()).isEqualTo(1);
        assertThat(summary.getTotalProfiles()).isEqualTo(2);
        assertThat(summary.getApprovedProfiles()).isEqualTo(1);
        assertThat(summary.getPendingReviewProfiles()).isEqualTo(1);
        assertThat(summary.getPendingInterests()).isEqualTo(1);
        assertThat(summary.getTotalMessages()).isZero();
    }

    @Test
    void theAnswerIsKeptForAMinutePerOrganization() {
        for (DomainEnums.AccountStatus status : DomainEnums.AccountStatus.values()) {
            when(users.findByAccountStatus(status)).thenReturn(List.of());
        }
        for (DomainEnums.ReviewStatus status : DomainEnums.ReviewStatus.values()) {
            when(profiles.findByReviewStatus(status)).thenReturn(List.of());
        }
        for (DomainEnums.InterestStatus status : DomainEnums.InterestStatus.values()) {
            when(interests.findByStatus(status)).thenReturn(List.of());
        }
        AnalyticsSummaryResponse first = analytics.summary("org-a");
        assertThat(analytics.summary("org-a")).isSameAs(first);
        assertThat(analytics.summary("org-b")).isNotSameAs(first);
    }
}
