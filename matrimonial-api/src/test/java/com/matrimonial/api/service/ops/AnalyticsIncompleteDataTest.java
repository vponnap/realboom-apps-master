package com.matrimonial.api.service.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Refund;
import com.matrimonial.api.domain.Subscription;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.AnalyticsSummaryResponse;
import com.matrimonial.api.repository.AuditLogRepository;
import com.matrimonial.api.repository.BlockRepository;
import com.matrimonial.api.repository.FavoriteRepository;
import com.matrimonial.api.repository.InterestRepository;
import com.matrimonial.api.repository.MessageRepository;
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
import com.matrimonial.api.service.identity.OrganizationVisibility;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The ops analytics endpoints must answer with zeros, not a 500, when the data is empty or incomplete: a platform with no members,
 * no plans and no payments yet, or rows that have no amount or no expiry date. Each case below is a row shape that used to throw.
 */
class AnalyticsIncompleteDataTest {

    private static final Instant NOW = Instant.parse("2026-11-07T04:00:00Z");

    private final UserRepository userRepository = mock(UserRepository.class);
    private final ProfileRepository profileRepository = mock(ProfileRepository.class);
    private final InterestRepository interestRepository = mock(InterestRepository.class);
    private final MutualMatchRepository mutualMatchRepository = mock(MutualMatchRepository.class);
    private final MessageRepository messageRepository = mock(MessageRepository.class);
    private final ReportRepository reportRepository = mock(ReportRepository.class);
    private final ReferralRepository referralRepository = mock(ReferralRepository.class);
    private final FavoriteRepository favoriteRepository = mock(FavoriteRepository.class);
    private final ProfileViewRepository profileViewRepository = mock(ProfileViewRepository.class);
    private final SuccessStoryRepository successStoryRepository = mock(SuccessStoryRepository.class);
    private final BlockRepository blockRepository = mock(BlockRepository.class);
    private final PaymentTransactionRepository paymentRepository = mock(PaymentTransactionRepository.class);
    private final RefundRepository refundRepository = mock(RefundRepository.class);
    private final SubscriptionRepository subscriptionRepository = mock(SubscriptionRepository.class);
    private final AuditLogRepository auditLogRepository = mock(AuditLogRepository.class);
    private final OrganizationVisibility visibility = mock(OrganizationVisibility.class);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private AnalyticsService analyticsService;
    private OrganizationAnalytics organizationAnalytics;
    private AnalyticsRangeService rangeService;

