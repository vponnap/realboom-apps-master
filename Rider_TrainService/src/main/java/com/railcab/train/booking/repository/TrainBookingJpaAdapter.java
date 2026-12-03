package com.railcab.train.booking.repository;

import com.railcab.train.booking.persistence.TrainBookingCurrencies;
import com.railcab.train.config.TrainMoneyProperties;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.persistence.TenantSpecifications;
import com.railcab.train.security.TenantAccess;
import com.railcab.train.common.PageResult;
import com.railcab.train.persistence.PageRequests;
import com.railcab.train.persistence.SearchPatterns;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * JPA implementation of {@link TrainBookingRepository}. Active when
 * {@code railcab.train.persistence.type=postgres}. All status arguments are upper-cased before they
 * reach the (upper-casing) queries.
 */
@Repository
@ConditionalOnProperty(prefix = "railcab.train.persistence", name = "type", havingValue = "postgres")
public class TrainBookingJpaAdapter implements TrainBookingRepository {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    private final TrainBookingJpaRepository jpa;
    private final TrainMoneyProperties money;

    /**
     * Creates the adapter.
     *
     * @param jpa   the Spring Data repository
     * @param money the currency for a new amount (railcab.train.currency)
     */
    public TrainBookingJpaAdapter(TrainBookingJpaRepository jpa, TrainMoneyProperties money) {
        this.jpa = jpa;
        this.money = money;
    }

    @Override
    public TrainBooking save(TrainBooking booking) {
        stampNew(booking);
        TrainBookingCurrencies.fill(booking, money.getCurrency());
        return jpa.save(booking);
    }

    @Override
    public TrainBooking saveAndFlush(TrainBooking booking) {
        stampNew(booking);
        TrainBookingCurrencies.fill(booking, money.getCurrency());
        return jpa.saveAndFlush(booking);
    }

    @Override
    public Optional<TrainBooking> findById(Long id) {
        return jpa.findById(id).filter(visible());
    }

    @Override
    public Optional<TrainBooking> findByClientTxnId(String clientTxnId) {
        return jpa.findByClientTxnId(clientTxnId).filter(visible());
    }

    @Override
    public Optional<TrainBooking> findByClientTxnIdAndUserId(String clientTxnId, String userId) {
        return jpa.findByClientTxnIdAndUserId(clientTxnId, userId).filter(visible());
    }

    @Override
    public boolean existsByClientTxnId(String clientTxnId) {
        return jpa.existsByClientTxnId(clientTxnId);
    }

    @Override
    public Optional<TrainBooking> findByPnr(String pnr) {
        return jpa.findFirstByPnrOrderByIdDesc(pnr).filter(visible());
    }

    @Override
    public Optional<TrainBooking> findByRazorpayOrderId(String razorpayOrderId) {
        return jpa.findByRazorpayOrderId(razorpayOrderId).filter(visible());
    }

    @Override
    public Optional<TrainBooking> findByRazorpayPaymentId(String razorpayPaymentId) {
        return jpa.findByRazorpayPaymentId(razorpayPaymentId).filter(visible());
    }

    @Override
    public Optional<TrainBooking> findByRefundReference(String refundReference) {
        return jpa.findByRefundReference(refundReference).filter(visible());
    }

    @Override
    public int consumeCallbackNonce(String clientTxnId, String nonce, OffsetDateTime consumedAt) {
        return jpa.consumeCallbackNonce(clientTxnId, nonce, consumedAt);
    }

    @Override
    public PageResult<TrainBooking> searchForAdmin(TrainBookingAdminFilter filter, int page, int size) {
        return PageResult.from(jpa.findAll(adminSpec(filter), PageRequests.of(page, size, NEWEST_FIRST)));
    }

    @Override
    public List<TrainBooking> findAllForAdmin(TrainBookingAdminFilter filter, int limit) {
        return jpa.findAll(adminSpec(filter), PageRequests.of(0, limit, NEWEST_FIRST)).getContent();
    }

    @Override
    public List<TrainBookingStatusCountRow> countByIrctcBookingStatus() {
        return jpa.countByIrctcStatus();
    }

