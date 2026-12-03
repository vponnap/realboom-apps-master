package com.matrimonial.api.service.ops;

import com.matrimonial.api.domain.AuditLog;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Interest;
import com.matrimonial.api.domain.MutualMatch;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Refund;
import com.matrimonial.api.domain.Report;
import com.matrimonial.api.domain.Subscription;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.AnalyticsDemographicsResponse;
import com.matrimonial.api.dto.AnalyticsFunnelResponse;
import com.matrimonial.api.dto.AnalyticsOpsPerformanceResponse;
import com.matrimonial.api.dto.AnalyticsRevenueResponse;
import com.matrimonial.api.dto.AnalyticsTimeSeriesResponse;
import com.matrimonial.api.exception.InvalidAnalyticsRangeException;
import com.matrimonial.api.repository.AuditLogRepository;
import com.matrimonial.api.repository.InterestRepository;
import com.matrimonial.api.repository.MessageRepository;
import com.matrimonial.api.repository.MutualMatchRepository;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.RefundRepository;
import com.matrimonial.api.repository.ReportRepository;
import com.matrimonial.api.repository.SubscriptionRepository;
import com.matrimonial.api.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AnalyticsRangeServiceTest {

    /** A Monday, so week bucketing is unambiguous in the assertions below. */
    private static final Instant DAY_1 = Instant.parse("2026-01-05T00:00:00Z");
    private static final Instant DAY_2 = DAY_1.plus(1, ChronoUnit.DAYS);
    private static final Instant DAY_4 = DAY_1.plus(3, ChronoUnit.DAYS);
    private static final Instant RANGE_END = DAY_1.plus(4, ChronoUnit.DAYS);

    @Mock private UserRepository userRepository;
    @Mock private ProfileRepository profileRepository;
    @Mock private InterestRepository interestRepository;
    @Mock private MutualMatchRepository mutualMatchRepository;
    @Mock private MessageRepository messageRepository;
    @Mock private PaymentTransactionRepository paymentTransactionRepository;
    @Mock private RefundRepository refundRepository;
    @Mock private ReportRepository reportRepository;
    @Mock private SubscriptionRepository subscriptionRepository;
    @Mock private AuditLogRepository auditLogRepository;

    private AnalyticsRangeService service;

    @BeforeEach
    void setUp() {
        service = new AnalyticsRangeService(userRepository, profileRepository, interestRepository,
                mutualMatchRepository, messageRepository, paymentTransactionRepository, refundRepository,
                reportRepository, subscriptionRepository, auditLogRepository,
                org.mockito.Mockito.mock(com.matrimonial.api.service.identity.OrganizationVisibility.class), java.time.Clock.systemUTC());

        when(userRepository.findCreatedBetween(any(), any())).thenReturn(List.of());
        when(profileRepository.findCreatedBetween(any(), any())).thenReturn(List.of());
        when(interestRepository.findCreatedBetween(any(), any())).thenReturn(List.of());
        when(mutualMatchRepository.findCreatedBetween(any(), any())).thenReturn(List.of());
        when(reportRepository.findCreatedBetween(any(), any())).thenReturn(List.of());
        when(paymentTransactionRepository.findCreatedBetween(any(), any())).thenReturn(List.of());
        when(refundRepository.findCreatedBetween(any(), any())).thenReturn(List.of());
        when(auditLogRepository.findCreatedBetween(any(), any())).thenReturn(List.of());
        when(reportRepository.findByStatus(any())).thenReturn(List.of());
        when(profileRepository.findByReviewStatus(any())).thenReturn(List.of());
        when(subscriptionRepository.findByStatus(any())).thenReturn(List.of());
        when(messageRepository.countSentBetween(any(), any())).thenReturn(0L);
    }

    private User user(String id, Instant createdAt) {
        return User.builder().id(id).email(id + "@example.com")
                .roles(List.of(DomainEnums.Role.CUSTOMER))
                .accountStatus(DomainEnums.AccountStatus.ACTIVE)
                .preferredLanguage(DomainEnums.Language.EN)
                .createdAt(createdAt).updatedAt(createdAt).build();
    }

    private Profile profile(String id, String userId, Instant createdAt, DomainEnums.ReviewStatus status) {
        return Profile.builder().id(id).userId(userId).reviewStatus(status)
                .createdAt(createdAt).updatedAt(createdAt).build();
    }

    private PaymentTransaction payment(String id, Instant createdAt, DomainEnums.PaymentStatus status,
                                           String amount, DomainEnums.PaymentGatewayType gateway,
                                           DomainEnums.PaymentTransactionType type, String profileId) {
        return PaymentTransaction.builder().id(id).profileId(profileId).status(status)
                .amount(new BigDecimal(amount)).currency("INR").gatewayType(gateway).type(type)
                .createdAt(createdAt).updatedAt(createdAt).build();
    }

    private AuditLog audit(String actor, DomainEnums.AuditAction action, String entityId, Instant at) {
        return AuditLog.builder().id(actor + at).actorUserId(actor).action(action)
                .entityType(DomainEnums.AuditEntityType.PROFILE).entityId(entityId).createdAt(at).build();
    }

    private AnalyticsTimeSeriesResponse.Series seriesNamed(AnalyticsTimeSeriesResponse response, String key) {
        return response.getSeries().stream().filter(s -> s.getKey().equals(key)).findFirst().orElseThrow();
    }

    // ------------------------------------------------------------------ time series

    @Test
    void dailyBucketsCoverTheWholeRangeAndEmptyDaysAreZeroNotMissing() {
        when(userRepository.findCreatedBetween(any(), any()))
                .thenReturn(List.of(user("u1", DAY_1), user("u2", DAY_1), user("u3", DAY_4)));

        AnalyticsTimeSeriesResponse response = service.timeSeries(DAY_1, RANGE_END, "DAY");

        assertThat(response.getBuckets()).hasSize(4);
        assertThat(seriesNamed(response, "signups").getValues())
                .containsExactly(BigDecimal.valueOf(2), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ONE);
    }

    @Test
    void everySeriesSharesTheSameAxisSoTheClientNeverHasToAlignThem() {
        AnalyticsTimeSeriesResponse response = service.timeSeries(DAY_1, RANGE_END, "DAY");

        int buckets = response.getBuckets().size();
        assertThat(response.getSeries())
                .isNotEmpty()
                .allSatisfy(series -> assertThat(series.getValues()).hasSize(buckets));
    }

    @Test
    void weekBucketingAnchorsOnMondaySoAdjacentChartsAgreeOnTheWeek() {
        // A Sunday: still the week that began on the preceding Monday, DAY_1.
        Instant sunday = DAY_1.plus(6, ChronoUnit.DAYS);
        when(userRepository.findCreatedBetween(any(), any()))
                .thenReturn(List.of(user("u1", DAY_1), user("u2", sunday)));

        AnalyticsTimeSeriesResponse response = service.timeSeries(DAY_1, sunday.plus(1, ChronoUnit.DAYS), "WEEK");

        assertThat(response.getInterval()).isEqualTo("WEEK");
        assertThat(response.getBuckets()).containsExactly(DAY_1);
        assertThat(seriesNamed(response, "signups").getValues()).containsExactly(BigDecimal.valueOf(2));
    }

    @Test
    void revenueSumsAmountsRatherThanCountingRowsAndIsFlaggedAsMoney() {
        when(paymentTransactionRepository.findCreatedBetween(any(), any())).thenReturn(List.of(
                payment("p1", DAY_1, DomainEnums.PaymentStatus.SUCCEEDED, "1000", DomainEnums.PaymentGatewayType.RAZORPAY,
                        DomainEnums.PaymentTransactionType.SUBSCRIPTION, "prof-1"),
                payment("p2", DAY_1, DomainEnums.PaymentStatus.SUCCEEDED, "500", DomainEnums.PaymentGatewayType.RAZORPAY,
                        DomainEnums.PaymentTransactionType.CREDIT_PACK, "prof-2"),
                payment("p3", DAY_1, DomainEnums.PaymentStatus.FAILED, "9999", DomainEnums.PaymentGatewayType.RAZORPAY,
                        DomainEnums.PaymentTransactionType.CREDIT_PACK, "prof-3")));

        AnalyticsTimeSeriesResponse response = service.timeSeries(DAY_1, RANGE_END, "DAY");

        AnalyticsTimeSeriesResponse.Series revenue = seriesNamed(response, "revenueGross");
        assertThat(revenue.getUnit()).isEqualTo("MONEY");
        assertThat(revenue.numbers().get(0)).isEqualByComparingTo("1500");
        assertThat(seriesNamed(response, "paymentsFailed").numbers().get(0)).isEqualByComparingTo("1");
    }

    @Test
    void messagesAreCountedInTheDatabaseNeverLoaded() {
        when(messageRepository.countSentBetween(any(), any())).thenReturn(7L);

        AnalyticsTimeSeriesResponse response = service.timeSeries(DAY_1, RANGE_END, "DAY");

        assertThat(seriesNamed(response, "messagesSent").numbers())
                .allSatisfy(value -> assertThat(value).isEqualByComparingTo("7"));
        verify(messageRepository, never()).findById(any());
    }

    @Test
    void anInvertedRangeIsRejected() {
        assertThatThrownBy(() -> service.timeSeries(RANGE_END, DAY_1, "DAY"))
                .isInstanceOf(InvalidAnalyticsRangeException.class);
    }

    @Test
    void aRangeWiderThanTheCapIsRejectedRatherThanLoadingAYearOfRows() {
        Instant tooEarly = RANGE_END.minus(AnalyticsRangeService.MAX_RANGE_DAYS + 2L, ChronoUnit.DAYS);

        assertThatThrownBy(() -> service.timeSeries(tooEarly, RANGE_END, "DAY"))
                .isInstanceOf(InvalidAnalyticsRangeException.class);
        verify(userRepository, never()).findCreatedBetween(any(), any());
    }

    @Test
    void anUnknownIntervalIsRejectedInsteadOfSilentlyFallingBackToDays() {
        assertThatThrownBy(() -> service.timeSeries(DAY_1, RANGE_END, "FORTNIGHT"))
                .isInstanceOf(InvalidAnalyticsRangeException.class);
    }

    @Test
    void omittingBothBoundsDefaultsToTheLastThirtyDays() {
        AnalyticsTimeSeriesResponse response = service.timeSeries(null, null, null);

        assertThat(response.getInterval()).isEqualTo("DAY");
        assertThat(ChronoUnit.DAYS.between(response.getFrom(), response.getTo())).isEqualTo(30);
    }

    // ------------------------------------------------------------------ funnel

    @Test
    void theFunnelFollowsTheSignupCohortForwardsRatherThanCountingEveryoneInTheRange() {
        when(userRepository.findCreatedBetween(any(), any()))
                .thenReturn(List.of(user("u1", DAY_1), user("u2", DAY_1), user("u3", DAY_2), user("u4", DAY_2)));
        when(profileRepository.findCreatedBetween(any(), any())).thenReturn(List.of(
                profile("prof-1", "u1", DAY_1, DomainEnums.ReviewStatus.APPROVED),
                profile("prof-2", "u2", DAY_1, DomainEnums.ReviewStatus.PENDING_REVIEW),
                // Belongs to someone who signed up before the range - must not be counted.
                profile("prof-old", "u-old", DAY_1, DomainEnums.ReviewStatus.APPROVED)));
        when(interestRepository.findCreatedBetween(any(), any())).thenReturn(List.of(
                Interest.builder().id("i1").senderProfileId("prof-1").receiverProfileId("x")
                        .status(DomainEnums.InterestStatus.PENDING).createdAt(DAY_2).build(),
                // Same sender twice: a member who sent two interests is still one member.
                Interest.builder().id("i2").senderProfileId("prof-1").receiverProfileId("y")
                        .status(DomainEnums.InterestStatus.PENDING).createdAt(DAY_2).build()));

        AnalyticsFunnelResponse response = service.funnel(DAY_1, RANGE_END);

        assertThat(response.getStages()).extracting(AnalyticsFunnelResponse.Stage::getKey)
                .containsExactly("signedUp", "createdProfile", "approved", "sentInterest", "mutualMatch", "paid");
        assertThat(response.getStages().get(0).getCount()).isEqualTo(4);
        assertThat(response.getStages().get(1).getCount()).isEqualTo(2);
        assertThat(response.getStages().get(2).getCount()).isEqualTo(1);
        assertThat(response.getStages().get(3).getCount()).isEqualTo(1);
    }

    @Test
    void funnelConversionsAreReportedAgainstBothThePreviousStageAndTheStart() {
        when(userRepository.findCreatedBetween(any(), any()))
                .thenReturn(List.of(user("u1", DAY_1), user("u2", DAY_1), user("u3", DAY_1), user("u4", DAY_1)));
        when(profileRepository.findCreatedBetween(any(), any())).thenReturn(List.of(
                profile("prof-1", "u1", DAY_1, DomainEnums.ReviewStatus.APPROVED),
                profile("prof-2", "u2", DAY_1, DomainEnums.ReviewStatus.APPROVED)));

        AnalyticsFunnelResponse response = service.funnel(DAY_1, RANGE_END);

        assertThat(response.getStages().get(0).getConversionFromPrevious()).isNull();
        assertThat(response.getStages().get(1).getConversionFromPrevious()).isEqualTo(50.0);
        assertThat(response.getStages().get(2).getConversionFromPrevious()).isEqualTo(100.0);
        assertThat(response.getStages().get(2).getConversionFromStart()).isEqualTo(50.0);
    }

    @Test
    void aMutualMatchCountsTheCohortMemberOnWhicheverSideOfTheMatchTheyAreOn() {
        when(userRepository.findCreatedBetween(any(), any())).thenReturn(List.of(user("u1", DAY_1)));
        when(profileRepository.findCreatedBetween(any(), any()))
                .thenReturn(List.of(profile("prof-1", "u1", DAY_1, DomainEnums.ReviewStatus.APPROVED)));
        when(mutualMatchRepository.findCreatedBetween(any(), any())).thenReturn(List.of(
                MutualMatch.builder().id("m1").profileAId("someone-else").profileBId("prof-1")
                        .status(DomainEnums.MutualMatchStatus.ACTIVE).createdAt(DAY_2).build()));

        AnalyticsFunnelResponse response = service.funnel(DAY_1, RANGE_END);

        assertThat(response.getStages().get(4).getCount()).isEqualTo(1);
    }

    // ------------------------------------------------------------------ ops performance

    @Test
    void decisionsAreAttributedToTheOpsUserWhoMadeThemAndRankedByVolume() {
        when(auditLogRepository.findCreatedBetween(any(), any())).thenReturn(List.of(
                audit("ops-a", DomainEnums.AuditAction.PROFILE_APPROVED, "prof-1", DAY_1),
                audit("ops-a", DomainEnums.AuditAction.PROFILE_REJECTED, "prof-2", DAY_1),
                audit("ops-a", DomainEnums.AuditAction.REPORT_ACTIONED, "rep-1", DAY_2),
                audit("ops-b", DomainEnums.AuditAction.PROFILE_APPROVED, "prof-3", DAY_2)));
        when(userRepository.findById("ops-a")).thenReturn(Optional.of(user("ops-a", DAY_1)));
        when(userRepository.findById("ops-b")).thenReturn(Optional.empty());
        when(profileRepository.findById(any())).thenReturn(Optional.empty());

        AnalyticsOpsPerformanceResponse response = service.opsPerformance(DAY_1, RANGE_END);

        assertThat(response.getReviewers()).hasSize(2);
        AnalyticsOpsPerformanceResponse.Reviewer top = response.getReviewers().get(0);
        assertThat(top.getOpsUserId()).isEqualTo("ops-a");
        assertThat(top.getEmail()).isEqualTo("ops-a@example.com");
        assertThat(top.getTotalDecisions()).isEqualTo(3);
        // A reviewer whose account is gone still has their work counted, keyed by raw id.
        assertThat(response.getReviewers().get(1).getEmail()).isEqualTo("ops-b");
    }

    @Test
    void queueDepthAndOldestWaitingItemComeFromWhatIsStillPending() {
        when(profileRepository.findByReviewStatus(DomainEnums.ReviewStatus.PENDING_REVIEW)).thenReturn(List.of(
                profile("prof-1", "u1", DAY_2, DomainEnums.ReviewStatus.PENDING_REVIEW),
                profile("prof-2", "u2", DAY_1, DomainEnums.ReviewStatus.PENDING_REVIEW)));

        AnalyticsOpsPerformanceResponse response = service.opsPerformance(DAY_1, RANGE_END);

        AnalyticsOpsPerformanceResponse.Queue queue = response.getQueues().stream()
                .filter(q -> q.getKey().equals("profileReview")).findFirst().orElseThrow();
        assertThat(queue.getPending()).isEqualTo(2);
        assertThat(queue.getOldestPendingSince()).isEqualTo(DAY_1);
    }

    @Test
    void reportTimeToDecisionUsesTheMedianSoOneStaleCaseDoesNotDefineTheQueue() {
        when(reportRepository.findCreatedBetween(any(), any())).thenReturn(List.of(
                report("r1", DAY_1, DAY_1.plus(10, ChronoUnit.MINUTES)),
                report("r2", DAY_1, DAY_1.plus(20, ChronoUnit.MINUTES)),
                report("r3", DAY_1, DAY_1.plus(3000, ChronoUnit.MINUTES))));

        AnalyticsOpsPerformanceResponse response = service.opsPerformance(DAY_1, RANGE_END);

        AnalyticsOpsPerformanceResponse.Queue queue = response.getQueues().stream()
                .filter(q -> q.getKey().equals("reports")).findFirst().orElseThrow();
        assertThat(queue.getMedianDecisionMinutes()).isEqualTo(20L);
    }

    @Test
    void medianDecisionTimeIsNullRatherThanZeroWhenNothingWasDecided() {
        AnalyticsOpsPerformanceResponse response = service.opsPerformance(DAY_1, RANGE_END);

        assertThat(response.getQueues()).allSatisfy(queue ->
                assertThat(queue.getMedianDecisionMinutes()).isNull());
    }

    private Report report(String id, Instant createdAt, Instant reviewedAt) {
        return Report.builder().id(id).reporterProfileId("a").reportedProfileId("b")
                .reason(DomainEnums.ReportReason.OTHER).status(DomainEnums.ReportStatus.ACTIONED)
                .createdAt(createdAt).reviewedAt(reviewedAt).build();
    }

    // ------------------------------------------------------------------ revenue

    @Test
    void revenueReportsGrossRefundsAndNetSeparatelyNeverJustNet() {
        when(paymentTransactionRepository.findCreatedBetween(any(), any())).thenReturn(List.of(
                payment("p1", DAY_1, DomainEnums.PaymentStatus.SUCCEEDED, "1000", DomainEnums.PaymentGatewayType.RAZORPAY,
                        DomainEnums.PaymentTransactionType.SUBSCRIPTION, "prof-1")));
        when(refundRepository.findCreatedBetween(any(), any())).thenReturn(List.of(
                Refund.builder().id("r1").paymentTransactionId("p1").profileId("prof-1")
                        .amount(new BigDecimal("400")).currency("INR")
                        .status(DomainEnums.RefundStatus.SUCCEEDED).createdAt(DAY_2).build()));

        AnalyticsRevenueResponse response = service.revenue(DAY_1, RANGE_END);

        assertThat(response.getGrossCollected().value()).isEqualByComparingTo("1000");
        assertThat(response.getTotalRefunded().value()).isEqualByComparingTo("400");
        assertThat(response.getNetCollected().value()).isEqualByComparingTo("600");
    }

    @Test
    void aFailedRefundDoesNotReduceRevenueBecauseNoMoneyMoved() {
        when(paymentTransactionRepository.findCreatedBetween(any(), any())).thenReturn(List.of(
                payment("p1", DAY_1, DomainEnums.PaymentStatus.SUCCEEDED, "1000", DomainEnums.PaymentGatewayType.RAZORPAY,
                        DomainEnums.PaymentTransactionType.SUBSCRIPTION, "prof-1")));
        when(refundRepository.findCreatedBetween(any(), any())).thenReturn(List.of(
                Refund.builder().id("r1").paymentTransactionId("p1").profileId("prof-1")
                        .amount(new BigDecimal("400")).currency("INR")
                        .status(DomainEnums.RefundStatus.FAILED).createdAt(DAY_2).build()));

        AnalyticsRevenueResponse response = service.revenue(DAY_1, RANGE_END);

        assertThat(response.getTotalRefunded().value()).isEqualByComparingTo("0");
        assertThat(response.getNetCollected().value()).isEqualByComparingTo("1000");
    }

    @Test
    void gatewayBreakdownCarriesItsOwnSuccessRate() {
        when(paymentTransactionRepository.findCreatedBetween(any(), any())).thenReturn(List.of(
                payment("p1", DAY_1, DomainEnums.PaymentStatus.SUCCEEDED, "1000", DomainEnums.PaymentGatewayType.RAZORPAY,
                        DomainEnums.PaymentTransactionType.SUBSCRIPTION, "prof-1"),
                payment("p2", DAY_1, DomainEnums.PaymentStatus.FAILED, "1000", DomainEnums.PaymentGatewayType.RAZORPAY,
                        DomainEnums.PaymentTransactionType.SUBSCRIPTION, "prof-2"),
                payment("p3", DAY_1, DomainEnums.PaymentStatus.SUCCEEDED, "300", DomainEnums.PaymentGatewayType.PAYU,
                        DomainEnums.PaymentTransactionType.CREDIT_PACK, "prof-3")));

        AnalyticsRevenueResponse response = service.revenue(DAY_1, RANGE_END);

        AnalyticsRevenueResponse.Breakdown razorpay = response.getByGateway().stream()
                .filter(b -> b.getKey().equals("RAZORPAY")).findFirst().orElseThrow();
        assertThat(razorpay.getSuccessRate()).isEqualTo(50.0);
        // Sorted by gross, so the bigger gateway leads.
        assertThat(response.getByGateway().get(0).getKey()).isEqualTo("RAZORPAY");
        assertThat(response.getByProductType()).extracting(AnalyticsRevenueResponse.Breakdown::getKey)
                .contains("SUBSCRIPTION", "CREDIT_PACK");
    }

    @Test
    void onlySubscriptionsExpiringInsideThirtyDaysAreFlaggedForRenewal() {
        Instant now = Instant.now();
        when(subscriptionRepository.findByStatus(DomainEnums.SubscriptionStatus.ACTIVE)).thenReturn(List.of(
                Subscription.builder().id("s1").profileId("prof-1").planId("plan")
                        .status(DomainEnums.SubscriptionStatus.ACTIVE)
                        .expiresAt(now.plus(10, ChronoUnit.DAYS)).build(),
                Subscription.builder().id("s2").profileId("prof-2").planId("plan")
                        .status(DomainEnums.SubscriptionStatus.ACTIVE)
                        .expiresAt(now.plus(90, ChronoUnit.DAYS)).build()));

        AnalyticsRevenueResponse response = service.revenue(DAY_1, RANGE_END);

        assertThat(response.getActiveSubscriptions()).isEqualTo(2);
        assertThat(response.getSubscriptionsExpiringIn30Days()).isEqualTo(1);
    }

    // ------------------------------------------------------------------ demographics

    @Test
    void demographicsCountApprovedProfilesOnlyAndKeepTheGenderSplitInsideEachBucket() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        when(profileRepository.findByReviewStatus(DomainEnums.ReviewStatus.APPROVED)).thenReturn(List.of(
                demographicProfile("p1", DomainEnums.Gender.MALE, today.minusYears(28), "Hyderabad", "Telangana"),
                demographicProfile("p2", DomainEnums.Gender.MALE, today.minusYears(29), "Hyderabad", "Telangana"),
                demographicProfile("p3", DomainEnums.Gender.FEMALE, today.minusYears(27), "Hyderabad", "Telangana")));

        AnalyticsDemographicsResponse response = service.demographics();

        assertThat(response.getApprovedProfiles()).isEqualTo(3);
        AnalyticsDemographicsResponse.Bucket city = response.getTopCities().get(0);
        assertThat(city.getKey()).isEqualTo("Hyderabad");
        assertThat(city.getTotal()).isEqualTo(3);
        assertThat(city.getMale()).isEqualTo(2);
        assertThat(city.getFemale()).isEqualTo(1);
        assertThat(response.getByAgeBand()).extracting(AnalyticsDemographicsResponse.Bucket::getKey)
                .containsExactly("26-30");
    }

    @Test
    void missingDemographicFieldsBecomeUnknownRatherThanVanishingFromTheChart() {
        when(profileRepository.findByReviewStatus(DomainEnums.ReviewStatus.APPROVED)).thenReturn(List.of(
                demographicProfile("p1", null, null, "  ", null)));

        AnalyticsDemographicsResponse response = service.demographics();

        assertThat(response.getByGender()).extracting(AnalyticsDemographicsResponse.Bucket::getKey)
                .containsExactly("UNKNOWN");
        assertThat(response.getByAgeBand()).extracting(AnalyticsDemographicsResponse.Bucket::getKey)
                .containsExactly("UNKNOWN");
        assertThat(response.getTopCities()).extracting(AnalyticsDemographicsResponse.Bucket::getKey)
                .containsExactly("UNKNOWN");
    }

    private Profile demographicProfile(String id, DomainEnums.Gender gender, LocalDate dob,
                                           String city, String state) {
        return Profile.builder().id(id).userId("u-" + id).gender(gender).dateOfBirth(dob)
                .city(city).state(state).reviewStatus(DomainEnums.ReviewStatus.APPROVED)
                .createdAt(DAY_1).updatedAt(DAY_1).build();
    }
}
