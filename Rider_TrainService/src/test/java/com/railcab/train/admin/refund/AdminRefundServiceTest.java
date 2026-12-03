package com.railcab.train.admin.refund;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.admin.UserDirectory;
import com.railcab.train.admin.UserSummary;
import com.railcab.train.admin.booking.AdminBookingMapper;
import com.railcab.train.admin.refund.dto.BookingSyncResult;
import com.railcab.train.admin.refund.dto.CancellationRefundActionResult;
import com.railcab.train.admin.refund.dto.RefundActionResult;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.cancellation.repository.TrainCancellationRepository;
import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.IrctcBookingStatusLookup;
import com.railcab.train.irctc.IrctcBookingStatusLookup.IrctcBookingStatus;
import com.railcab.train.irctc.IrctcBookingStatusLookup.Outcome;
import com.railcab.train.refund.RefundSyncUseCase;
import com.railcab.train.refund.TrainRefundUseCase;
import com.railcab.train.refund.TrainRefundUseCase.RefundOutcome;
import com.railcab.train.refund.TrainRefundUseCase.Status;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionOperations;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminRefundServiceTest {

    private TrainBookingRepository bookings;
    private TrainCancellationRepository cancellations;
    private TrainRefundUseCase refunds;
    private RefundSyncUseCase refundSync;
    private IrctcBookingStatusLookup lookup;
    private UserDirectory users;
    private AdminRefundService service;

    @BeforeEach
    void setUp() {
        bookings = mock(TrainBookingRepository.class);
        cancellations = mock(TrainCancellationRepository.class);
        refunds = mock(TrainRefundUseCase.class);
        refundSync = mock(RefundSyncUseCase.class);
        lookup = mock(IrctcBookingStatusLookup.class);
        users = mock(UserDirectory.class);
        service = new AdminRefundService(bookings, cancellations, refunds, refundSync, lookup,
                new AdminBookingMapper(new ObjectMapper()), users, TransactionOperations.withoutTransaction());
    }

    private static TrainBooking booking(long id, String userId, String irctcStatus, String payment) {
        TrainBooking b = new TrainBooking();
        b.setId(id);
        b.setUserId(userId);
        b.setIrctcBookingStatus(irctcStatus);
        b.setLocalPaymentStatus(payment);
        b.setClientTxnId("tx" + id);
        return b;
    }

    private static IrctcBookingStatus status(Outcome o) {
        return new IrctcBookingStatus("tx1", o, null, null, null, null);
    }

    @Test
    void listPicksTheRightQueryAndResolvesOwnersOnce() {
        TrainBooking a = booking(1, "u1", "FAILED", "PAID");
        TrainBooking b = booking(2, null, "FAILED", "PAID");
        when(bookings.findFlaggedForRefund(anyInt())).thenReturn(List.of(a, b));
        when(bookings.findByRefundStatus(eq("PROCESSING"), anyInt())).thenReturn(List.of());
        when(bookings.findRefundEligible(anyInt())).thenReturn(List.of());
        when(users.findAll(anyCollection())).thenReturn(Map.of("u1", new UserSummary("u1", "Asha", "9", null)));

        assertThat(service.list(null, true)).hasSize(2);
        assertThat(service.list(" PROCESSING ", false)).isEmpty();
        assertThat(service.list(" ", false)).isEmpty();
        assertThat(service.list(null, false)).isEmpty();
        verify(users).findAll(List.of("u1"));
        verify(bookings).findByRefundStatus(eq("PROCESSING"), anyInt());
    }

    @Test
    void stuckAndSyncAll() {
        when(bookings.findStuckRefunds(anyInt())).thenReturn(List.of(booking(1, null, "FAILED", "PAID")));
        when(refundSync.syncAllProcessing("admin")).thenReturn(4);
        assertThat(service.stuck()).hasSize(1);
        assertThat(service.syncAll("admin").updated()).isEqualTo(4);
    }

    @Test
    void refundNoTicketMapsOutcomes() {
        when(refunds.refundUnticketedBooking(1L, "a", false))
                .thenReturn(new RefundOutcome(1L, Status.REFUNDED, new BigDecimal("50"), "rf1", "done"));
        RefundActionResult ok = service.refundNoTicket(1L, "a");
        assertThat(ok.razorpayRefundId()).isEqualTo("rf1");
        assertThat(ok.status()).isEqualTo("REFUNDED");

        when(refunds.refundUnticketedBooking(2L, "a", false))
                .thenReturn(new RefundOutcome(2L, Status.NOT_ELIGIBLE, null, null, "nope"));
        when(refunds.refundUnticketedBooking(3L, "a", false))
                .thenReturn(new RefundOutcome(3L, Status.FAILED, null, null, "gateway down"));
        assertThatThrownBy(() -> service.refundNoTicket(2L, "a")).isInstanceOfSatisfying(TrainException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));
        assertThatThrownBy(() -> service.refundNoTicket(3L, "a")).isInstanceOfSatisfying(TrainException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }

    @Test
    void refundCancellationUsesNewestCancellationWithRefund() {
        TrainBooking b = booking(1, null, "CNF", "PAID");
        b.setRefundedAmount(new BigDecimal("75"));
        when(bookings.findById(1L)).thenReturn(Optional.of(b));
        TrainCancellation old = cancellation(5L, "10");
        TrainCancellation newest = cancellation(9L, "20");
        TrainCancellation zero = cancellation(11L, "0");
        TrainCancellation none = cancellation(12L, null);
        when(cancellations.findByBookingId(1L)).thenReturn(List.of(old, newest, zero, none));
        when(refunds.refundCancellation(9L, "a")).thenReturn(new RefundOutcome(1L, Status.PROCESSING, new BigDecimal("20"), "rf", "m"));

        CancellationRefundActionResult r = service.refundCancellation(1L, "a");

        assertThat(r.refundAmount().value()).isEqualByComparingTo("20");
        assertThat(r.totalRefunded().value()).isEqualByComparingTo("75");
        verify(refunds, never()).refundCancellation(eq(5L), anyString());
    }

    private static TrainCancellation cancellation(long id, String refund) {
        TrainCancellation c = new TrainCancellation();
        c.setId(id);
        c.setRefundAmount(refund == null ? null : new BigDecimal(refund));
        return c;
    }

    @Test
    void refundCancellationFailurePaths() {
        when(bookings.findById(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.refundCancellation(1L, "a")).isInstanceOfSatisfying(TrainException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

        when(bookings.findById(2L)).thenReturn(Optional.of(booking(2, null, "CNF", "PAID")));
        when(cancellations.findByBookingId(2L)).thenReturn(List.of(cancellation(1L, null)));
        assertThatThrownBy(() -> service.refundCancellation(2L, "a")).isInstanceOfSatisfying(TrainException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void syncUnknownBookingIsNotFound() {
        when(bookings.findById(anyLong())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.sync(1L, "a")).isInstanceOfSatisfying(TrainException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void syncFailedPaidPendingBookingIsMarkedFailedAndFlagged() {
        TrainBooking b = booking(1, "u1", "PENDING", "PAID");
        when(bookings.findById(1L)).thenReturn(Optional.of(b));
        when(lookup.lookup("tx1")).thenReturn(status(Outcome.FAILED));
        when(users.find("u1")).thenReturn(Optional.empty());

        BookingSyncResult r = service.sync(1L, "admin");

        assertThat(r.message()).contains("can now be refunded");
        assertThat(b.getIrctcBookingStatus()).isEqualTo("FAILED");
        assertThat(b.getRefundFlaggedAt()).isNotNull();
        assertThat(b.getUpdatedBy()).isEqualTo("admin");
        verify(bookings).saveAndFlush(b);
        verify(refundSync, never()).syncProcessingRefund(anyLong(), anyString());
    }

    @Test
    void syncFailedUnpaidBookingIsNotFlagged() {
        TrainBooking b = booking(1, null, "PENDING", "CREATED");
        when(bookings.findById(1L)).thenReturn(Optional.of(b));
        when(lookup.lookup("tx1")).thenReturn(status(Outcome.FAILED));
        when(users.find(any())).thenReturn(Optional.empty());
        assertThat(service.sync(1L, "admin").message()).isEqualTo("IRCTC confirms the booking failed.");
        assertThat(b.getRefundFlaggedAt()).isNull();
    }

    @Test
    void syncFailedButAlreadyDecidedBookingIsLeftAlone() {
        TrainBooking b = booking(1, null, "CNF", "PAID");
        when(bookings.findById(1L)).thenReturn(Optional.of(b));
        when(lookup.lookup("tx1")).thenReturn(status(Outcome.FAILED));
        when(users.find(any())).thenReturn(Optional.empty());
        assertThat(service.sync(1L, "admin").message()).contains("already CNF");
        verify(bookings, never()).saveAndFlush(any());
    }

    @Test
    void syncReportsOtherOutcomesAndChainsProcessingRefund() {
        TrainBooking b = booking(1, null, "CNF", "PAID");
        b.setRefundStatus("PROCESSING");
        when(bookings.findById(1L)).thenReturn(Optional.of(b));
        when(users.find(any())).thenReturn(Optional.empty());
        when(refundSync.syncProcessingRefund(1L, "a"))
                .thenReturn(new RefundOutcome(1L, Status.REFUNDED, BigDecimal.TEN, "rf", "settled"));

        when(lookup.lookup("tx1")).thenReturn(status(Outcome.SUCCESS));
        assertThat(service.sync(1L, "a").message()).contains("ticket was issued").contains("Refund: REFUNDED - settled.");
        when(lookup.lookup("tx1")).thenReturn(status(Outcome.PENDING));
        assertThat(service.sync(1L, "a").message()).contains("still processing");
        when(lookup.lookup("tx1")).thenReturn(status(Outcome.UNKNOWN));
        assertThat(service.sync(1L, "a").message()).contains("could not be reached");
    }

    @Test
    void syncConcurrentModificationBecomesConflict() {
        TrainBooking b = booking(1, null, "PENDING", "PAID");
        when(bookings.findById(1L)).thenReturn(Optional.of(b));
        when(lookup.lookup("tx1")).thenReturn(status(Outcome.FAILED));
        when(bookings.saveAndFlush(any())).thenThrow(new OptimisticLockingFailureException("v"));
        assertThatThrownBy(() -> service.sync(1L, "a")).isInstanceOfSatisfying(TrainException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }
}
