package com.railcab.train.reconciliation;

import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.irctc.IrctcBookingStatusLookup.IrctcBookingStatus;
import com.railcab.train.irctc.IrctcBookingStatusLookup.Outcome;
import com.railcab.train.reconciliation.ReconciliationDecider.Action;
import com.railcab.train.reconciliation.ReconciliationDecider.Decision;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class ReconciliationDeciderTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-10-05T10:00:00Z");
    private final ReconciliationPolicy policy = new ReconciliationPolicy(Duration.ofMinutes(5), Duration.ofMinutes(60), 4);
    private final ReconciliationDecider decider = new ReconciliationDecider(policy);

    private static TrainBooking booking(int attempts, String payment) {
        TrainBooking b = new TrainBooking();
        b.setIrctcBookingStatus("PENDING");
        b.setAttemptsCount(attempts);
        b.setLocalPaymentStatus(payment);
        return b;
    }

    private static IrctcBookingStatus answer(Outcome o) {
        return new IrctcBookingStatus("TXN", o, o == Outcome.SUCCESS ? "1234567890" : null, null, null, null);
    }

    @Test
    void successConfirmsAndStopsPolling() {
        Decision d = decider.decide(booking(0, "PAID"), answer(Outcome.SUCCESS), NOW);
        assertThat(d.action()).isEqualTo(Action.CONFIRMED);
        assertThat(d.irctcStatus()).isEqualTo("SUCCESS");
        assertThat(d.reconciliationStatus()).isEqualTo("COMPLETED");
        assertThat(d.nextReconciliationAt()).isNull();
        assertThat(d.flagRefund()).isFalse();
    }

    @Test
    void failedAndPaidFlagsAndAllowsAutoRefund() {
        Decision d = decider.decide(booking(1, "PAID"), answer(Outcome.FAILED), NOW);
        assertThat(d.action()).isEqualTo(Action.FAILED);
        assertThat(d.flagRefund()).isTrue();
        assertThat(d.autoRefund()).isTrue();
    }

    @Test
    void failedButUnpaidIsNotFlaggedNorRefunded() {
        Decision d = decider.decide(booking(1, "PENDING"), answer(Outcome.FAILED), NOW);
        assertThat(d.flagRefund()).isFalse();
        assertThat(d.autoRefund()).isFalse();
    }

    @Test
    void failedWithRefundAlreadyStartedDoesNotRefundAgain() {
        TrainBooking b = booking(1, "PAID");
        b.setRefundStatus("PROCESSING");
        Decision d = decider.decide(b, answer(Outcome.FAILED), NOW);
        assertThat(d.flagRefund()).isFalse();
        assertThat(d.autoRefund()).isFalse();
        TrainBooking withId = booking(1, "PAID");
        withId.setRazorpayRefundId("rfnd_1");
        assertThat(decider.decide(withId, answer(Outcome.FAILED), NOW).autoRefund()).isFalse();
    }

    @Test
    void pendingAndUnknownBackOffExponentiallyThenCap() {
        assertThat(decider.decide(booking(0, "PAID"), answer(Outcome.PENDING), NOW).nextReconciliationAt()).isEqualTo(NOW.plusMinutes(5));
        assertThat(decider.decide(booking(1, "PAID"), answer(Outcome.UNKNOWN), NOW).nextReconciliationAt()).isEqualTo(NOW.plusMinutes(10));
        assertThat(decider.decide(booking(2, "PAID"), answer(Outcome.UNKNOWN), NOW).nextReconciliationAt()).isEqualTo(NOW.plusMinutes(20));
        assertThat(policy.nextCheck(10, NOW)).isEqualTo(NOW.plusMinutes(60));
        assertThat(policy.nextCheck(500, NOW)).isEqualTo(NOW.plusMinutes(60));
    }

    @Test
    void stillPendingKeepsStatusPending() {
        Decision d = decider.decide(booking(0, "PAID"), answer(Outcome.UNKNOWN), NOW);
        assertThat(d.action()).isEqualTo(Action.STILL_PENDING);
        assertThat(d.irctcStatus()).isEqualTo("PENDING");
        assertThat(d.reconciliationStatus()).isEqualTo("PENDING");
        assertThat(d.attemptNumber()).isEqualTo(1);
    }

    @Test
    void maxAttemptsMovesToManualReviewFlaggedButNeverAutoRefunded() {
        Decision d = decider.decide(booking(3, "PAID"), answer(Outcome.UNKNOWN), NOW);
        assertThat(d.action()).isEqualTo(Action.MANUAL_REVIEW);
        assertThat(d.reconciliationStatus()).isEqualTo("MANUAL_REVIEW");
        assertThat(d.irctcStatus()).isEqualTo("FAILED");
        assertThat(d.nextReconciliationAt()).isNull();
        assertThat(d.flagRefund()).isTrue();
        assertThat(d.autoRefund()).isFalse();
    }

    @Test
    void manualReviewBookingStaysThereOnInconclusiveRetryButCanBeConfirmed() {
        TrainBooking b = booking(5, "PAID");
        b.setIrctcBookingStatus("FAILED");
        b.setReconciliationStatus("MANUAL_REVIEW");
        assertThat(ReconciliationDecider.isReconcilable(b)).isTrue();
        assertThat(decider.decide(b, answer(Outcome.UNKNOWN), NOW).action()).isEqualTo(Action.MANUAL_REVIEW);
        assertThat(decider.decide(b, answer(Outcome.SUCCESS), NOW).action()).isEqualTo(Action.CONFIRMED);
    }

    @Test
    void settledBookingIsNotReconcilable() {
        TrainBooking b = booking(1, "PAID");
        b.setIrctcBookingStatus("SUCCESS");
        b.setReconciliationStatus("COMPLETED");
        assertThat(ReconciliationDecider.isReconcilable(b)).isFalse();
    }
}