    @Override
    public TrainDashboardTodayStats findTodayStats(OffsetDateTime from) {
        return jpa.findTodayStats(from);
    }

    @Override
    public TrainDashboardYesterdayStats findYesterdayStats(OffsetDateTime from, OffsetDateTime to) {
        return jpa.findYesterdayStats(from, to);
    }

    @Override
    public long countDistinctUsersSince(OffsetDateTime from) {
        return jpa.countDistinctUsersSince(from);
    }

    @Override
    public long countDistinctUsersBetween(OffsetDateTime from, OffsetDateTime to) {
        return jpa.countDistinctUsersBetween(from, to);
    }

    @Override
    public long countByLocalPaymentStatusUpdatedSince(String localPaymentStatus, OffsetDateTime from) {
        return jpa.countByPaymentStatusUpdatedSince(SearchPatterns.upper(localPaymentStatus), from);
    }

    @Override
    public List<TrainBookingTrendRow> findTrendSince(OffsetDateTime from) {
        return jpa.findTrendSince(from);
    }

    @Override
    public TdrSummaryStats findTdrSummaryBetween(OffsetDateTime from, OffsetDateTime to) {
        return jpa.findTdrSummaryBetween(from, to);
    }

    @Override
    public List<TdrTimeRow> findTdrTimeSeriesBetween(OffsetDateTime from, OffsetDateTime to) {
        return jpa.findTdrTimeSeriesBetween(from, to);
    }

    @Override
    public List<TrainClassStatsRow> findCancelledClassStatsBetween(OffsetDateTime from, OffsetDateTime to) {
        return jpa.findCancelledClassStatsBetween(from, to);
    }

    @Override
    public List<TrainClassStatsRow> findClassDistributionBetween(OffsetDateTime from, OffsetDateTime to) {
        return jpa.findClassDistributionBetween(from, to);
    }

    @Override
    public PerformanceStats findPerformanceStatsBetween(OffsetDateTime from, OffsetDateTime to) {
        return jpa.findPerformanceStatsBetween(from, to);
    }

    @Override
    public List<PerformanceTimeRow> findPerformanceTimeSeriesBetween(OffsetDateTime from, OffsetDateTime to) {
        return jpa.findPerformanceTimeSeriesBetween(from, to);
    }

    @Override
    public List<TrainBooking> findDueForReconciliation(OffsetDateTime now, int limit) {
        return jpa.findDueForReconciliation(now, PageRequests.limit(limit));
    }

    @Override
    public PageResult<TrainBooking> findReconciliationQueue(String irctcBookingStatus, int page, int size) {
        return PageResult.from(jpa.findReconciliationQueue(SearchPatterns.upper(irctcBookingStatus),
                PageRequests.of(page, size)));
    }

    @Override
    public List<TrainBooking> findFailedWithCapturedPayment(int limit) {
        return jpa.findFailedWithCapturedPayment(PageRequests.limit(limit));
    }

    @Override
    public List<TrainBooking> findPaymentPendingCreatedBefore(OffsetDateTime createdBefore, int limit) {
        return jpa.findPaymentPendingCreatedBefore(createdBefore, PageRequests.limit(limit));
    }

    @Override
    public List<TrainBooking> findPaidAwaitingIrctcUpdatedBefore(OffsetDateTime updatedBefore, int limit) {
        return jpa.findPaidAwaitingIrctcUpdatedBefore(updatedBefore, PageRequests.limit(limit));
    }

    @Override
    public List<TrainBooking> findStuckRefunds(int limit) {
        return jpa.findStuckRefunds(PageRequests.limit(limit));
    }

    @Override
    public List<TrainBooking> findRefundEligible(int limit) {
        return jpa.findRefundEligible(PageRequests.limit(limit));
    }

    @Override
    public List<TrainBooking> findTdrPending(int limit) {
        return jpa.findTdrPending(PageRequests.limit(limit));
    }

    @Override
    public List<TrainBooking> findByRefundStatus(String refundStatus, int limit) {
        return jpa.findByRefundStatus(SearchPatterns.upper(refundStatus), PageRequests.limit(limit));
    }

