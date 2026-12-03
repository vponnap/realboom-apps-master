package com.railcab.train.persistence;

import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingAdminFilter;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.booking.repository.TrainBookingStatusCountRow;
import com.railcab.train.booking.repository.TrainClassStatsRow;
import com.railcab.train.booking.repository.TrainDashboardTodayStats;
import com.railcab.train.common.PageResult;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@PersistenceTest
class TrainBookingRepositoryTest {

    @Autowired
    private TrainBookingRepository bookings;
    @Autowired
    private EntityManager em;
    @Autowired
    private PlatformTransactionManager txManager;

    private TrainBooking save(TrainBooking b) {
        return bookings.saveAndFlush(b);
    }

    @Test
    void savesAndFindsByClientTxnIdAndRoundTripsMoneyAndJson() {
        TrainBooking b = Fixtures.booking("user-1", "TXN-1");
        b.setPlatformCommissionPct(new BigDecimal("2.500"));
        save(b);
        em.clear();

        TrainBooking found = bookings.findByClientTxnId("TXN-1").orElseThrow();
        assertThat(found.getId()).isNotNull();
        assertThat(found.getVersion()).isNotNull();
        assertThat(found.getUserId()).isEqualTo("user-1");
        assertThat(found.getTotalAmount()).isEqualByComparingTo("1500.50");
        assertThat(found.getPlatformCommissionPct()).isEqualByComparingTo("2.5");
        assertThat(found.getPassengers()).contains("\"name\"");
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.getUpdatedAt()).isNotNull();
        assertThat(found.getRefundStatus()).isEqualTo("NONE");
        assertThat(bookings.findByClientTxnIdAndUserId("TXN-1", "user-1")).isPresent();
        assertThat(bookings.findByClientTxnIdAndUserId("TXN-1", "other")).isEmpty();
        assertThat(bookings.existsByClientTxnId("TXN-1")).isTrue();
        assertThat(bookings.findByClientTxnId("nope")).isEmpty();
    }

    @Test
    void everySetAmountIsStoredWithTheConfiguredCurrency_andAnExistingCurrencyIsKept() {
        TrainBooking b = Fixtures.booking("user-1", "TXN-CUR");
        b.setPaidAmount(new java.math.BigDecimal("99.50"));
        b.setRefundAmount(new java.math.BigDecimal("10.00"));
        b.setRefundAmountCurrency("AED");
        save(b);
        em.clear();

        TrainBooking found = bookings.findByClientTxnId("TXN-CUR").orElseThrow();
        assertThat(found.getPaidAmountCurrency()).isEqualTo("INR");
        assertThat(found.getRefundAmountCurrency()).isEqualTo("AED");
        assertThat(found.getRefundedAmountCurrency()).isNull();
    }

    @Test
    void duplicateClientTxnIdIsRejected() {
        save(Fixtures.booking("user-1", "TXN-DUP"));
        assertThatThrownBy(() -> save(Fixtures.booking("user-2", "TXN-DUP")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateRazorpayPaymentIdIsRejectedButManyNullsAreAllowed() {
        save(Fixtures.booking("u", "A"));
        save(Fixtures.booking("u", "B"));
        TrainBooking c = Fixtures.booking("u", "C");
        c.setRazorpayPaymentId("pay_1");
        save(c);
        TrainBooking d = Fixtures.booking("u", "D");
        d.setRazorpayPaymentId("pay_1");
        assertThatThrownBy(() -> save(d)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void lookupsByPnrOrderPaymentAndRefundReference() {
        TrainBooking b = Fixtures.booking("u", "L1");
        b.setPnr("1234567890");
        b.setRazorpayOrderId("order_1");
        b.setRazorpayPaymentId("pay_1");
        b.setRefundReference("ref_1");
        save(b);
        assertThat(bookings.findByPnr("1234567890")).isPresent();
        assertThat(bookings.findByRazorpayOrderId("order_1")).isPresent();
        assertThat(bookings.findByRazorpayPaymentId("pay_1")).isPresent();
        assertThat(bookings.findByRefundReference("ref_1")).isPresent();
        assertThat(bookings.findByRefundReference("zzz")).isEmpty();
    }

    @Test
    void optimisticLockingConflictSurfaces() {
        // The test method runs in a rolled-back transaction; use independent transactions here.
        TransactionTemplate tx = new TransactionTemplate(txManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            Long id = tx.execute(s -> bookings.save(Fixtures.booking("u", "OPT-1")).getId());

            TrainBooking stale = tx.execute(s -> {
                TrainBooking loaded = bookings.findById(id).orElseThrow();
                em.detach(loaded);
                return loaded;
            });
            tx.executeWithoutResult(s -> {
                TrainBooking fresh = bookings.findById(id).orElseThrow();
                fresh.setPnr("PNR-NEW");
                bookings.saveAndFlush(fresh);
            });

            stale.setPnr("PNR-STALE");
            assertThatThrownBy(() -> tx.executeWithoutResult(s -> bookings.saveAndFlush(stale)))
                    .isInstanceOf(OptimisticLockingFailureException.class);
        } finally {
            tx.executeWithoutResult(s -> em.createQuery("delete from TrainBooking").executeUpdate());
        }
    }

    @Test
    void adminListFiltersAndPages() {
        for (int i = 0; i < 5; i++) {
            TrainBooking b = Fixtures.booking("u" + i, "ADM-" + i);
            b.setIrctcBookingStatus(i < 3 ? "CONFIRMED" : "failed");
            b.setPnr(i == 0 ? "PNR00099" : null);
            b.setJourneyDate(LocalDate.of(2030, 1, 10 + i));
            save(b);
        }
        PageResult<TrainBooking> all = bookings.searchForAdmin(TrainBookingAdminFilter.none(), 0, 2);
        assertThat(all.totalElements()).isEqualTo(5);
        assertThat(all.totalPages()).isEqualTo(3);
        assertThat(all.content()).hasSize(2);

        PageResult<TrainBooking> confirmed = bookings.searchForAdmin(
                new TrainBookingAdminFilter(List.of("confirmed"), null, null, null, null), 0, 10);
        assertThat(confirmed.totalElements()).isEqualTo(3);

        PageResult<TrainBooking> notConfirmed = bookings.searchForAdmin(
                new TrainBookingAdminFilter(null, List.of("CONFIRMED"), null, null, null), 0, 10);
        assertThat(notConfirmed.totalElements()).isEqualTo(2);

        PageResult<TrainBooking> dated = bookings.searchForAdmin(
                new TrainBookingAdminFilter(null, null, LocalDate.of(2030, 1, 12), LocalDate.of(2030, 1, 13), null), 0, 10);
        assertThat(dated.totalElements()).isEqualTo(2);

        assertThat(bookings.searchForAdmin(new TrainBookingAdminFilter(null, null, null, null, "pnr00099"), 0, 10)
                .content()).extracting(TrainBooking::getClientTxnId).containsExactly("ADM-0");
        assertThat(bookings.searchForAdmin(new TrainBookingAdminFilter(null, null, null, null, "adm-3"), 0, 10)
                .totalElements()).isEqualTo(1);
        assertThat(bookings.searchForAdmin(new TrainBookingAdminFilter(null, null, null, null, "%"), 0, 10)
                .totalElements()).isZero();
        assertThat(bookings.findAllForAdmin(TrainBookingAdminFilter.none(), 3)).hasSize(3);
    }

    @Test
    void adminListFiltersByTravelClassAndPaymentStatus() {
        String[] classes = {"3A", "3A", "SL", "2A", "SL"};
        String[] payments = {"PAID", "PAID", "FAILED", "REFUNDED", "PENDING"};
        for (int i = 0; i < 5; i++) {
            TrainBooking b = Fixtures.booking("u" + i, "CLS-" + i);
            b.setJClass(classes[i]);
            b.setLocalPaymentStatus(payments[i]);
            save(b);
        }
        assertThat(bookings.searchForAdmin(new TrainBookingAdminFilter(null, null, null, null, null, "3a", null, null), 0, 10)
                .totalElements()).isEqualTo(2);
        assertThat(bookings.searchForAdmin(new TrainBookingAdminFilter(null, null, null, null, null, "SL", null, null), 0, 10)
                .totalElements()).isEqualTo(2);
        assertThat(bookings.searchForAdmin(new TrainBookingAdminFilter(null, null, null, null, null, null,
                List.of("paid"), null), 0, 10).totalElements()).isEqualTo(2);
        // "Pending" in the admin screen is everything that is not paid, failed or refunded.
        assertThat(bookings.searchForAdmin(new TrainBookingAdminFilter(null, null, null, null, null, null,
                null, List.of("PAID", "FAILED", "REFUNDED")), 0, 10).content())
                .extracting(TrainBooking::getClientTxnId).containsExactly("CLS-4");
        assertThat(bookings.searchForAdmin(new TrainBookingAdminFilter(null, null, null, null, null, "3A",
                List.of("PAID"), null), 0, 10).totalElements()).isEqualTo(2);
        assertThat(bookings.searchForAdmin(new TrainBookingAdminFilter(null, null, null, null, null, "SL",
                List.of("PAID"), null), 0, 10).totalElements()).isZero();
        assertThat(bookings.findAllForAdmin(new TrainBookingAdminFilter(null, null, null, null, null, "2A", null, null), 10))
                .extracting(TrainBooking::getClientTxnId).containsExactly("CLS-3");
    }

    @Test
    void statusCountsAndDashboardAggregates() {
        save(withStatus("S1", "CONFIRMED", "PAID", "100.00"));
        save(withStatus("S2", "CONFIRMED", "PAID", "200.00"));
        save(withStatus("S3", "FAILED", "PAID", "50.00"));
        save(withStatus("S4", "PENDING", "PENDING", "10.00"));
        save(withStatus("S5", "CANCELLED", "REFUNDED", "70.00"));

        Map<String, Long> counts = bookings.countByIrctcBookingStatus().stream()
                .collect(Collectors.toMap(TrainBookingStatusCountRow::irctcBookingStatus, TrainBookingStatusCountRow::count));
        assertThat(counts).containsEntry("CONFIRMED", 2L).containsEntry("FAILED", 1L)
                .containsEntry("PENDING", 1L).containsEntry("CANCELLED", 1L);

        OffsetDateTime from = OffsetDateTime.now().minusDays(1);
        TrainDashboardTodayStats today = bookings.findTodayStats(from);
        assertThat(today.total()).isEqualTo(5);
        assertThat(today.confirmed()).isEqualTo(2);
        assertThat(today.failed()).isEqualTo(1);
        assertThat(today.pending()).isEqualTo(1);
        assertThat(today.revenue()).isEqualByComparingTo("430.00");
        assertThat(bookings.findYesterdayStats(from, OffsetDateTime.now().plusDays(1)).confirmed()).isEqualTo(2);
        assertThat(bookings.countDistinctUsersSince(from)).isEqualTo(1);
        assertThat(bookings.countByLocalPaymentStatusUpdatedSince("paid", from)).isEqualTo(3);
        assertThat(bookings.findTrendSince(from)).hasSize(5);

        OffsetDateTime to = OffsetDateTime.now().plusDays(1);
        assertThat(bookings.findTdrSummaryBetween(from, to).totalCancelled()).isEqualTo(1);
        assertThat(bookings.findTdrSummaryBetween(from, to).refundProcessed()).isEqualTo(1);
        assertThat(bookings.findPerformanceStatsBetween(from, to).confirmed()).isEqualTo(2);
        assertThat(bookings.findPerformanceStatsBetween(from, to).refunded()).isEqualTo(1);
        List<TrainClassStatsRow> byClass = bookings.findClassDistributionBetween(from, to);
        assertThat(byClass).hasSize(1);
        assertThat(byClass.get(0).count()).isEqualTo(5);
        assertThat(byClass.get(0).amount()).isEqualByComparingTo("430.00");
        assertThat(bookings.findTdrTimeSeriesBetween(from, to)).hasSize(1);
        assertThat(bookings.findPerformanceTimeSeriesBetween(from, to)).hasSize(5);
        assertThat(bookings.findCancelledClassStatsBetween(from, to)).hasSize(1);
    }

    @Test
    void reconciliationDueQuery() {
        OffsetDateTime now = OffsetDateTime.now();
        TrainBooking never = withStatus("R1", "PENDING", "PAID", "10.00");
        TrainBooking due = withStatus("R2", "PENDING", "PAID", "10.00");
        due.setNextReconciliationAt(now.minusMinutes(5));
        TrainBooking later = withStatus("R3", "PENDING", "PAID", "10.00");
        later.setNextReconciliationAt(now.plusMinutes(30));
        TrainBooking done = withStatus("R4", "CONFIRMED", "PAID", "10.00");
        done.setNextReconciliationAt(now.minusMinutes(5));
        save(never);
        save(due);
        save(later);
        save(done);

        assertThat(bookings.findDueForReconciliation(now, 10))
                .extracting(TrainBooking::getClientTxnId).containsExactlyInAnyOrder("R1", "R2");
        assertThat(bookings.findDueForReconciliation(now, 1)).hasSize(1);
        assertThat(bookings.findDueForReconciliation(now.plusHours(1), 10)).hasSize(3);
        assertThat(bookings.findReconciliationQueue("pending", 0, 10).totalElements()).isEqualTo(3);
    }

    @Test
    void stuckPaymentAndRefundLookups() {
        OffsetDateTime now = OffsetDateTime.now();
        TrainBooking unverified = withStatus("P1", "PENDING", "PENDING", "10.00");
        unverified.setRazorpayOrderId("order_p1");
        TrainBooking paidNoPnr = withStatus("P2", "PENDING", "PAID", "10.00");
        TrainBooking failedPaid = withStatus("P3", "FAILED", "PAID", "10.00");
        failedPaid.setRazorpayPaymentId("pay_p3");
        failedPaid.setRefundFlaggedAt(now);
        TrainBooking refunded = withStatus("P4", "FAILED", "REFUNDED", "10.00");
        refunded.setRefundStatus("REFUNDED");
        refunded.setRefundFlaggedAt(now);
        save(unverified);
        save(paidNoPnr);
        save(failedPaid);
        save(refunded);

        assertThat(bookings.findPaymentPendingCreatedBefore(now.plusMinutes(1), 10))
                .extracting(TrainBooking::getClientTxnId).containsExactly("P1");
        assertThat(bookings.findPaymentPendingCreatedBefore(now.minusDays(1), 10)).isEmpty();
        assertThat(bookings.findPaidAwaitingIrctcUpdatedBefore(now.plusMinutes(1), 10))
                .extracting(TrainBooking::getClientTxnId).containsExactly("P2");
        assertThat(bookings.findStuckRefunds(10)).extracting(TrainBooking::getClientTxnId)
                .containsExactlyInAnyOrder("P2", "P3");
        assertThat(bookings.findFailedWithCapturedPayment(10)).extracting(TrainBooking::getClientTxnId)
                .containsExactly("P3");
        assertThat(bookings.findFlaggedForRefund(10)).extracting(TrainBooking::getClientTxnId).containsExactly("P3");
        assertThat(bookings.findByRefundStatus("refunded", 10)).extracting(TrainBooking::getClientTxnId)
                .containsExactly("P4");
        assertThat(bookings.findRefundEligible(10)).extracting(TrainBooking::getClientTxnId).containsExactly("P4");
    }

    @Test
    void cancelledAndTdrPendingLookups() {
        save(withStatus("T1", "CANCELLED", "PAID", "10.00"));
        save(withStatus("T2", "PARTIALLY_CANCELLED", "REFUNDED", "10.00"));
        save(withStatus("T3", "CONFIRMED", "PAID", "10.00"));
        assertThat(bookings.findTdrPending(10)).extracting(TrainBooking::getClientTxnId).containsExactly("T1");
        assertThat(bookings.findRefundEligible(10)).hasSize(2);
    }

    @Test
    void userTabsAndOwnership() {
        LocalDate today = LocalDate.of(2030, 1, 15);
        save(journey("U1", "u", today.plusDays(2), "CONFIRMED", "PAID"));
        save(journey("U2", "u", today.plusDays(1), "CONFIRMED", "PAID"));
        save(journey("U3", "u", today.minusDays(3), "CONFIRMED", "PAID"));
        save(journey("U4", "u", today.plusDays(5), "CANCELLED", "REFUNDED"));
        save(journey("U5", "someone-else", today.plusDays(1), "CONFIRMED", "PAID"));

        List<String> hidden = List.of("cancelled", "REFUNDED", "FAILED");
        assertThat(bookings.findUpcomingForUser("u", today, hidden, 0, 10))
                .extracting(TrainBooking::getClientTxnId).containsExactly("U2", "U1");
        assertThat(bookings.findPastForUser("u", today, hidden, 0, 10))
                .extracting(TrainBooking::getClientTxnId).containsExactly("U3");
        assertThat(bookings.findCanceledForUser("u", List.of("CANCELLED", "REFUNDED"), 0, 10))
                .extracting(TrainBooking::getClientTxnId).containsExactly("U4");
        assertThat(bookings.findUpcomingForUser("u", today, List.of(), 0, 10)).hasSize(3);
        assertThat(bookings.findByUserId("u", 0, 2).totalElements()).isEqualTo(4);
    }

    @Test
    void callbackNonceCanBeConsumedOnlyOnce() {
        TrainBooking b = Fixtures.booking("u", "CB-1");
        b.setCallbackNonce("nonce-1");
        Long id = save(b).getId();
        em.clear();
        OffsetDateTime now = OffsetDateTime.now();

        assertThat(bookings.consumeCallbackNonce("CB-1", "wrong", now)).isZero();
        assertThat(bookings.consumeCallbackNonce("CB-1", "nonce-1", now)).isEqualTo(1);
        assertThat(bookings.consumeCallbackNonce("CB-1", "nonce-1", now)).isZero();
        TrainBooking reloaded = bookings.findById(id).orElseThrow();
        assertThat(reloaded.getCallbackConsumedAt()).isNotNull();
        assertThat(reloaded.getVersion()).isEqualTo(1L);
    }

    private TrainBooking withStatus(String txn, String irctc, String payment, String total) {
        TrainBooking b = Fixtures.booking("u", txn);
        b.setIrctcBookingStatus(irctc);
        b.setLocalPaymentStatus(payment);
        b.setTotalAmount(new BigDecimal(total));
        return b;
    }

    private TrainBooking journey(String txn, String user, LocalDate date, String irctc, String payment) {
        TrainBooking b = withStatus(txn, irctc, payment, "10.00");
        b.setUserId(user);
        b.setJourneyDate(date);
        return b;
    }
}
