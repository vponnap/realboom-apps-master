package com.railcab.train.reconciliation;

import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.cancellation.PendingCancellationSettler;
import com.railcab.train.irctc.IrctcBookingStatusLookup.IrctcBookingStatus;
import com.railcab.train.irctc.IrctcBookingStatusLookup.Outcome;
import com.railcab.train.irctc.IrctcBookingStatusService;
import com.railcab.train.notification.TrainNotifier;
import com.railcab.train.reconciliation.dto.ReconciliationOutcome;
import com.railcab.train.refund.TrainRefundUseCase;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrainReconciliationServiceTest {

    private static final Instant T0 = Instant.parse("2026-10-05T10:00:00Z");
    private final TrainBookingRepository bookings = mock(TrainBookingRepository.class);
    private final IrctcBookingStatusService status = mock(IrctcBookingStatusService.class);
    private final PendingCancellationSettler settler = mock(PendingCancellationSettler.class);
    private final TrainRefundUseCase refunds = mock(TrainRefundUseCase.class);
    private final TrainNotifier notifier = mock(TrainNotifier.class);
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final ReconciliationDecider decider = new ReconciliationDecider(
            new ReconciliationPolicy(Duration.ofMinutes(5), Duration.ofMinutes(60), 3));
    private ReconciliationStore store;

    @BeforeEach
    void setUp() {
        store = new ReconciliationStore(bookings, decider);
        when(bookings.saveAndFlush(any(TrainBooking.class))).thenAnswer(i -> i.getArgument(0));
    }

    private TrainReconciliationService service(boolean autoRefund) {
        return new TrainReconciliationService(bookings, store, status, settler, refunds, notifier,
                new ReconciliationMetrics(registry), Clock.fixed(T0, ZoneOffset.UTC), true, 60_000, 10,
                Duration.ofSeconds(120), Duration.ofMinutes(30), autoRefund);
    }

    private TrainBooking pending(String payment) {
        TrainBooking b = new TrainBooking();
        b.setId(7L);
        b.setUserId("u1");
        b.setClientTxnId("TXN12345");
        b.setIrctcBookingStatus("PENDING");
        b.setLocalPaymentStatus(payment);
        b.setAttemptsCount(0);
        b.setContactEmail("a@b.c");
        when(bookings.findById(7L)).thenReturn(java.util.Optional.of(b));
        return b;
    }

    private static IrctcBookingStatus answer(Outcome o) {
        return new IrctcBookingStatus("TXN12345", o, o == Outcome.SUCCESS ? "1234567890" : null, "RES1", null, null);
    }

    private double count(String name, String tag, String value) {
        return registry.counter(name, tag, value).count();
    }

    @Test
    void confirmedFailureWithCapturedPaymentFlagsAndAutoRefunds() {
        TrainBooking b = pending("PAID");
        when(status.lookup("TXN12345")).thenReturn(answer(Outcome.FAILED));

        ReconciliationOutcome out = service(true).retry(7L, "system");

        assertThat(out.result()).isEqualTo("FAILED");
        assertThat(b.getIrctcBookingStatus()).isEqualTo("FAILED");
        assertThat(b.getRefundFlaggedAt()).isNotNull();
        verify(refunds).refundUnticketedBooking(7L, "system", true);
        assertThat(count("train.reconciliation.auto_refund", "result", "triggered")).isEqualTo(1.0);
    }

    @Test
    void autoRefundIsGuardedByTheFlag() {
        TrainBooking b = pending("PAID");
        when(status.lookup("TXN12345")).thenReturn(answer(Outcome.FAILED));
        service(false).retry(7L, "system");
        assertThat(b.getRefundFlaggedAt()).isNotNull();
        verify(refunds, never()).refundUnticketedBooking(any(), any(), eq(true));
    }

    @Test
    void unpaidFailureNeverRefunds() {
        TrainBooking b = pending("PENDING");
        when(status.lookup("TXN12345")).thenReturn(answer(Outcome.FAILED));
        service(true).retry(7L, "system");
        assertThat(b.getRefundFlaggedAt()).isNull();
        verify(refunds, never()).refundUnticketedBooking(any(), any(), eq(true));
    }

    @Test
    void refundFailureIsSwallowedAndBookingStaysFlagged() {
        TrainBooking b = pending("PAID");
        when(status.lookup("TXN12345")).thenReturn(answer(Outcome.FAILED));
        when(refunds.refundUnticketedBooking(7L, "system", true)).thenThrow(new IllegalStateException("gateway down"));
        ReconciliationOutcome out = service(true).retry(7L, "system");
        assertThat(out.result()).isEqualTo("FAILED");
        assertThat(b.getRefundFlaggedAt()).isNotNull();
        assertThat(count("train.reconciliation.auto_refund", "result", "failed")).isEqualTo(1.0);
    }

    @Test
    void successSetsPnrAndNotifiesOnce() {
        TrainBooking b = pending("PAID");
        when(status.lookup("TXN12345")).thenReturn(answer(Outcome.SUCCESS));
        TrainReconciliationService svc = service(true);

        assertThat(svc.retry(7L, "system").result()).isEqualTo("CONFIRMED");
        assertThat(b.getPnr()).isEqualTo("1234567890");
        assertThat(b.getReservationId()).isEqualTo("RES1");
        verify(notifier).notifyUser(any(), eq(TrainNotifier.Event.BOOKING_CONFIRMED), anyMap());

        // A second run finds the booking settled and neither asks IRCTC nor notifies again.
        assertThat(svc.retry(7L, "system").result()).isEqualTo("ALREADY_SETTLED");
        verify(notifier, org.mockito.Mockito.times(1)).notifyUser(any(), any(), anyMap());
    }

    @Test
    void unknownAnswerKeepsPendingAndSchedulesBackoff() {
        TrainBooking b = pending("PAID");
        when(status.lookup("TXN12345")).thenReturn(answer(Outcome.UNKNOWN));
        ReconciliationOutcome out = service(true).retry(7L, "system");
        assertThat(out.result()).isEqualTo("STILL_PENDING");
        assertThat(b.getIrctcBookingStatus()).isEqualTo("PENDING");
        assertThat(b.getAttemptsCount()).isEqualTo(1);
        assertThat(b.getNextReconciliationAt()).isEqualTo(OffsetDateTime.ofInstant(T0, ZoneOffset.UTC).plusMinutes(5));
        verify(refunds, never()).refundUnticketedBooking(any(), any(), eq(true));
    }

    @Test
    void lastAllowedAttemptGoesToManualReviewWithoutAutoRefund() {
        TrainBooking b = pending("PAID");
        b.setAttemptsCount(2);
        when(status.lookup("TXN12345")).thenReturn(answer(Outcome.UNKNOWN));
        ReconciliationOutcome out = service(true).retry(7L, "system");
        assertThat(out.result()).isEqualTo("MANUAL_REVIEW");
        assertThat(b.getReconciliationStatus()).isEqualTo("MANUAL_REVIEW");
        assertThat(b.getRefundFlaggedAt()).isNotNull();
        verify(refunds, never()).refundUnticketedBooking(any(), any(), eq(true));
        assertThat(count("train.reconciliation.outcome", "outcome", "manual_review")).isEqualTo(1.0);
    }

    @Test
    void optimisticConflictIsRetriedByRereadingTheBooking() {
        // Three reads happen: retry() looks the booking up, then the store reads it for the first update
        // attempt (which loses the optimistic lock), then re-reads it for the second attempt. A real
        // database hands back fresh state each time, so each read gets its own PENDING row.
        TrainBooking first = pending("PAID");
        TrainBooking lost = pending("PAID");
        TrainBooking reread = pending("PAID");
        when(bookings.findById(7L)).thenReturn(java.util.Optional.of(first), java.util.Optional.of(lost),
                java.util.Optional.of(reread));
        when(status.lookup("TXN12345")).thenReturn(answer(Outcome.SUCCESS));
        when(bookings.saveAndFlush(any(TrainBooking.class)))
                .thenThrow(new OptimisticLockingFailureException("stale"))
                .thenAnswer(i -> i.getArgument(0));
        assertThat(service(true).retry(7L, "system").result()).isEqualTo("CONFIRMED");
        assertThat(reread.getPnr()).isEqualTo("1234567890");
    }

    @Test
    void cycleSkipsBookingsYoungerThanMinAgeAndRetriesFlaggedRefunds() {
        TrainBooking young = pending("PAID");
        young.setCreatedAt(OffsetDateTime.ofInstant(T0, ZoneOffset.UTC).minusSeconds(30));
        TrainBooking flagged = new TrainBooking();
        flagged.setId(9L);
        flagged.setIrctcBookingStatus("FAILED");
        flagged.setReconciliationStatus("COMPLETED");
        flagged.setLocalPaymentStatus("PAID");
        flagged.setRefundStatus("FAILED");
        when(bookings.findDueForReconciliation(any(), eq(10))).thenReturn(List.of(young));
        when(bookings.findFlaggedForRefund(10)).thenReturn(List.of(flagged));
        when(bookings.findPaymentPendingCreatedBefore(any(), org.mockito.ArgumentMatchers.anyInt())).thenReturn(List.of());

        service(true).runCycle();

        verify(status, never()).lookup(any());
        verify(refunds).refundUnticketedBooking(9L, "system", true);
    }
}