    @Override
    public List<TrainBooking> findFlaggedForRefund(int limit) {
        return jpa.findFlaggedForRefund(PageRequests.limit(limit));
    }

    @Override
    public List<TrainBooking> findUpcomingForUser(String userId, LocalDate today, List<String> excludedStatuses,
                                                  int page, int size) {
        return jpa.findUpcomingForUser(userId, today, SearchPatterns.upperNonEmpty(excludedStatuses),
                PageRequests.of(page, size));
    }

    @Override
    public List<TrainBooking> findPastForUser(String userId, LocalDate today, List<String> excludedStatuses,
                                              int page, int size) {
        return jpa.findPastForUser(userId, today, SearchPatterns.upperNonEmpty(excludedStatuses),
                PageRequests.of(page, size));
    }

    @Override
    public List<TrainBooking> findCanceledForUser(String userId, List<String> canceledStatuses, int page, int size) {
        return jpa.findCanceledForUser(userId, SearchPatterns.upperNonEmpty(canceledStatuses),
                PageRequests.of(page, size));
    }

    @Override
    public PageResult<TrainBooking> findByUserId(String userId, int page, int size) {
        return PageResult.from(jpa.findByUserIdOrderByCreatedAtDesc(userId, PageRequests.of(page, size)));
    }

    /** A new booking belongs to the caller's organization (null when the caller has none). */
    private static void stampNew(TrainBooking booking) {
        if (booking.getId() == null && booking.getTenantId() == null) {
            booking.setTenantId(TenantAccess.stamp());
        }
    }

    /** Another organization's booking looks absent. */
    private static java.util.function.Predicate<TrainBooking> visible() {
        return booking -> TenantAccess.canSee(booking.getTenantId());
    }

    private static Specification<TrainBooking> adminSpec(TrainBookingAdminFilter filter) {
        TrainBookingAdminFilter f = filter == null ? TrainBookingAdminFilter.none() : filter;
        return (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            all.add(TenantSpecifications.visible(root, cb));
            Expression<String> status = cb.upper(root.get("irctcBookingStatus"));
            if (SearchPatterns.hasAny(f.includeStatuses())) {
                all.add(status.in(SearchPatterns.upperNonEmpty(f.includeStatuses())));
            }
            if (SearchPatterns.hasAny(f.excludeStatuses())) {
                all.add(cb.not(status.in(SearchPatterns.upperNonEmpty(f.excludeStatuses()))));
            }
            if (f.journeyFrom() != null) {
                all.add(cb.greaterThanOrEqualTo(root.<LocalDate>get("journeyDate"), f.journeyFrom()));
            }
            if (f.journeyTo() != null) {
                all.add(cb.lessThanOrEqualTo(root.<LocalDate>get("journeyDate"), f.journeyTo()));
            }
            if (f.travelClass() != null && !f.travelClass().isBlank()) {
                all.add(cb.equal(cb.upper(root.<String>get("jClass")), SearchPatterns.upper(f.travelClass())));
            }
            Expression<String> payment = cb.upper(root.get("localPaymentStatus"));
            if (SearchPatterns.hasAny(f.includePaymentStatuses())) {
                all.add(payment.in(SearchPatterns.upperNonEmpty(f.includePaymentStatuses())));
            }
            if (SearchPatterns.hasAny(f.excludePaymentStatuses())) {
                all.add(cb.not(payment.in(SearchPatterns.upperNonEmpty(f.excludePaymentStatuses()))));
            }
            String pattern = SearchPatterns.contains(f.search());
            if (pattern != null) {
                List<Predicate> any = new ArrayList<>();
                for (String field : List.of("pnr", "clientTxnId", "trainNo", "userId", "irctcUserLogin",
                        "contactMobile", "contactEmail")) {
                    any.add(cb.like(cb.lower(root.<String>get(field)), pattern, SearchPatterns.ESCAPE));
                }
                any.add(cb.like(root.get("id").as(String.class), pattern, SearchPatterns.ESCAPE));
                all.add(cb.or(any.toArray(new Predicate[0])));
            }
            return cb.and(all.toArray(new Predicate[0]));
        };
    }
}
