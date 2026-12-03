package com.matrimonial.api.service.ops;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Report;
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
import com.matrimonial.api.repository.SubscriptionRepository;
import com.matrimonial.api.repository.ReferralRepository;
import com.matrimonial.api.repository.ReportRepository;
import com.matrimonial.api.repository.SuccessStoryRepository;
import com.matrimonial.api.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private InterestRepository interestRepository;

    @Mock
    private MutualMatchRepository mutualMatchRepository;

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private ReportRepository reportRepository;

    @Mock
    private ReferralRepository referralRepository;

    @Mock
    private FavoriteRepository favoriteRepository;

    @Mock
    private ProfileViewRepository profileViewRepository;

    @Mock
    private SuccessStoryRepository successStoryRepository;

    @Mock
    private BlockRepository blockRepository;

    @Mock
    private PaymentTransactionRepository paymentTransactionRepository;

    @Mock
    private RefundRepository refundRepository;

    @Mock
    private SubscriptionRepository subscriptionRepository;

    private AnalyticsService analyticsService;

    @BeforeEach
    void setUp() {
        analyticsService = new AnalyticsService(userRepository, profileRepository, interestRepository, mutualMatchRepository,
                messageRepository, reportRepository, referralRepository, favoriteRepository, profileViewRepository,
                successStoryRepository, blockRepository, paymentTransactionRepository, refundRepository, subscriptionRepository,
                org.mockito.Mockito.mock(com.matrimonial.api.service.identity.OrganizationVisibility.class),
                org.mockito.Mockito.mock(OrganizationAnalytics.class));
    }

    @Test
    void getSummaryAggregatesCountsAcrossAllRepositories() {
        when(userRepository.count()).thenReturn(100L);
        when(userRepository.countByAccountStatus(DomainEnums.AccountStatus.ACTIVE)).thenReturn(90L);
        when(userRepository.countByAccountStatus(DomainEnums.AccountStatus.DEACTIVATED)).thenReturn(7L);
        when(userRepository.countByAccountStatus(DomainEnums.AccountStatus.DELETED)).thenReturn(3L);

        when(profileRepository.count()).thenReturn(80L);
        when(profileRepository.countByReviewStatus(DomainEnums.ReviewStatus.PENDING_REVIEW)).thenReturn(10L);
        when(profileRepository.countByReviewStatus(DomainEnums.ReviewStatus.APPROVED)).thenReturn(65L);
        when(profileRepository.countByReviewStatus(DomainEnums.ReviewStatus.REJECTED)).thenReturn(5L);

        when(interestRepository.count()).thenReturn(200L);
        when(interestRepository.countByStatus(DomainEnums.InterestStatus.PENDING)).thenReturn(50L);
        when(interestRepository.countByStatus(DomainEnums.InterestStatus.ACCEPTED)).thenReturn(120L);
        when(interestRepository.countByStatus(DomainEnums.InterestStatus.DECLINED)).thenReturn(30L);

        when(mutualMatchRepository.countByStatus(DomainEnums.MutualMatchStatus.ACTIVE)).thenReturn(95L);
        when(mutualMatchRepository.countByStatus(DomainEnums.MutualMatchStatus.UNMATCHED)).thenReturn(4L);

        when(messageRepository.count()).thenReturn(5000L);

        Report pending = Report.builder().status(DomainEnums.ReportStatus.PENDING).build();
        Report actioned1 = Report.builder().status(DomainEnums.ReportStatus.ACTIONED).build();
        Report actioned2 = Report.builder().status(DomainEnums.ReportStatus.ACTIONED).build();
        when(reportRepository.findByStatus(DomainEnums.ReportStatus.PENDING)).thenReturn(List.of(pending));
        when(reportRepository.findByStatus(DomainEnums.ReportStatus.ACTIONED)).thenReturn(List.of(actioned1, actioned2));
        when(reportRepository.findByStatus(DomainEnums.ReportStatus.DISMISSED)).thenReturn(List.of());

        when(referralRepository.count()).thenReturn(42L);
        when(favoriteRepository.count()).thenReturn(17L);
        when(profileViewRepository.count()).thenReturn(63L);
        when(blockRepository.count()).thenReturn(8L);

        com.matrimonial.api.domain.SuccessStory pendingStory = com.matrimonial.api.domain.SuccessStory.builder()
                .status(DomainEnums.ReviewStatus.PENDING_REVIEW).build();
        com.matrimonial.api.domain.SuccessStory approvedStory1 = com.matrimonial.api.domain.SuccessStory.builder()
                .status(DomainEnums.ReviewStatus.APPROVED).build();
        com.matrimonial.api.domain.SuccessStory approvedStory2 = com.matrimonial.api.domain.SuccessStory.builder()
                .status(DomainEnums.ReviewStatus.APPROVED).build();
        when(successStoryRepository.findByStatus(DomainEnums.ReviewStatus.PENDING_REVIEW)).thenReturn(List.of(pendingStory));
        when(successStoryRepository.findByStatus(DomainEnums.ReviewStatus.APPROVED)).thenReturn(List.of(approvedStory1, approvedStory2));
        when(successStoryRepository.findByStatus(DomainEnums.ReviewStatus.REJECTED)).thenReturn(List.of());

        when(paymentTransactionRepository.sumAmountByStatus(DomainEnums.PaymentStatus.SUCCEEDED))
                .thenReturn(new java.math.BigDecimal("50000.00"));
        when(paymentTransactionRepository.countByStatus(DomainEnums.PaymentStatus.SUCCEEDED)).thenReturn(120L);
        when(paymentTransactionRepository.countByStatus(DomainEnums.PaymentStatus.PENDING)).thenReturn(7L);
        when(paymentTransactionRepository.countByStatus(DomainEnums.PaymentStatus.FAILED)).thenReturn(3L);
        when(refundRepository.findAll()).thenReturn(List.of(
                com.matrimonial.api.domain.Refund.builder()
                        .amount(new java.math.BigDecimal("8000.00"))
                        .status(DomainEnums.RefundStatus.SUCCEEDED).build(),
                // A failed refund never left the account, so it must not reduce net revenue.
                com.matrimonial.api.domain.Refund.builder()
                        .amount(new java.math.BigDecimal("999.00"))
                        .status(DomainEnums.RefundStatus.FAILED).build()));
        when(subscriptionRepository.findByStatus(DomainEnums.SubscriptionStatus.ACTIVE)).thenReturn(List.of(
                com.matrimonial.api.domain.Subscription.builder()
                        .expiresAt(java.time.Instant.now().plusSeconds(86400)).build(),
                // Still ACTIVE by status but already past its expiry - not an active subscription.
                com.matrimonial.api.domain.Subscription.builder()
                        .expiresAt(java.time.Instant.now().minusSeconds(86400)).build()));

        AnalyticsSummaryResponse summary = analyticsService.getSummary();

        assertThat(summary.getGrossCollected().value()).isEqualByComparingTo("50000.00");
        assertThat(summary.getTotalRefunded().value()).isEqualByComparingTo("8000.00");
        assertThat(summary.getNetCollected().value()).isEqualByComparingTo("42000.00");
        assertThat(summary.getSucceededPayments()).isEqualTo(120L);
        assertThat(summary.getRefundedPayments()).isEqualTo(2L);
        assertThat(summary.getActiveSubscriptions()).isEqualTo(1L);

        assertThat(summary.getTotalUsers()).isEqualTo(100L);
        assertThat(summary.getActiveUsers()).isEqualTo(90L);
        assertThat(summary.getDeactivatedUsers()).isEqualTo(7L);
        assertThat(summary.getDeletedUsers()).isEqualTo(3L);

        assertThat(summary.getTotalProfiles()).isEqualTo(80L);
        assertThat(summary.getPendingReviewProfiles()).isEqualTo(10L);
        assertThat(summary.getApprovedProfiles()).isEqualTo(65L);
        assertThat(summary.getRejectedProfiles()).isEqualTo(5L);

        assertThat(summary.getTotalInterests()).isEqualTo(200L);
        assertThat(summary.getPendingInterests()).isEqualTo(50L);
        assertThat(summary.getAcceptedInterests()).isEqualTo(120L);
        assertThat(summary.getDeclinedInterests()).isEqualTo(30L);

        assertThat(summary.getActiveMatches()).isEqualTo(95L);
        assertThat(summary.getUnmatchedMatches()).isEqualTo(4L);

        assertThat(summary.getTotalMessages()).isEqualTo(5000L);

        assertThat(summary.getPendingReports()).isEqualTo(1L);
        assertThat(summary.getActionedReports()).isEqualTo(2L);
        assertThat(summary.getDismissedReports()).isEqualTo(0L);

        assertThat(summary.getTotalReferrals()).isEqualTo(42L);
        assertThat(summary.getTotalFavorites()).isEqualTo(17L);
        assertThat(summary.getTotalProfileViews()).isEqualTo(63L);

        assertThat(summary.getPendingSuccessStories()).isEqualTo(1L);
        assertThat(summary.getApprovedSuccessStories()).isEqualTo(2L);
        assertThat(summary.getRejectedSuccessStories()).isEqualTo(0L);

        assertThat(summary.getTotalActiveBlocks()).isEqualTo(8L);
    }
}
