package com.railcab.train.refund;

import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.cancellation.repository.TrainCancellationRepository;
import com.railcab.train.notification.TrainNotifier;
import com.railcab.train.notification.TrainNotifier.Event;
import com.railcab.train.payment.TrainPaymentGateway;
import com.railcab.train.payment.TrainPaymentGateway.GatewayRefund;
import com.railcab.train.refund.TrainRefundUseCase.RefundOutcome;
import com.railcab.train.refund.TrainRefundUseCase.Status;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.support.TransactionOperations;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TrainRefundServiceTest {

    private TrainBookingRepository bookings;
    private TrainCancellationRepository cancellations;
    private TrainPaymentGateway gateway;
    private TrainNotifier notifier;
    private TrainRefundService service;

    @BeforeEach
    void setUp() {
        bookings = mock(TrainBookingRepository.class);
        cancellations = mock(TrainCancellationRepository.class);
        gateway = mock(TrainPaymentGateway.class);
        notifier = mock(TrainNotifier.class);
        when(bookings.saveAndFlush(any(TrainBooking.class))).thenAnswer(i -> i.getArgument(0));
        service = new TrainRefundService(bookings, cancellations, gateway, notifier, TransactionOperations.withoutTransaction());
    }

    private static TrainBooking failedPaidBooking() {
        TrainBooking b = new TrainBooking();
        b.setId(1L);
        b.setUserId("user-1");
        b.setClientTxnId("TXN-1");
        b.setIrctcBookingStatus("FAILED");
        b.setLocalPaymentStatus("PAID");
        b.setRazorpayPaymentId("pay_1");
        b.setPaidAmount(new BigDecimal("450.00"));
        b.setRefundStatus("NONE");
        b.setContactEmail("a@example.com");
        b.setContactMobile("9999999999");
        return b;
    }

    private static TrainBooking cancelledPaidBooking(String paid) {
        TrainBooking b = failedPaidBooking();
        b.setIrctcBookingStatus("PARTIALLY_CANCELLED");
        b.setPnr("1234567890");
        b.setPaidAmount(new BigDecimal(paid));
        return b;
    }

    private static TrainCancellation cancellation(Long id, Long bookingId, String refund) {
        TrainCancellation c = new TrainCancellation();
        c.setId(id);
        c.setBookingId(bookingId);
        c.setRefundAmount(refund == null ? null : new BigDecimal(refund));
        return c;
    }

    private static GatewayRefund processed(String id, String amount) {
        return new GatewayRefund(id, "pay_1", new BigDecimal(amount), "processed");
    }

    // ---- eligibility matrix ----

    @Test
    void unticketedEligibilityMatrix() {
        Map<String, Consumer<TrainBooking>> blockedCases = new LinkedHashMap<>();
        blockedCases.put("irctc confirmed", b -> b.setIrctcBookingStatus("CONFIRMED"));
        blockedCases.put("irctc pending", b -> b.setIrctcBookingStatus("PENDING"));
        blockedCases.put("has pnr", b -> b.setPnr("1234567890"));
        blockedCases.put("payment pending", b -> b.setLocalPaymentStatus("PENDING"));
        blockedCases.put("no payment id", b -> b.setRazorpayPaymentId(null));
        blockedCases.put("no paid amount", b -> b.setPaidAmount(null));
        blockedCases.put("zero paid amount", b -> b.setPaidAmount(BigDecimal.ZERO));
        Map<String, Status> expected = new LinkedHashMap<>();
        for (String name : blockedCases.keySet()) {
            expected.put(name, Status.NOT_ELIGIBLE);
        }
        blockedCases.put("refund processing", b -> b.setRefundStatus("PROCESSING"));
        expected.put("refund processing", Status.PROCESSING);
        blockedCases.put("refund done", b -> b.setRefundStatus("REFUNDED"));
        expected.put("refund done", Status.ALREADY_REFUNDED);
        blockedCases.put("payment refunded", b -> b.setLocalPaymentStatus("REFUNDED"));
        expected.put("payment refunded", Status.ALREADY_REFUNDED);

        blockedCases.forEach((name, mutate) -> {
            TrainBooking b = failedPaidBooking();
            mutate.accept(b);
            when(bookings.findById(1L)).thenReturn(Optional.of(b));
            RefundOutcome outcome = service.refundUnticketedBooking(1L, "admin-1", false);
            assertThat(outcome.status()).as(name).isEqualTo(expected.get(name));
        });
        verifyNoInteractions(gateway);
        verifyNoInteractions(notifier);
    }

    @Test
    void unticketedStartableRefundStatusesAreAccepted() {
        for (String refundStatus : List.of("NONE", "PENDING", "FAILED")) {
            TrainBooking b = failedPaidBooking();
            b.setRefundStatus(refundStatus);
            when(bookings.findById(1L)).thenReturn(Optional.of(b));
            when(gateway.refund(any(), any(), any())).thenReturn(processed("rfnd_1", "450.00"));
            assertThat(service.refundUnticketedBooking(1L, "admin-1", false).status()).as(refundStatus).isEqualTo(Status.REFUNDED);
        }
    }

    // ---- happy path and ordering ----

    @Test
    void marksProcessingBeforeCallingGatewayThenRecordsRefund() {
        TrainBooking b = failedPaidBooking();
        when(bookings.findById(1L)).thenReturn(Optional.of(b));
        // At the moment the gateway is called the marker must already be committed on the booking.
        doAnswer(inv -> {
            assertThat(b.getRefundStatus()).isEqualTo("PROCESSING");
            assertThat(b.getRefundReference()).isEqualTo("RF-1-0-45000");
            return processed("rfnd_1", "450.00");
        }).when(gateway).refund("pay_1", new BigDecimal("450.00"), "RF-1-0-45000");

        RefundOutcome outcome = service.refundUnticketedBooking(1L, "admin-1", false);

        InOrder order = inOrder(bookings, gateway, notifier);
        order.verify(bookings).saveAndFlush(any(TrainBooking.class));
        order.verify(gateway).refund("pay_1", new BigDecimal("450.00"), "RF-1-0-45000");
        order.verify(bookings).saveAndFlush(any(TrainBooking.class));
        order.verify(notifier).notifyUser(any(), eq(Event.REFUND_COMPLETED), anyMap());

        assertThat(outcome.status()).isEqualTo(Status.REFUNDED);
        assertThat(outcome.refundId()).isEqualTo("rfnd_1");
        assertThat(b.getRefundStatus()).isEqualTo("REFUNDED");
        assertThat(b.getRefundedAmount()).isEqualByComparingTo("450.00");
        assertThat(b.getRazorpayRefundId()).isEqualTo("rfnd_1");
        assertThat(b.getRefundedAt()).isNotNull();
        assertThat(b.getLocalPaymentStatus()).isEqualTo("REFUNDED");
        assertThat(b.getUpdatedBy()).isEqualTo("admin-1");
    }

    @Test
    void gatewayStillProcessingKeepsProcessingAndNotifiesInitiated() {
        TrainBooking b = failedPaidBooking();
        when(bookings.findById(1L)).thenReturn(Optional.of(b));
        when(gateway.refund(any(), any(), any())).thenReturn(new GatewayRefund("rfnd_1", "pay_1", new BigDecimal("450.00"), "pending"));

        RefundOutcome outcome = service.refundUnticketedBooking(1L, "admin-1", false);

        assertThat(outcome.status()).isEqualTo(Status.PROCESSING);
        assertThat(b.getRefundStatus()).isEqualTo("PROCESSING");
        assertThat(b.getRefundedAmount()).isEqualByComparingTo("450.00");
        assertThat(b.getRazorpayRefundId()).isEqualTo("rfnd_1");
        assertThat(b.getLocalPaymentStatus()).isEqualTo("PAID");
        verify(notifier).notifyUser(any(), eq(Event.REFUND_INITIATED), anyMap());
    }

    // ---- concurrency ----

    @Test
    void concurrentLoserDoesNotCallGatewayAndReportsProcessing() {
        TrainBooking b = failedPaidBooking();
        TrainBooking winnerState = failedPaidBooking();
        winnerState.setRefundStatus("PROCESSING");
        when(bookings.findById(1L)).thenReturn(Optional.of(b), Optional.of(winnerState));
        when(bookings.saveAndFlush(any(TrainBooking.class)))
                .thenThrow(new ObjectOptimisticLockingFailureException(TrainBooking.class, 1L));

        RefundOutcome outcome = service.refundUnticketedBooking(1L, "admin-2", false);

        assertThat(outcome.status()).isEqualTo(Status.PROCESSING);
        verifyNoInteractions(gateway);
        verifyNoInteractions(notifier);
    }

    @Test
    void concurrentLoserReportsAlreadyRefundedWhenWinnerFinished() {
        TrainBooking b = failedPaidBooking();
        TrainBooking winnerState = failedPaidBooking();
        winnerState.setRefundStatus("REFUNDED");
        winnerState.setRefundedAmount(new BigDecimal("450.00"));
        when(bookings.findById(1L)).thenReturn(Optional.of(b), Optional.of(winnerState));
        when(bookings.saveAndFlush(any(TrainBooking.class)))
                .thenThrow(new ObjectOptimisticLockingFailureException(TrainBooking.class, 1L));

        RefundOutcome outcome = service.refundUnticketedBooking(1L, "admin-2", false);

        assertThat(outcome.status()).isEqualTo(Status.ALREADY_REFUNDED);
        verifyNoInteractions(gateway);
    }

    // ---- failure and retry ----

    @Test
    void gatewayFailureSetsFailedAndRetryReusesTheSameReference() {
        TrainBooking b = failedPaidBooking();
        when(bookings.findById(1L)).thenReturn(Optional.of(b));
        when(gateway.refund(any(), any(), any()))
                .thenThrow(new IllegalStateException("gateway down"))
                .thenReturn(processed("rfnd_1", "450.00"));

        RefundOutcome first = service.refundUnticketedBooking(1L, "admin-1", false);
        assertThat(first.status()).isEqualTo(Status.FAILED);
        assertThat(b.getRefundStatus()).isEqualTo("FAILED");
        assertThat(b.getRefundedAmount()).isNull();
        verify(notifier, never()).notifyUser(any(), any(), anyMap());

        RefundOutcome second = service.refundUnticketedBooking(1L, "admin-1", false);
        assertThat(second.status()).isEqualTo(Status.REFUNDED);

        ArgumentCaptor<String> references = ArgumentCaptor.forClass(String.class);
        verify(gateway, times(2)).refund(eq("pay_1"), eq(new BigDecimal("450.00")), references.capture());
        assertThat(references.getAllValues()).containsExactly("RF-1-0-45000", "RF-1-0-45000");
        assertThat(b.getRefundedAmount()).isEqualByComparingTo("450.00");
    }

    @Test
    void secondRequestAfterSuccessIsAlreadyRefundedWithoutGatewayCall() {
        TrainBooking b = failedPaidBooking();
        when(bookings.findById(1L)).thenReturn(Optional.of(b));
        when(gateway.refund(any(), any(), any())).thenReturn(processed("rfnd_1", "450.00"));

        assertThat(service.refundUnticketedBooking(1L, "admin-1", false).status()).isEqualTo(Status.REFUNDED);
        RefundOutcome again = service.refundUnticketedBooking(1L, "admin-1", false);

        assertThat(again.status()).isEqualTo(Status.ALREADY_REFUNDED);
        verify(gateway, times(1)).refund(any(), any(), any());
        assertThat(b.getRefundedAmount()).isEqualByComparingTo("450.00");
    }

    // ---- cancellation refunds ----

    @Test
    void partialRefundsAcrossCancellationsPayOnlyWhatIsStillOwed() {
        TrainBooking b = cancelledPaidBooking("1000.00");
        when(bookings.findById(1L)).thenReturn(Optional.of(b));
        TrainCancellation first = cancellation(10L, 1L, "300.00");
        TrainCancellation second = cancellation(11L, 1L, "200.00");
        when(cancellations.findById(10L)).thenReturn(Optional.of(first));
        when(cancellations.findById(11L)).thenReturn(Optional.of(second));
        when(gateway.refund(any(), any(), any())).thenAnswer(i -> new GatewayRefund("rfnd_" + i.getArgument(2), "pay_1", i.getArgument(1), "processed"));

        when(cancellations.sumRefundAmountByBookingId(1L)).thenReturn(new BigDecimal("300.00"));
        RefundOutcome one = service.refundCancellation(10L, "admin-1");
        assertThat(one.status()).isEqualTo(Status.REFUNDED);
        assertThat(one.amount()).isEqualByComparingTo("300.00");
        assertThat(b.getRefundedAmount()).isEqualByComparingTo("300.00");
        assertThat(b.getLocalPaymentStatus()).isEqualTo("PAID");

        when(cancellations.sumRefundAmountByBookingId(1L)).thenReturn(new BigDecimal("500.00"));
        RefundOutcome two = service.refundCancellation(11L, "admin-1");
        assertThat(two.status()).isEqualTo(Status.REFUNDED);
        assertThat(two.amount()).isEqualByComparingTo("200.00");
        assertThat(b.getRefundedAmount()).isEqualByComparingTo("500.00");

        ArgumentCaptor<String> references = ArgumentCaptor.forClass(String.class);
        verify(gateway, times(2)).refund(eq("pay_1"), any(BigDecimal.class), references.capture());
        assertThat(references.getAllValues()).containsExactly("RF-1-0-30000", "RF-1-30000-20000");

        // Nothing is owed any more: asking again pays nothing.
        RefundOutcome three = service.refundCancellation(11L, "admin-1");
        assertThat(three.status()).isEqualTo(Status.ALREADY_REFUNDED);
        verify(gateway, times(2)).refund(any(), any(), any());
    }

    @Test
    void cancellationRefundIsRejectedWhenItWouldExceedWhatWasPaid() {
        TrainBooking b = cancelledPaidBooking("1000.00");
        b.setRefundedAmount(new BigDecimal("100.00"));
        when(bookings.findById(1L)).thenReturn(Optional.of(b));
        when(cancellations.findById(10L)).thenReturn(Optional.of(cancellation(10L, 1L, "300.00")));
        when(cancellations.sumRefundAmountByBookingId(1L)).thenReturn(new BigDecimal("1200.00"));

        RefundOutcome outcome = service.refundCancellation(10L, "admin-1");

        assertThat(outcome.status()).isEqualTo(Status.NOT_ELIGIBLE);
        verifyNoInteractions(gateway);
    }

    @Test
    void cancellationWithoutRefundAmountOrInProgressRefundIsNotPaid() {
        TrainBooking b = cancelledPaidBooking("1000.00");
        when(bookings.findById(1L)).thenReturn(Optional.of(b));
        when(cancellations.findById(10L)).thenReturn(Optional.of(cancellation(10L, 1L, null)));
        when(cancellations.findById(11L)).thenReturn(Optional.of(cancellation(11L, 1L, "0.00")));
        when(cancellations.findById(12L)).thenReturn(Optional.of(cancellation(12L, 1L, "50.00")));

        assertThat(service.refundCancellation(10L, "admin-1").status()).isEqualTo(Status.NOT_ELIGIBLE);
        assertThat(service.refundCancellation(11L, "admin-1").status()).isEqualTo(Status.NOT_ELIGIBLE);

        b.setRefundStatus("PROCESSING");
        assertThat(service.refundCancellation(12L, "admin-1").status()).isEqualTo(Status.PROCESSING);
        verifyNoInteractions(gateway);
    }

    // ---- sync ----

    @Test
    void syncReplaysTheIdempotentGatewayCallAndCompletesAProcessingMarker() {
        TrainBooking b = failedPaidBooking();
        b.setRefundStatus("PROCESSING");
        b.setRefundReference("RF-1-0-45000");
        b.setRefundAmount(new BigDecimal("450.00"));
        when(bookings.findById(1L)).thenReturn(Optional.of(b));
        when(gateway.refund("pay_1", new BigDecimal("450.00"), "RF-1-0-45000")).thenReturn(processed("rfnd_1", "450.00"));

        RefundOutcome outcome = service.syncProcessingRefund(1L, "admin-1");

        assertThat(outcome.status()).isEqualTo(Status.REFUNDED);
        assertThat(b.getRefundStatus()).isEqualTo("REFUNDED");
        assertThat(b.getRefundedAmount()).isEqualByComparingTo("450.00");
    }

    @Test
    void syncDoesNotCountAnAlreadyCountedPendingRefundTwice() {
        TrainBooking b = failedPaidBooking();
        b.setRefundStatus("PROCESSING");
        b.setRefundReference("RF-1-0-45000");
        b.setRefundAmount(new BigDecimal("450.00"));
        b.setRefundedAmount(new BigDecimal("450.00"));
        b.setRazorpayRefundId("rfnd_1");
        when(bookings.findById(1L)).thenReturn(Optional.of(b));
        when(gateway.refund(any(), any(), any())).thenReturn(processed("rfnd_1", "450.00"));

        service.syncProcessingRefund(1L, "admin-1");

        assertThat(b.getRefundedAmount()).isEqualByComparingTo("450.00");
        assertThat(b.getRefundStatus()).isEqualTo("REFUNDED");
    }

    @Test
    void syncWithNothingInProgressNeverTouchesTheGateway() {
        TrainBooking b = failedPaidBooking();
        when(bookings.findById(1L)).thenReturn(Optional.of(b));

        assertThat(service.syncProcessingRefund(1L, "admin-1").status()).isEqualTo(Status.NOT_ELIGIBLE);
        verifyNoInteractions(gateway);
        verify(bookings, never()).findByRefundStatus(any(), anyInt());
    }

    @Test
    void referenceIsDeterministicAndDistinguishesDifferentRefunds() {
        assertThat(TrainRefundService.referenceFor(7L, BigDecimal.ZERO, new BigDecimal("12.5")))
                .isEqualTo(TrainRefundService.referenceFor(7L, new BigDecimal("0.00"), new BigDecimal("12.50")))
                .isEqualTo("RF-7-0-1250");
        assertThat(TrainRefundService.referenceFor(7L, new BigDecimal("12.50"), new BigDecimal("12.50")))
                .isNotEqualTo(TrainRefundService.referenceFor(7L, BigDecimal.ZERO, new BigDecimal("12.50")));
    }
}
