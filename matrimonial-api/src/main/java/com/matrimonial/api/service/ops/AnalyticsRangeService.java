package com.matrimonial.api.service.ops;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.AuditLog;
import com.matrimonial.api.domain.DomainEnums;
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
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Range-scoped analytics for the ops dashboard - trends, funnel, team throughput, revenue shape
 * and demographics. Kept separate from {@link AnalyticsService}, which answers "how many right
 * now" with plain count queries and deliberately has no notion of time.
 *
 * <p><b>Why the maths lives in Java rather than in the database.</b> Every store-specific
 * aggregation would have to be written twice - once as a Mongo pipeline, once as JPA/SQL - and
 * the two would drift, which is exactly the kind of bug that makes a dashboard quietly lie. So
 * each metric is one range-filtered query per backend (symmetric derived queries on both) and the
 * bucketing and percentiles happen here, once. The cost of that choice is bounded by
 * {@link #MAX_RANGE_DAYS} and by counting - never loading - message rows, which are the only
 * unbounded-volume table involved.
 */
@Service
public class AnalyticsRangeService {

    /**
     * A year of daily buckets is the widest useful chart; past that the request is a data export,
     * not a dashboard, and should not be served by loading rows into memory.
     * Kept here for callers and tests that read it; the value lives in {@link OpsConstants}.
     */
    public static final int MAX_RANGE_DAYS = OpsConstants.MAX_RANGE_DAYS;

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final InterestRepository interestRepository;
    private final MutualMatchRepository mutualMatchRepository;
    private final MessageRepository messageRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final RefundRepository refundRepository;
    private final ReportRepository reportRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final AuditLogRepository auditLogRepository;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;
    private final java.time.Clock clock;
    /** Serves day-aligned time-series from the stored daily numbers; null means every request is computed live. */
    private final AnalyticsRollupReader rollupReader;

    private final java.util.Map<String, ScopeCached> scopes = new java.util.concurrent.ConcurrentHashMap<>();

    /** Live-only service, used where there is no daily rollup (and by tests of the live path). */
    public AnalyticsRangeService(UserRepository userRepository, ProfileRepository profileRepository,
                                 InterestRepository interestRepository, MutualMatchRepository mutualMatchRepository,
                                 MessageRepository messageRepository, PaymentTransactionRepository paymentTransactionRepository,
                                 RefundRepository refundRepository, ReportRepository reportRepository,
                                 SubscriptionRepository subscriptionRepository, AuditLogRepository auditLogRepository,
                                 com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility,
                                 java.time.Clock clock) {
        this(userRepository, profileRepository, interestRepository, mutualMatchRepository, messageRepository,
                paymentTransactionRepository, refundRepository, reportRepository, subscriptionRepository, auditLogRepository,
                organizationVisibility, clock, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public AnalyticsRangeService(UserRepository userRepository, ProfileRepository profileRepository,
                                 InterestRepository interestRepository, MutualMatchRepository mutualMatchRepository,
                                 MessageRepository messageRepository, PaymentTransactionRepository paymentTransactionRepository,
                                 RefundRepository refundRepository, ReportRepository reportRepository,
                                 SubscriptionRepository subscriptionRepository, AuditLogRepository auditLogRepository,
                                 com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility,
                                 java.time.Clock clock, AnalyticsRollupReader rollupReader) {
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.interestRepository = interestRepository;
        this.mutualMatchRepository = mutualMatchRepository;
        this.messageRepository = messageRepository;
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.refundRepository = refundRepository;
        this.reportRepository = reportRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.auditLogRepository = auditLogRepository;
        this.organizationVisibility = organizationVisibility;
        this.clock = clock;
        this.rollupReader = rollupReader;
    }

    private record ScopeCached(Instant at, OrganizationScope scope) {
    }

    /**
     * Who the figures are for: everyone (a trusted service, or code outside a request), or the members, profiles and ops staff of
     * the caller's organization. Message counts are not kept per member, so a limited caller sees 0 messages.
     */
    private OrganizationScope scope() {
        var restricted = organizationVisibility.restrictedTenant();
        if (restricted.isEmpty()) {
            return OrganizationScope.EVERYONE;
        }
        String tenant = restricted.get();
        // A franchise person's figures cover their own franchises' customers only.
        java.util.List<String> franchises = organizationVisibility.callerFranchises();
        String cacheKey = franchises.isEmpty() ? tenant : tenant + OpsConstants.ANALYTICS_KEY_SEPARATOR + String.join(",", franchises.stream().sorted().toList());
        ScopeCached cached = scopes.get(cacheKey);
        Instant now = clock.instant();
        if (cached != null && cached.at().plusMillis(OpsConstants.ANALYTICS_CACHE_MILLIS).isAfter(now)) {
            return cached.scope();
        }
        Set<String> userIds = new java.util.HashSet<>();
        for (DomainEnums.AccountStatus status : DomainEnums.AccountStatus.values()) {
            userRepository.findByAccountStatus(status).stream()
                    .filter(user -> java.util.Objects.equals(tenant, user.getTenantId() == null ? "" : user.getTenantId().trim()))
                    .filter(user -> franchises.isEmpty() || franchises.contains(user.getFranchiseId()))
                    .forEach(user -> userIds.add(user.getId()));
        }
        Set<String> profileIds = new java.util.HashSet<>();
        for (DomainEnums.ReviewStatus status : DomainEnums.ReviewStatus.values()) {
            profileRepository.findByReviewStatus(status).stream()
                    .filter(profile -> userIds.contains(profile.getUserId()))
                    .forEach(profile -> profileIds.add(profile.getId()));
        }
        OrganizationScope built = new OrganizationScope(false, userIds, profileIds);
        scopes.put(cacheKey, new ScopeCached(now, built));
        return built;
    }

    // ------------------------------------------------------------------ time series

    public AnalyticsTimeSeriesResponse timeSeries(Instant from, Instant to, String rawInterval) {
        Range range = Range.of(from, to);
        Bucketing bucketing = Bucketing.parse(rawInterval);
        List<Instant> buckets = bucketing.buckets(range);

        // Day-aligned ranges whose past days are all stored are summed from the daily rollup; anything else is computed live.
        List<AnalyticsTimeSeriesResponse.Series> series = rollupReader == null ? null
                : rollupReader.tryRead(range, bucketing, buckets, rollupScope(),
                        today -> liveSeries(today, Bucketing.DAY, Bucketing.DAY.buckets(today))).orElse(null);
        if (series == null) {
            series = liveSeries(range, bucketing, buckets);
        }

        return AnalyticsTimeSeriesResponse.builder()
                .interval(bucketing.name())
                .from(range.from())
                .to(range.to())
                .buckets(buckets)
                .series(series)
                .build();
    }

    /** Who the stored daily numbers must be summed for - the same people {@link #scope()} would keep. */
    private com.matrimonial.api.repository.AnalyticsDailyStatsRepository.Scope rollupScope() {
        var restricted = organizationVisibility.restrictedTenant();
        if (restricted.isEmpty()) {
            return com.matrimonial.api.repository.AnalyticsDailyStatsRepository.Scope.all();
        }
        return com.matrimonial.api.repository.AnalyticsDailyStatsRepository.Scope.of(restricted.get(),
                organizationVisibility.callerFranchises());
    }

    /** The time-series computed from the source rows of the range (the original, always-correct path). */
    private List<AnalyticsTimeSeriesResponse.Series> liveSeries(Range range, Bucketing bucketing, List<Instant> buckets) {
        List<AnalyticsTimeSeriesResponse.Series> series = new ArrayList<>();
        series.add(countSeries("signups", buckets, bucketing,
                scope().users(userRepository.findCreatedBetween(range.from(), range.to())), User::getCreatedAt));
        series.add(countSeries("profilesCreated", buckets, bucketing,
                scope().profiles(profileRepository.findCreatedBetween(range.from(), range.to())), Profile::getCreatedAt));
        series.add(countSeries("interestsSent", buckets, bucketing,
                scope().interests(interestRepository.findCreatedBetween(range.from(), range.to())), i -> i.getCreatedAt()));
        series.add(countSeries("mutualMatches", buckets, bucketing,
                scope().matches(mutualMatchRepository.findCreatedBetween(range.from(), range.to())), m -> m.getCreatedAt()));
        series.add(countSeries("reportsRaised", buckets, bucketing,
                scope().reports(reportRepository.findCreatedBetween(range.from(), range.to())), Report::getCreatedAt));

        List<AuditLog> auditLogs = scope().audit(auditLogRepository.findCreatedBetween(range.from(), range.to()));
        series.add(countSeries("profilesApproved", buckets, bucketing,
                auditLogs.stream().filter(a -> a.getAction() == DomainEnums.AuditAction.PROFILE_APPROVED).toList(),
                AuditLog::getCreatedAt));
        series.add(countSeries("profilesRejected", buckets, bucketing,
                auditLogs.stream().filter(a -> a.getAction() == DomainEnums.AuditAction.PROFILE_REJECTED).toList(),
                AuditLog::getCreatedAt));

        // Messages are the one high-volume table here, so they are counted in the database per
        // bucket instead of loaded - a chart must never pull message bodies into the JVM.
        List<BigDecimal> messageCounts = new ArrayList<>();
        for (int i = 0; i < buckets.size(); i++) {
            Instant start = buckets.get(i);
            Instant end = i + 1 < buckets.size() ? buckets.get(i + 1) : range.to();
            messageCounts.add(BigDecimal.valueOf(scope().everyone() ? messageRepository.countSentBetween(start, end) : 0L));
        }
        series.add(AnalyticsTimeSeriesResponse.Series.builder()
                .key("messagesSent").unit("COUNT").values(new ArrayList<>(messageCounts)).build());

        List<PaymentTransaction> transactions =
                scope().payments(paymentTransactionRepository.findCreatedBetween(range.from(), range.to()));
        List<PaymentTransaction> succeeded = transactions.stream()
                .filter(t -> t.getStatus() == DomainEnums.PaymentStatus.SUCCEEDED)
                .toList();
        series.add(sumSeries("revenueGross", buckets, bucketing, succeeded,
                PaymentTransaction::getCreatedAt, PaymentTransaction::getAmount));
        series.add(countSeries("paymentsFailed", buckets, bucketing,
                transactions.stream().filter(t -> t.getStatus() == DomainEnums.PaymentStatus.FAILED).toList(),
                PaymentTransaction::getCreatedAt));
        series.add(sumSeries("refunds", buckets, bucketing,
                scope().refunds(refundRepository.findCreatedBetween(range.from(), range.to())).stream()
                        .filter(r -> r.getStatus() == DomainEnums.RefundStatus.SUCCEEDED).toList(),
                Refund::getCreatedAt, Refund::getAmount));
        return series;
    }

    // ------------------------------------------------------------------ funnel

    public AnalyticsFunnelResponse funnel(Instant from, Instant to) {
        Range range = Range.of(from, to);
        Instant now = Instant.now();

        // The cohort is "people who signed up in this range", followed forwards - not everything
        // that happened in the range, which would mix last year's members into this month's rate.
        List<User> signups = scope().users(userRepository.findCreatedBetween(range.from(), range.to()));
        Set<String> cohortUserIds = signups.stream().map(User::getId).collect(Collectors.toSet());

        List<Profile> cohortProfiles = scope().profiles(profileRepository.findCreatedBetween(range.from(), now)).stream()
                .filter(p -> cohortUserIds.contains(p.getUserId()))
                .toList();
        Set<String> cohortProfileIds = cohortProfiles.stream().map(Profile::getId).collect(Collectors.toSet());

        long approved = cohortProfiles.stream()
                .filter(p -> p.getReviewStatus() == DomainEnums.ReviewStatus.APPROVED)
                .count();

        long sentInterest = scope().interests(interestRepository.findCreatedBetween(range.from(), now)).stream()
                .map(i -> i.getSenderProfileId())
                .filter(cohortProfileIds::contains)
                .distinct()
                .count();

        long matched = scope().matches(mutualMatchRepository.findCreatedBetween(range.from(), now)).stream()
                .flatMap(m -> Stream.of(m.getProfileAId(), m.getProfileBId()))
                .filter(cohortProfileIds::contains)
                .distinct()
                .count();

        long paid = scope().payments(paymentTransactionRepository.findCreatedBetween(range.from(), now)).stream()
                .filter(t -> t.getStatus() == DomainEnums.PaymentStatus.SUCCEEDED)
                .map(PaymentTransaction::getProfileId)
                .filter(cohortProfileIds::contains)
                .distinct()
                .count();

        List<Map.Entry<String, Long>> counts = List.of(
                Map.entry("signedUp", (long) signups.size()),
                Map.entry("createdProfile", (long) cohortProfiles.size()),
                Map.entry("approved", approved),
                Map.entry("sentInterest", sentInterest),
                Map.entry("mutualMatch", matched),
                Map.entry("paid", paid));

        Map<String, String> labels = Map.of(
                "signedUp", "Signed up",
                "createdProfile", "Created a profile",
                "approved", "Profile approved",
                "sentInterest", "Sent an interest",
                "mutualMatch", "Reached a mutual match",
                "paid", "Paid");

        return AnalyticsFunnelResponse.builder()
                .from(range.from())
                .to(range.to())
                .stages(buildStages(counts, labels))
                .build();
    }

    private List<AnalyticsFunnelResponse.Stage> buildStages(List<Map.Entry<String, Long>> counts,
                                                                Map<String, String> labels) {
        List<AnalyticsFunnelResponse.Stage> stages = new ArrayList<>();
        long start = counts.get(0).getValue();
        Long previous = null;
        for (Map.Entry<String, Long> entry : counts) {
            long value = entry.getValue();
            stages.add(AnalyticsFunnelResponse.Stage.builder()
                    .key(entry.getKey())
                    .label(labels.get(entry.getKey()))
                    .count(value)
                    .conversionFromPrevious(previous == null ? null : percentage(value, previous))
                    .conversionFromStart(percentage(value, start))
                    .build());
            previous = value;
        }
        return stages;
    }

    // ------------------------------------------------------------------ ops performance

    public AnalyticsOpsPerformanceResponse opsPerformance(Instant from, Instant to) {
        Range range = Range.of(from, to);
        List<AuditLog> decisions = scope().audit(auditLogRepository.findCreatedBetween(range.from(), range.to()));

        Map<String, List<AuditLog>> byActor = decisions.stream()
                .filter(a -> a.getActorUserId() != null)
                .collect(Collectors.groupingBy(AuditLog::getActorUserId, LinkedHashMap::new, Collectors.toList()));

        List<AnalyticsOpsPerformanceResponse.Reviewer> reviewers = byActor.entrySet().stream()
                .map(entry -> reviewer(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparingLong(AnalyticsOpsPerformanceResponse.Reviewer::getTotalDecisions).reversed())
                .toList();

        return AnalyticsOpsPerformanceResponse.builder()
                .from(range.from())
                .to(range.to())
                .reviewers(reviewers)
                .queues(List.of(profileQueue(decisions), reportQueue(range)))
                .build();
    }

    private AnalyticsOpsPerformanceResponse.Reviewer reviewer(String opsUserId, List<AuditLog> actions) {
        Map<DomainEnums.AuditAction, Long> counts = actions.stream()
                .collect(Collectors.groupingBy(AuditLog::getAction, Collectors.counting()));
        long approved = counts.getOrDefault(DomainEnums.AuditAction.PROFILE_APPROVED, 0L);
        long rejected = counts.getOrDefault(DomainEnums.AuditAction.PROFILE_REJECTED, 0L);
        long actioned = counts.getOrDefault(DomainEnums.AuditAction.REPORT_ACTIONED, 0L);
        long dismissed = counts.getOrDefault(DomainEnums.AuditAction.REPORT_DISMISSED, 0L);
        long stories = counts.getOrDefault(DomainEnums.AuditAction.SUCCESS_STORY_APPROVED, 0L)
                + counts.getOrDefault(DomainEnums.AuditAction.SUCCESS_STORY_REJECTED, 0L);
        long payments = counts.getOrDefault(DomainEnums.AuditAction.PAYMENT_STATUS_OVERRIDDEN, 0L)
                + counts.getOrDefault(DomainEnums.AuditAction.PAYMENT_REFUNDED, 0L);

        return AnalyticsOpsPerformanceResponse.Reviewer.builder()
                .opsUserId(opsUserId)
                // A deactivated reviewer's past work still counts, so fall back to the raw id.
                .email(userRepository.findById(opsUserId).map(User::getEmail).orElse(opsUserId))
                .profilesApproved(approved)
                .profilesRejected(rejected)
                .reportsActioned(actioned)
                .reportsDismissed(dismissed)
                .successStoriesReviewed(stories)
                .paymentInterventions(payments)
                .totalDecisions(approved + rejected + actioned + dismissed + stories + payments)
                .build();
    }

    private AnalyticsOpsPerformanceResponse.Queue profileQueue(List<AuditLog> decisions) {
        List<Profile> pending = profileRepository.findByReviewStatus(DomainEnums.ReviewStatus.PENDING_REVIEW);

        // Time-to-decision needs when each decided profile arrived, which lives on the profile
        // itself; sampled, because this is one lookup per decision and a median does not get more
        // honest past a few hundred samples.
        List<AuditLog> profileDecisions = decisions.stream()
                .filter(a -> a.getAction() == DomainEnums.AuditAction.PROFILE_APPROVED
                        || a.getAction() == DomainEnums.AuditAction.PROFILE_REJECTED)
                .limit(OpsConstants.SLA_SAMPLE_LIMIT)
                .toList();

        List<Long> minutes = new ArrayList<>();
        for (AuditLog decision : profileDecisions) {
            if (decision.getEntityId() == null || decision.getCreatedAt() == null) {
                continue;
            }
            profileRepository.findById(decision.getEntityId())
                    .filter(p -> p.getCreatedAt() != null && !decision.getCreatedAt().isBefore(p.getCreatedAt()))
                    .ifPresent(p -> minutes.add(Duration.between(p.getCreatedAt(), decision.getCreatedAt()).toMinutes()));
        }

        return AnalyticsOpsPerformanceResponse.Queue.builder()
                .key("profileReview")
                .label("Profile review")
                .pending(pending.size())
                .oldestPendingSince(oldest(pending.stream().map(Profile::getCreatedAt)))
                .medianDecisionMinutes(median(minutes))
                .build();
    }

    private AnalyticsOpsPerformanceResponse.Queue reportQueue(Range range) {
        List<Report> pending = reportRepository.findByStatus(DomainEnums.ReportStatus.PENDING);

        // Reports carry their own reviewedAt, so this needs no second lookup.
        List<Long> minutes = scope().reports(reportRepository.findCreatedBetween(range.from(), range.to())).stream()
                .filter(r -> r.getReviewedAt() != null && r.getCreatedAt() != null)
                .map(r -> Duration.between(r.getCreatedAt(), r.getReviewedAt()).toMinutes())
                .filter(m -> m >= 0)
                .toList();

        return AnalyticsOpsPerformanceResponse.Queue.builder()
                .key("reports")
                .label("Reports")
                .pending(pending.size())
                .oldestPendingSince(oldest(pending.stream().map(Report::getCreatedAt)))
                .medianDecisionMinutes(median(minutes))
                .build();
    }

    // ------------------------------------------------------------------ revenue

    public AnalyticsRevenueResponse revenue(Instant from, Instant to) {
        Range range = Range.of(from, to);
        List<PaymentTransaction> transactions =
                scope().payments(paymentTransactionRepository.findCreatedBetween(range.from(), range.to()));
        List<Refund> refunds = scope().refunds(refundRepository.findCreatedBetween(range.from(), range.to())).stream()
                .filter(r -> r.getStatus() == DomainEnums.RefundStatus.SUCCEEDED)
                .toList();

        List<PaymentTransaction> succeeded = transactions.stream()
                .filter(t -> t.getStatus() == DomainEnums.PaymentStatus.SUCCEEDED)
                .toList();
        BigDecimal gross = sum(succeeded, PaymentTransaction::getAmount);
        BigDecimal refunded = sum(refunds, Refund::getAmount);

        // A refund knows its transaction, not its gateway or product, so the transactions in
        // range provide that mapping; a refund of an older payment lands in UNKNOWN rather than
        // being silently attributed to the wrong gateway.
        Map<String, String> gatewayOfTransaction = transactions.stream()
                .filter(t -> t.getGatewayType() != null)
                .collect(Collectors.toMap(PaymentTransaction::getId, t -> t.getGatewayType().name(), (a, b) -> a));
        Map<String, String> typeOfTransaction = transactions.stream()
                .filter(t -> t.getType() != null)
                .collect(Collectors.toMap(PaymentTransaction::getId, t -> t.getType().name(), (a, b) -> a));

        Instant now = Instant.now();
        List<Subscription> active = subscriptionRepository.findByStatus(DomainEnums.SubscriptionStatus.ACTIVE);

        String code = succeeded.stream().map(PaymentTransaction::getCurrency)
                .filter(Objects::nonNull).findFirst().orElse(OpsConstants.REPORTING_CURRENCY);
        return AnalyticsRevenueResponse.builder()
                .from(range.from())
                .to(range.to())
                .grossCollected(Money.of(gross, code))
                .totalRefunded(Money.of(refunded, code))
                .netCollected(Money.of(gross.subtract(refunded), code))
                .succeededCount(succeeded.size())
                .averageTransactionValue(Money.of(succeeded.isEmpty() ? BigDecimal.ZERO
                        : gross.divide(BigDecimal.valueOf(succeeded.size()), 2, RoundingMode.HALF_UP), code))
                .byGateway(breakdown(code, transactions, refunds,
                        t -> t.getGatewayType() == null ? "UNKNOWN" : t.getGatewayType().name(),
                        r -> gatewayOfTransaction.getOrDefault(r.getPaymentTransactionId(), "UNKNOWN")))
                .byProductType(breakdown(code, transactions, refunds,
                        t -> t.getType() == null ? "UNKNOWN" : t.getType().name(),
                        r -> typeOfTransaction.getOrDefault(r.getPaymentTransactionId(), "UNKNOWN")))
                .activeSubscriptions(active.size())
                .subscriptionsExpiringIn30Days(active.stream()
                        .filter(s -> s.getExpiresAt() != null
                                && s.getExpiresAt().isAfter(now)
                                && s.getExpiresAt().isBefore(now.plus(30, ChronoUnit.DAYS)))
                        .count())
                .build();
    }

    private List<AnalyticsRevenueResponse.Breakdown> breakdown(String code, List<PaymentTransaction> transactions,
                                                                   List<Refund> refunds,
                                                                   Function<PaymentTransaction, String> keyOf,
                                                                   Function<Refund, String> refundKeyOf) {
        Map<String, List<PaymentTransaction>> grouped = transactions.stream()
                .collect(Collectors.groupingBy(keyOf, LinkedHashMap::new, Collectors.toList()));
        Map<String, BigDecimal> refundedByKey = refunds.stream()
                .collect(Collectors.groupingBy(refundKeyOf,
                        Collectors.reducing(BigDecimal.ZERO, Refund::getAmount, BigDecimal::add)));

        return grouped.entrySet().stream().map(entry -> {
            List<PaymentTransaction> rows = entry.getValue();
            List<PaymentTransaction> ok = rows.stream()
                    .filter(t -> t.getStatus() == DomainEnums.PaymentStatus.SUCCEEDED)
                    .toList();
            long failed = rows.stream().filter(t -> t.getStatus() == DomainEnums.PaymentStatus.FAILED).count();
            BigDecimal gross = sum(ok, PaymentTransaction::getAmount);
            BigDecimal refunded = refundedByKey.getOrDefault(entry.getKey(), BigDecimal.ZERO);
            long attempted = ok.size() + failed;
            return AnalyticsRevenueResponse.Breakdown.builder()
                    .key(entry.getKey())
                    .gross(Money.of(gross, code))
                    .refunded(Money.of(refunded, code))
                    .net(Money.of(gross.subtract(refunded), code))
                    .succeeded(ok.size())
                    .failed(failed)
                    .successRate(attempted == 0 ? null : percentage(ok.size(), attempted))
                    .build();
        }).sorted(Comparator.comparing((AnalyticsRevenueResponse.Breakdown b) -> b.getGross().value()).reversed()).toList();
    }

    // ------------------------------------------------------------------ demographics

    public AnalyticsDemographicsResponse demographics() {
        List<Profile> profiles = scope().profiles(profileRepository.findByReviewStatus(DomainEnums.ReviewStatus.APPROVED));
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        return AnalyticsDemographicsResponse.builder()
                .approvedProfiles(profiles.size())
                .byGender(group(profiles, p -> p.getGender() == null ? "UNKNOWN" : p.getGender().name(), 0))
                .byAgeBand(group(profiles, p -> ageBand(p, today), 0))
                .byMaritalStatus(group(profiles,
                        p -> p.getMaritalStatus() == null ? "UNKNOWN" : p.getMaritalStatus().name(), 0))
                .byReligion(group(profiles, p -> blankToUnknown(p.getReligion()), 0))
                .byMotherTongue(group(profiles, p -> blankToUnknown(p.getMotherTongue()), 0))
                .byEducation(group(profiles, p -> blankToUnknown(p.getEducation()), 0))
                .byState(group(profiles, p -> blankToUnknown(p.getState()), 0))
                .topCities(group(profiles, p -> blankToUnknown(p.getCity()), OpsConstants.TOP_CITIES))
                .build();
    }

    private String ageBand(Profile profile, LocalDate today) {
        if (profile.getDateOfBirth() == null) {
            return "UNKNOWN";
        }
        int age = Period.between(profile.getDateOfBirth(), today).getYears();
        if (age < 21) {
            return "Under 21";
        }
        if (age < 26) {
            return "21-25";
        }
        if (age < 31) {
            return "26-30";
        }
        if (age < 36) {
            return "31-35";
        }
        if (age < 41) {
            return "36-40";
        }
        if (age < 51) {
            return "41-50";
        }
        return "50+";
    }

    /** Grouped counts that keep the gender split inside each bucket - `limit` 0 means "all". */
    private List<AnalyticsDemographicsResponse.Bucket> group(List<Profile> profiles,
                                                                 Function<Profile, String> keyOf,
                                                                 int limit) {
        Map<String, long[]> tallies = new HashMap<>();
        for (Profile profile : profiles) {
            long[] tally = tallies.computeIfAbsent(keyOf.apply(profile), k -> new long[3]);
            tally[0]++;
            if (profile.getGender() == DomainEnums.Gender.MALE) {
                tally[1]++;
            } else if (profile.getGender() == DomainEnums.Gender.FEMALE) {
                tally[2]++;
            }
        }

        Stream<AnalyticsDemographicsResponse.Bucket> buckets = tallies.entrySet().stream()
                .map(e -> AnalyticsDemographicsResponse.Bucket.builder()
                        .key(e.getKey())
                        .total(e.getValue()[0])
                        .male(e.getValue()[1])
                        .female(e.getValue()[2])
                        .build())
                .sorted(Comparator.comparingLong(AnalyticsDemographicsResponse.Bucket::getTotal).reversed());
        return limit > 0 ? buckets.limit(limit).toList() : buckets.toList();
    }

    private String blankToUnknown(String value) {
        return value == null || value.isBlank() ? "UNKNOWN" : value;
    }

    // ------------------------------------------------------------------ shared helpers

    private <T> AnalyticsTimeSeriesResponse.Series countSeries(String key,
                                                                   List<Instant> buckets,
                                                                   Bucketing bucketing,
                                                                   Collection<T> rows,
                                                                   Function<T, Instant> timestampOf) {
        return sumSeries(key, buckets, bucketing, rows, timestampOf, row -> BigDecimal.ONE);
    }

    private <T> AnalyticsTimeSeriesResponse.Series sumSeries(String key,
                                                                 List<Instant> buckets,
                                                                 Bucketing bucketing,
                                                                 Collection<T> rows,
                                                                 Function<T, Instant> timestampOf,
                                                                 Function<T, BigDecimal> valueOf) {
        Map<Instant, BigDecimal> totals = new HashMap<>();
        for (T row : rows) {
            Instant timestamp = timestampOf.apply(row);
            BigDecimal value = valueOf.apply(row);
            if (timestamp == null || value == null) {
                continue;
            }
            totals.merge(bucketing.bucketFor(timestamp), value, BigDecimal::add);
        }
        // Empty buckets are emitted as zero rather than omitted: a chart with a hole in it reads
        // as missing data, when what actually happened is that nothing happened.
        boolean money = isMoney(key);
        List<Object> values = buckets.stream()
                .map(bucket -> totals.getOrDefault(bucket, BigDecimal.ZERO))
                .map(value -> money ? (Object) Money.of(value, OpsConstants.REPORTING_CURRENCY) : value)
                .toList();
        return AnalyticsTimeSeriesResponse.Series.builder()
                .key(key)
                .unit(money ? "MONEY" : "COUNT")
                .values(values)
                .build();
    }

    private boolean isMoney(String seriesKey) {
        return seriesKey.startsWith("revenue") || seriesKey.equals("refunds");
    }

    private <T> BigDecimal sum(Collection<T> rows, Function<T, BigDecimal> valueOf) {
        return rows.stream()
                .map(valueOf)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Instant oldest(Stream<Instant> instants) {
        return instants.filter(Objects::nonNull).min(Comparator.naturalOrder()).orElse(null);
    }

    private Long median(List<Long> values) {
        if (values.isEmpty()) {
            return null;
        }
        List<Long> sorted = values.stream().sorted().toList();
        int middle = sorted.size() / 2;
        return sorted.size() % 2 == 1
                ? sorted.get(middle)
                : (sorted.get(middle - 1) + sorted.get(middle)) / 2;
    }

    private double percentage(long value, long total) {
        return total == 0 ? 0d
                : BigDecimal.valueOf(value * 100d / total).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    /** A validated, normalised [from, to) window. Defaults to the last 30 days. */
    record Range(Instant from, Instant to) {
        static Range of(Instant from, Instant to) {
            Instant end = to != null ? to : Instant.now();
            Instant start = from != null ? from : end.minus(30, ChronoUnit.DAYS);
            if (!start.isBefore(end)) {
                throw new InvalidAnalyticsRangeException("'from' must be before 'to'",
                        "INVALID_ANALYTICS_RANGE.order");
            }
            if (ChronoUnit.DAYS.between(start, end) > MAX_RANGE_DAYS) {
                throw new InvalidAnalyticsRangeException(
                        "Range must not exceed " + MAX_RANGE_DAYS + " days",
                        "INVALID_ANALYTICS_RANGE.tooWide",
                        new Object[]{MAX_RANGE_DAYS});
            }
            return new Range(start, end);
        }
    }

    /** How a timestamp maps onto the x-axis. */
    enum Bucketing {
        DAY(ChronoUnit.DAYS),
        WEEK(ChronoUnit.WEEKS),
        MONTH(ChronoUnit.MONTHS);

        private final ChronoUnit unit;

        Bucketing(ChronoUnit unit) {
            this.unit = unit;
        }

        static Bucketing parse(String raw) {
            if (raw == null || raw.isBlank()) {
                return DAY;
            }
            try {
                return valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new InvalidAnalyticsRangeException("Interval must be DAY, WEEK or MONTH",
                        "INVALID_ANALYTICS_RANGE.interval");
            }
        }

        Instant bucketFor(Instant timestamp) {
            LocalDate date = timestamp.atZone(ZoneOffset.UTC).toLocalDate();
            LocalDate start = switch (this) {
                case DAY -> date;
                // ISO weeks start on Monday; anchoring anywhere else would make two adjacent
                // charts disagree about which week a Sunday belongs to.
                case WEEK -> date.with(DayOfWeek.MONDAY);
                case MONTH -> date.withDayOfMonth(1);
            };
            return start.atStartOfDay(ZoneOffset.UTC).toInstant();
        }

        List<Instant> buckets(Range range) {
            List<Instant> buckets = new ArrayList<>();
            Instant cursor = bucketFor(range.from());
            while (cursor.isBefore(range.to())) {
                buckets.add(cursor);
                cursor = cursor.atZone(ZoneOffset.UTC).plus(1, unit).toInstant();
            }
            return buckets;
        }
    }
}