    @BeforeEach
    void setUp() {
        // A Spring Data page query never answers null; the mock must answer an empty page like the real repository.
        when(profileViewRepository.findByViewedProfileId(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(org.springframework.data.domain.Page.empty());
        organizationAnalytics = new OrganizationAnalytics(userRepository, profileRepository, interestRepository, mutualMatchRepository,
                reportRepository, referralRepository, favoriteRepository, profileViewRepository, successStoryRepository, blockRepository,
                paymentRepository, refundRepository, subscriptionRepository, clock);
        analyticsService = new AnalyticsService(userRepository, profileRepository, interestRepository, mutualMatchRepository,
                messageRepository, reportRepository, referralRepository, favoriteRepository, profileViewRepository,
                successStoryRepository, blockRepository, paymentRepository, refundRepository, subscriptionRepository, visibility,
                organizationAnalytics);
        rangeService = new AnalyticsRangeService(userRepository, profileRepository, interestRepository, mutualMatchRepository,
                messageRepository, paymentRepository, refundRepository, reportRepository, subscriptionRepository, auditLogRepository,
                visibility, clock);
        when(visibility.restrictedTenant()).thenReturn(Optional.empty());
        when(visibility.callerFranchises()).thenReturn(List.of());
    }

    // ---- summary, for a trusted service (the whole platform) -----------------------------------------------------------

    @Test
    void theWholePlatformSummaryOfAnEmptyPlatformIsAllZeros() {
        AnalyticsSummaryResponse summary = analyticsService.getSummary();

        assertThat(summary.getTotalUsers()).isZero();
        assertThat(summary.getActiveSubscriptions()).isZero();
        assertThat(summary.getGrossCollected().value()).isEqualByComparingTo("0");
        assertThat(summary.getNetCollected().value()).isEqualByComparingTo("0");
    }

    @Test
    void aNullPaymentTotalAndARefundWithoutAnAmountDoNotBreakTheSummary() {
        when(paymentRepository.sumAmountByStatus(DomainEnums.PaymentStatus.SUCCEEDED)).thenReturn(null);
        when(refundRepository.findAll()).thenReturn(List.of(Refund.builder().status(DomainEnums.RefundStatus.SUCCEEDED).amount(null).build()));

        AnalyticsSummaryResponse summary = analyticsService.getSummary();

        assertThat(summary.getGrossCollected().value()).isEqualByComparingTo("0");
        assertThat(summary.getTotalRefunded().value()).isEqualByComparingTo("0");
        assertThat(summary.getNetCollected().value()).isEqualByComparingTo("0");
    }

    @Test
    void anActiveSubscriptionWithoutAnExpiryDateIsNotCountedAndDoesNotBreakTheSummary() {
        when(subscriptionRepository.findByStatus(DomainEnums.SubscriptionStatus.ACTIVE))
                .thenReturn(List.of(Subscription.builder().expiresAt(null).build(),
                        Subscription.builder().expiresAt(Instant.now().plusSeconds(3600)).build()));

        assertThatCode(() -> analyticsService.getSummary()).doesNotThrowAnyException();
        assertThat(analyticsService.getSummary().getActiveSubscriptions()).isEqualTo(1);
    }

    // ---- summary, for an organization's staff ---------------------------------------------------------------------------

    @Test
    void anOrganizationWithNoMembersGetsAnAllZeroSummary() {
        when(visibility.restrictedTenant()).thenReturn(Optional.of("default"));

        AnalyticsSummaryResponse summary = analyticsService.getSummary();

        assertThat(summary.getTotalUsers()).isZero();
        assertThat(summary.getTotalProfiles()).isZero();
        assertThat(summary.getNetCollected().value()).isEqualByComparingTo("0");
    }

    @Test
    void aMembersSubscriptionWithoutAnExpiryDateDoesNotBreakTheOrganizationSummary() {
        when(visibility.restrictedTenant()).thenReturn(Optional.of("default"));
        when(userRepository.findByAccountStatus(DomainEnums.AccountStatus.ACTIVE))
                .thenReturn(List.of(User.builder().id("u1").tenantId("default").build()));
        when(profileRepository.findByReviewStatus(DomainEnums.ReviewStatus.APPROVED))
                .thenReturn(List.of(Profile.builder().id("p1").userId("u1").build()));
        when(subscriptionRepository.findByStatus(DomainEnums.SubscriptionStatus.ACTIVE))
                .thenReturn(List.of(Subscription.builder().profileId("p1").expiresAt(null).build()));
        when(paymentRepository.findByProfileIdOrderByCreatedAtDesc("p1")).thenReturn(List.of(
                PaymentTransaction.builder().status(DomainEnums.PaymentStatus.SUCCEEDED).amount(null).build()));

        AnalyticsSummaryResponse summary = analyticsService.getSummary();

        assertThat(summary.getTotalUsers()).isEqualTo(1);
        assertThat(summary.getActiveSubscriptions()).isZero();
        assertThat(summary.getGrossCollected().value()).isEqualByComparingTo("0");
    }

    // ---- the range endpoints, on an empty platform ----------------------------------------------------------------------

    @Test
    void everyRangeEndpointAnswersOnAnEmptyPlatformForTheWholePlatformAndForAnOrganization() {
        for (boolean restricted : new boolean[] {false, true}) {
            when(visibility.restrictedTenant()).thenReturn(restricted ? Optional.of("default") : Optional.empty());

            assertThatCode(() -> rangeService.timeSeries(null, null, null)).doesNotThrowAnyException();
            assertThatCode(() -> rangeService.funnel(null, null)).doesNotThrowAnyException();
            assertThatCode(() -> rangeService.opsPerformance(null, null)).doesNotThrowAnyException();
            assertThatCode(() -> rangeService.revenue(null, null)).doesNotThrowAnyException();
            assertThatCode(() -> rangeService.demographics()).doesNotThrowAnyException();
        }
    }

    @Test
    void theRevenueOfAnEmptyPlatformIsZeroNotMissing() {
        var revenue = rangeService.revenue(null, null);

        assertThat(revenue.getGrossCollected().value()).isEqualByComparingTo("0");
        assertThat(revenue.getNetCollected().value()).isEqualByComparingTo("0");
    }
}
