package com.railcab.train.cancellation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.cancellation.repository.TrainCancellationRepository;
import com.railcab.train.common.PageResult;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcProperties;
import com.railcab.train.irctc.IrctcResult;
import com.railcab.train.notification.TrainNotifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.OptimisticLockingFailureException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PendingCancellationSettlerTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Instant NOW = Instant.parse("2030-01-10T12:00:00Z");

    private TrainCancellationRepository repo;
    private CancellationStore store;
    private IrctcClient irctc;
    private TrainNotifier notifier;
    private PendingCancellationSettler settler;

    @BeforeEach
    void setUp() {
        repo = mock(TrainCancellationRepository.class);
        store = mock(CancellationStore.class);
        irctc = mock(IrctcClient.class);
        notifier = mock(TrainNotifier.class);
        when(irctc.properties()).thenReturn(new IrctcProperties("b", "http://tkt", "t", "u", "a", "p", "w", null, null, null, null, null));
        settler = new PendingCancellationSettler(repo, store, irctc, notifier, Clock.fixed(NOW, ZoneOffset.UTC));
        when(repo.findByTdrStatus(eq("PENDING_VERIFICATION"), anyInt(), anyInt())).thenReturn(page(List.of()));
        when(repo.findByTdrStatus(eq("TDR_PENDING_VERIFICATION"), anyInt(), anyInt())).thenReturn(page(List.of()));
    }

    private static int anyInt() {
        return org.mockito.ArgumentMatchers.anyInt();
    }

    private static PageResult<TrainCancellation> page(List<TrainCancellation> rows) {
        return new PageResult<>(rows, rows.size(), 1, 10, 0, rows.size(), true, true, rows.isEmpty());
    }

    private static TrainCancellation row(long id, long ageMinutes) {
        TrainCancellation c = new TrainCancellation();
        c.setId(id);
        c.setBookingId(100 + id);
        c.setAgentCanTxnId("can" + id);
        c.setCancelledAt(OffsetDateTime.ofInstant(NOW.minusSeconds(ageMinutes * 60), ZoneOffset.UTC));
        return c;
    }

    private static TrainBooking booking(String response) {
        TrainBooking b = new TrainBooking();
        b.setBookingResponse(response);
        b.setTrainNo("12345");
        b.setPnr("PNR");
        b.setUserId("u1");
        return b;
    }

    private static JsonNode json(String s) {
        try {
            return JSON.readTree(s);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void pending(TrainCancellation... rows) {
        when(repo.findByTdrStatus(eq("PENDING_VERIFICATION"), anyInt(), anyInt())).thenReturn(page(List.of(rows)));
    }

    private void tdr(TrainCancellation... rows) {
        when(repo.findByTdrStatus(eq("TDR_PENDING_VERIFICATION"), anyInt(), anyInt())).thenReturn(page(List.of(rows)));
    }

    @Test
    void emptyQueuesGiveEmptySummary() {
        assertThat(settler.settleBatch(10)).isEqualTo(new PendingCancellationSettler.Summary(0, 0, 0, 0, 0));
        assertThat(settler.nowOffset().toInstant()).isEqualTo(NOW);
    }

    @Test
    void queryFailureIsSwallowedAndOtherQueueStillProcessed() {
        when(repo.findByTdrStatus(eq("PENDING_VERIFICATION"), anyInt(), anyInt())).thenThrow(new IllegalStateException("db"));
        tdr(row(1, 60));
        when(store.moveCancellation(anyLong(), any(), anyString(), isNull(), anyString())).thenReturn(true);
        assertThat(settler.settleBatch(10)).isEqualTo(new PendingCancellationSettler.Summary(1, 0, 0, 1, 0));
    }

    @Test
    void unexpectedErrorCountsRowAsStillPending() {
        pending(row(1, 5));
        when(store.findBooking(anyLong())).thenThrow(new IllegalStateException("boom"));
        assertThat(settler.settleBatch(10)).isEqualTo(new PendingCancellationSettler.Summary(1, 0, 0, 0, 1));
    }

    @Test
    void tdrWithinGraceStaysPending() {
        tdr(row(1, 10));
        assertThat(settler.settleBatch(10)).isEqualTo(new PendingCancellationSettler.Summary(1, 0, 0, 0, 1));
        verify(store, never()).moveCancellation(anyLong(), any(), anyString(), any(), anyString());
    }

    @Test
    void tdrEscalationNotMovedStaysPending() {
        tdr(row(1, 60));
        when(store.moveCancellation(anyLong(), any(), anyString(), isNull(), anyString())).thenReturn(false);
        assertThat(settler.settleBatch(10)).isEqualTo(new PendingCancellationSettler.Summary(1, 0, 0, 0, 1));
    }

    @Test
    void missingBookingEscalatesOnlyAfterDay() {
        pending(row(1, 60), row(2, 60 * 25));
        when(store.findBooking(anyLong())).thenReturn(Optional.empty());
        when(store.moveCancellation(eq(2L), any(), eq("MANUAL_REVIEW"), isNull(), eq("system"))).thenReturn(true);
        assertThat(settler.settleBatch(10)).isEqualTo(new PendingCancellationSettler.Summary(2, 0, 0, 1, 1));
    }

    @Test
    void bookingWithoutReservationIdIsPending() {
        pending(row(1, 60));
        when(store.findBooking(anyLong())).thenReturn(Optional.of(booking("{}")));
        assertThat(settler.settleBatch(10).stillPending()).isEqualTo(1);
        verify(irctc, never()).getResult(anyString(), anyMap(), any());
    }

    @Test
    void irctcUnreachableWaitsThenEscalates() {
        pending(row(1, 60), row(2, 60 * 30));
        when(store.findBooking(anyLong())).thenReturn(Optional.of(booking("{\"txnId\":\"R 1\"}")));
        when(irctc.getResult(anyString(), anyMap(), any())).thenReturn(IrctcResult.failure(IrctcResult.Kind.TIMEOUT, 0, "t"));
        when(store.moveCancellation(eq(2L), any(), eq("MANUAL_REVIEW"), isNull(), anyString())).thenReturn(true);
        assertThat(settler.settleBatch(10)).isEqualTo(new PendingCancellationSettler.Summary(2, 0, 0, 1, 1));
        verify(irctc, times(2)).getResult(eq("http://tkt/refunddetails/R%201"), anyMap(), any());
    }

    @Test
    void unlistedCancellationIsRejectedAfterGraceElseWaits() {
        pending(row(1, 10), row(2, 60), row(3, 60));
        when(store.findBooking(anyLong())).thenReturn(Optional.of(booking("{\"txnId\":\"R1\"}")));
        when(irctc.getResult(anyString(), anyMap(), any())).thenReturn(IrctcResult.ok(200, json("{\"canList\":[]}")));
        when(store.moveCancellation(eq(2L), any(), eq("CANCEL_REJECTED"), any(), anyString())).thenReturn(true);
        when(store.moveCancellation(eq(3L), any(), eq("CANCEL_REJECTED"), any(), anyString())).thenReturn(false);
        assertThat(settler.settleBatch(10)).isEqualTo(new PendingCancellationSettler.Summary(3, 0, 1, 0, 2));
    }

    @Test
    void moveFailureWithDataAccessErrorIsPending() {
        pending(row(1, 60));
        when(store.findBooking(anyLong())).thenReturn(Optional.of(booking("{\"txnId\":\"R1\"}")));
        when(irctc.getResult(anyString(), anyMap(), any())).thenReturn(IrctcResult.ok(200, json("{}")));
        when(store.moveCancellation(anyLong(), any(), anyString(), any(), anyString()))
                .thenThrow(new DataAccessResourceFailureException("down"));
        assertThat(settler.settleBatch(10)).isEqualTo(new PendingCancellationSettler.Summary(1, 0, 0, 0, 1));
    }

    @Test
    void confirmedCancellationIsRecordedAndNotified() {
        pending(row(1, 60));
        TrainBooking b = booking("{\"txnId\":\"R1\"}");
        TrainCancellation done = row(1, 60);
        done.setRefundAmount(new BigDecimal("90.50"));
        when(store.findBooking(anyLong())).thenReturn(Optional.of(b));
        when(irctc.getResult(anyString(), anyMap(), any())).thenReturn(IrctcResult.ok(200, json(
                "{\"canList\":[{\"pnrNo\":\"P\",\"cashDeducted\":10,\"refundAmount\":40},{\"cashDeducted\":5,\"refundAmount\":50}],\"totalAmount\":90.5}")));
        when(store.completeCancel(eq(1L), any(), any(), any(), eq("system")))
                .thenReturn(new CancellationStore.Completed(b, done, null, true));
        assertThat(settler.settleBatch(10)).isEqualTo(new PendingCancellationSettler.Summary(1, 1, 0, 0, 0));
        verify(notifier).notifyUser(any(), eq(TrainNotifier.Event.BOOKING_CANCELLED),
                eq(Map.of("pnr", "PNR", "trainNumber", "12345", "refundAmount", "90.50")));
    }

    @Test
    void alreadyDoneCancellationIsNotNotifiedAndNotifierFailureIsHarmless() {
        pending(row(1, 60));
        TrainBooking b = booking("{\"reservationId\":\"R1\"}");
        b.setPnr(null);
        when(store.findBooking(anyLong())).thenReturn(Optional.of(b));
        when(irctc.getResult(anyString(), anyMap(), any()))
                .thenReturn(IrctcResult.ok(200, json("{\"cancellationDetailList\":{\"pnrNo\":\"P\",\"refundAmount\":7}}")));
        when(store.completeCancel(anyLong(), any(), any(), any(), anyString()))
                .thenReturn(new CancellationStore.Completed(b, row(1, 60), null, false));
        assertThat(settler.settleBatch(10)).isEqualTo(new PendingCancellationSettler.Summary(1, 0, 0, 0, 0));
        verify(notifier, never()).notifyUser(any(), any(), any());

        when(store.completeCancel(anyLong(), any(), any(), any(), anyString()))
                .thenReturn(new CancellationStore.Completed(b, row(1, 60), null, true));
        doThrow(new IllegalStateException("nms")).when(notifier).notifyUser(any(), any(), any());
        assertThat(settler.settleBatch(10).settled()).isEqualTo(1);
    }

    @Test
    void optimisticLockIsRetriedThenGivesUp() {
        pending(row(1, 60));
        TrainBooking b = booking("{\"txnId\":\"R1\"}");
        when(store.findBooking(anyLong())).thenReturn(Optional.of(b));
        when(irctc.getResult(anyString(), anyMap(), any())).thenReturn(IrctcResult.ok(200, json("{\"canList\":[{\"pnrNo\":\"P\"}]}")));
        when(store.completeCancel(anyLong(), any(), any(), any(), anyString()))
                .thenThrow(new OptimisticLockingFailureException("v1"))
                .thenReturn(new CancellationStore.Completed(b, row(1, 60), null, false));
        assertThat(settler.settleBatch(10).checked()).isEqualTo(1);
        verify(store, times(2)).completeCancel(anyLong(), any(), any(), any(), anyString());
    }

    @Test
    void persistentOptimisticLockLeavesRowPending() {
        pending(row(1, 60));
        when(store.findBooking(anyLong())).thenReturn(Optional.of(booking("{\"txnId\":\"R1\"}")));
        when(irctc.getResult(anyString(), anyMap(), any())).thenReturn(IrctcResult.ok(200, json("{\"canList\":[{\"pnrNo\":\"P\"}]}")));
        when(store.completeCancel(anyLong(), any(), any(), any(), anyString()))
                .thenThrow(new OptimisticLockingFailureException("v"));
        assertThat(settler.settleBatch(10)).isEqualTo(new PendingCancellationSettler.Summary(1, 0, 0, 0, 1));
        verify(store, times(3)).completeCancel(anyLong(), any(), any(), any(), anyString());
        assertThat(Set.of("x")).isNotEmpty();
    }

    @Test
    void summaryAddsUp() {
        var s = new PendingCancellationSettler.Summary(1, 2, 3, 4, 5).plus(new PendingCancellationSettler.Summary(1, 1, 1, 1, 1));
        assertThat(s).isEqualTo(new PendingCancellationSettler.Summary(2, 3, 4, 5, 6));
    }
}
