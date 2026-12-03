package com.railcab.train.cancellation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.cancellation.CancellationStore.Mode;
import com.railcab.train.cancellation.CancellationStore.Prepared;
import com.railcab.train.cancellation.TrainCancellationUseCase.AdminCancelInput;
import com.railcab.train.cancellation.TrainCancellationUseCase.AdminChargesInput;
import com.railcab.train.cancellation.TrainCancellationUseCase.AdminTdrInput;
import com.railcab.train.cancellation.TrainCancellationUseCase.CancelInput;
import com.railcab.train.cancellation.TrainCancellationUseCase.LifecycleOutput;
import com.railcab.train.cancellation.TrainCancellationUseCase.TdrInput;
import com.railcab.train.cancellation.dto.CancelRequest;
import com.railcab.train.cancellation.dto.FileTdrRequest;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcProperties;
import com.railcab.train.irctc.IrctcResult;
import com.railcab.train.irctc.IrctcResult.Kind;
import com.railcab.train.notification.TrainNotifier;
import com.railcab.train.station.StationDirectory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrainCancellationServiceTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final CancellationStore store = mock(CancellationStore.class);
    private final IrctcClient irctc = mock(IrctcClient.class);
    private final TrainNotifier notifier = mock(TrainNotifier.class);
    private TrainCancellationService service;
    private TrainBooking booking;
    private TrainCancellation row;

    @BeforeEach
    void setUp() {
        IrctcProperties props = new IrctcProperties("http://base", "http://tkt", "http://tabkh", "http://reg", "http://auth",
                "http://profile", "http://wsap", "", "", "", "", "");
        when(irctc.properties()).thenReturn(props);
        service = new TrainCancellationService(store, mock(CancellationChargesService.class), irctc,
                mock(StationDirectory.class), notifier, Clock.fixed(Instant.parse("2026-10-05T10:00:00Z"), ZoneOffset.UTC));
        booking = new TrainBooking();
        booking.setId(5L);
        booking.setUserId("u1");
        booking.setClientTxnId("TXN12345");
        booking.setIrctcBookingStatus("SUCCESS");
        booking.setContactEmail("a@b.c");
        row = new TrainCancellation();
        row.setId(11L);
        row.setBookingId(5L);
        row.setClientTxnId("TXN12345");
        row.setAgentCanTxnId("CANABC");
        row.setPsgnToken("YNNNNN");
    }

    private CancelInput cancelInput() {
        return new CancelInput("u1", 5L, new CancelRequest("YNNNNN"));
    }

    private static JsonNode json(String s) {
        try {
            return JSON.readTree(s);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void prepared(Mode mode) {
        when(store.prepareCancel(5L, "u1", "YNNNNN")).thenReturn(new Prepared(mode, booking, row, "RES1"));
    }

    @Test
    void timeoutIsPendingVerificationNotFailureNorSuccess() {
        prepared(Mode.PROCEED);
        when(irctc.getResult(anyString(), any(), any(Duration.class))).thenReturn(IrctcResult.failure(Kind.TIMEOUT, 0, "t"));

        LifecycleOutput out = service.cancel(cancelInput());

        assertThat(out.confirmed()).isFalse();
        assertThat(out.message()).contains("confirming");
        assertThat(out.data()).containsEntry("status", "PENDING_VERIFICATION");
        verify(store, never()).completeCancel(anyLong(), any(), any(), any(), anyString());
        verify(store, never()).moveCancellation(anyLong(), any(), anyString(), any(), anyString());
        verify(notifier, never()).notifyUser(any(), any(), anyMap());
    }

    @Test
    void transportErrorAndOpenCircuitAreAlsoUnknown() {
        prepared(Mode.PROCEED);
        when(irctc.getResult(anyString(), any(), any(Duration.class)))
                .thenReturn(IrctcResult.failure(Kind.TRANSPORT_ERROR, 0, "x"))
                .thenReturn(IrctcResult.failure(Kind.CIRCUIT_OPEN, 0, "x"));
        assertThat(service.cancel(cancelInput()).confirmed()).isFalse();
        assertThat(service.cancel(cancelInput()).confirmed()).isFalse();
    }

    @Test
    void httpErrorIsADefiniteRejection() {
        prepared(Mode.PROCEED);
        when(irctc.getResult(anyString(), any(), any(Duration.class))).thenReturn(IrctcResult.failure(Kind.HTTP_ERROR, 500, "x"));
        when(store.moveCancellation(anyLong(), any(), anyString(), any(), anyString())).thenReturn(true);

        assertThatThrownBy(() -> service.cancel(cancelInput()))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
        verify(store).moveCancellation(eq(11L), eq(Set.of("PENDING_VERIFICATION")), eq("CANCEL_REJECTED"), isNull(), eq("u1"));
    }

    @Test
    void irctcSuccessFalseIsARejectionWithItsMessage() {
        prepared(Mode.PROCEED);
        when(irctc.getResult(anyString(), any(), any(Duration.class)))
                .thenReturn(IrctcResult.ok(200, json("{\"success\":\"false\",\"errorMessage\":\"Ticket already cancelled\"}")));
        assertThatThrownBy(() -> service.cancel(cancelInput())).isInstanceOf(TrainException.class)
                .hasMessage("Ticket already cancelled");
        verify(store).moveCancellation(eq(11L), any(), eq("CANCEL_REJECTED"), any(), eq("u1"));
    }

    @Test
    void successRecordsOnceAndNotifiesAfterwards() {
        prepared(Mode.PROCEED);
        JsonNode resp = json("{\"success\":\"true\",\"pnrNo\":\"1234567890\",\"refundAmount\":800,\"cancellationCharges\":200}");
        when(irctc.getResult(anyString(), any(), any(Duration.class)))
                .thenReturn(IrctcResult.ok(200, resp))
                .thenReturn(IrctcResult.failure(Kind.TIMEOUT, 0, "pnr"));
        row.setTdrStatus("PENDING");
        CancellationBookingUpdater.Applied applied = CancellationBookingUpdater.apply(json("{}"), "YNNNNN", resp, null,
                "CANABC", "RES1", Instant.now(), "SUCCESS");
        when(store.completeCancel(eq(11L), eq(resp), any(), any(), eq("u1")))
                .thenReturn(new CancellationStore.Completed(booking, row, applied, true));

        LifecycleOutput out = service.cancel(cancelInput());

        assertThat(out.confirmed()).isTrue();
        verify(notifier).notifyUser(any(), eq(TrainNotifier.Event.BOOKING_CANCELLED), anyMap());
        // The refund of a cancelled ticket stays an explicit admin action: nothing here refunds.
    }

    @Test
    void retryOfTheSameRequestDoesNotCallIrctcAgain() {
        prepared(Mode.IN_PROGRESS);
        LifecycleOutput out = service.cancel(cancelInput());
        assertThat(out.confirmed()).isFalse();
        assertThat(out.data()).containsEntry("agentCanTxnId", "CANABC");
        verify(irctc, never()).getResult(anyString(), any(), any(Duration.class));
    }

    @Test
    void alreadyDoneRequestIsAnIdempotentSuccessWithoutIrctcCall() {
        row.setTdrStatus("PENDING");
        prepared(Mode.ALREADY_DONE);
        assertThat(service.cancel(cancelInput()).confirmed()).isTrue();
        verify(irctc, never()).getResult(anyString(), any(), any(Duration.class));
    }

    @Test
    void concurrentDuplicateLosesTheRaceAndAnswersPending() {
        when(store.prepareCancel(5L, "u1", "YNNNNN")).thenThrow(new DataIntegrityViolationException("uk_agent_can_txn_id"));
        when(store.findInFlightCancel(5L, "YNNNNN")).thenReturn(Optional.of(row));
        LifecycleOutput out = service.cancel(cancelInput());
        assertThat(out.confirmed()).isFalse();
        verify(irctc, never()).getResult(anyString(), any(), any(Duration.class));
    }

    @Test
    void optimisticConflictIsRetriedThenFallsBackToPending() {
        prepared(Mode.PROCEED);
        when(irctc.getResult(anyString(), any(), any(Duration.class)))
                .thenReturn(IrctcResult.ok(200, json("{\"success\":\"true\"}")))
                .thenReturn(IrctcResult.failure(Kind.TIMEOUT, 0, "pnr"));
        when(store.completeCancel(anyLong(), any(), any(), any(), anyString()))
                .thenThrow(new OptimisticLockingFailureException("stale"));

        LifecycleOutput out = service.cancel(cancelInput());

        assertThat(out.confirmed()).isFalse();
        verify(store, times(3)).completeCancel(anyLong(), any(), any(), any(), anyString());
    }

    @Test
    void invalidTokenIsRejectedBeforeAnyWork() {
        assertThatThrownBy(() -> service.cancel(new CancelInput("u1", 5L, new CancelRequest("YYY"))))
                .isInstanceOf(TrainException.class);
        verify(store, never()).prepareCancel(anyLong(), anyString(), anyString());
    }

    @Test
    void tdrTimeoutIsPendingNotRejected() {
        row.setAgentCanTxnId("TDRABC");
        when(store.prepareTdr(5L, "u1", "YNNNNN", "3")).thenReturn(new Prepared(Mode.PROCEED, booking, row, "RES1"));
        when(irctc.getResult(anyString(), anyMap(), any(Duration.class))).thenReturn(IrctcResult.failure(Kind.TIMEOUT, 0, "t"));
        when(irctc.getResult(anyString(), isNull(), any(Duration.class))).thenReturn(IrctcResult.failure(Kind.TIMEOUT, 0, "t"));

        LifecycleOutput out = service.fileTdr(new TdrInput("u1", 5L, new FileTdrRequest("YNNNNN", "3", null, null, null, null, null)));

        assertThat(out.confirmed()).isFalse();
        assertThat(out.data()).containsEntry("status", "TDR_PENDING_VERIFICATION");
        verify(store, never()).moveCancellation(anyLong(), any(), anyString(), any(), anyString());
    }

    @Test
    void tdrUpdateFlagFalseIsRejected() {
        row.setAgentCanTxnId("TDRABC");
        when(store.prepareTdr(5L, "u1", "YNNNNN", "3")).thenReturn(new Prepared(Mode.PROCEED, booking, row, "RES1"));
        when(irctc.getResult(anyString(), isNull(), any(Duration.class)))
                .thenReturn(IrctcResult.ok(200, json("{\"updateFlag\":\"false\",\"messageInfo\":\"Not eligible\"}")));
        assertThatThrownBy(() -> service.fileTdr(new TdrInput("u1", 5L,
                new FileTdrRequest("YNNNNN", "3", null, null, null, null, null)))).hasMessage("Not eligible");
        verify(store).moveCancellation(eq(11L), any(), eq("REJECTED"), any(), eq("u1"));
    }

    @Test
    void derivedAgentIdIsDeterministicAndPrefixed() {
        String a = CancellationStore.derivedId("CAN", "5:YNNNNN:0");
        assertThat(a).isEqualTo(CancellationStore.derivedId("CAN", "5:YNNNNN:0")).startsWith("CAN").hasSize(17);
        assertThat(a).isNotEqualTo(CancellationStore.derivedId("CAN", "5:YNNNNN:1"));
        assertThat(Map.of()).isEmpty();
    }

    // ---- admin (not owner-scoped) ----

    private void adminPrepared(Mode mode) {
        when(store.prepareCancelAsAdmin(5L, "adm1", "YNNNNN", "customer called")).thenReturn(new Prepared(mode, booking, row, "RES1"));
    }

    @Test
    void adminCancelReservesWithAdminIdAndReasonAndNeverUsesOwnerScoping() {
        adminPrepared(Mode.PROCEED);
        JsonNode resp = json("{\"success\":\"true\",\"pnrNo\":\"1234567890\",\"refundAmount\":800,\"cancellationCharges\":200}");
        when(irctc.getResult(anyString(), any(), any(Duration.class)))
                .thenReturn(IrctcResult.ok(200, resp))
                .thenReturn(IrctcResult.failure(Kind.TIMEOUT, 0, "pnr"));
        row.setTdrStatus("PENDING");
        CancellationBookingUpdater.Applied applied = CancellationBookingUpdater.apply(json("{}"), "YNNNNN", resp, null,
                "CANABC", "RES1", Instant.now(), "SUCCESS");
        when(store.completeCancel(eq(11L), eq(resp), any(), any(), eq("adm1")))
                .thenReturn(new CancellationStore.Completed(booking, row, applied, true));

        LifecycleOutput out = service.adminCancel(new AdminCancelInput("adm1", 5L, "YNNNNN", "customer called"));

        assertThat(out.confirmed()).isTrue();
        verify(store).prepareCancelAsAdmin(5L, "adm1", "YNNNNN", "customer called");
        verify(store, never()).prepareCancel(anyLong(), anyString(), anyString());
        // The customer is told, exactly as for an owner cancel; the refund stays an explicit admin action.
        verify(notifier).notifyUser(any(), eq(TrainNotifier.Event.BOOKING_CANCELLED), anyMap());
    }

    @Test
    void adminCancelRetryIsIdempotentAndCallsIrctcOnce() {
        row.setTdrStatus("PENDING");
        adminPrepared(Mode.ALREADY_DONE);
        assertThat(service.adminCancel(new AdminCancelInput("adm1", 5L, "YNNNNN", "customer called")).confirmed()).isTrue();
        verify(irctc, never()).getResult(anyString(), any(), any(Duration.class));
        verify(notifier, never()).notifyUser(any(), any(), anyMap());
    }

    @Test
    void adminCancelTimeoutIsPendingVerificationRecordedUnderTheAdmin() {
        adminPrepared(Mode.PROCEED);
        when(irctc.getResult(anyString(), any(), any(Duration.class))).thenReturn(IrctcResult.failure(Kind.TIMEOUT, 0, "t"));

        LifecycleOutput out = service.adminCancel(new AdminCancelInput("adm1", 5L, "YNNNNN", "customer called"));

        assertThat(out.confirmed()).isFalse();
        assertThat(out.data()).containsEntry("status", "PENDING_VERIFICATION");
        verify(store, never()).completeCancel(anyLong(), any(), any(), any(), anyString());
    }

    @Test
    void adminCancelRejectionIsMovedUnderTheAdminId() {
        adminPrepared(Mode.PROCEED);
        when(irctc.getResult(anyString(), any(), any(Duration.class))).thenReturn(IrctcResult.failure(Kind.HTTP_ERROR, 500, "x"));
        when(store.moveCancellation(anyLong(), any(), anyString(), any(), anyString())).thenReturn(true);

        assertThatThrownBy(() -> service.adminCancel(new AdminCancelInput("adm1", 5L, "YNNNNN", "customer called")))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
        verify(store).moveCancellation(eq(11L), eq(Set.of("PENDING_VERIFICATION")), eq("CANCEL_REJECTED"), isNull(), eq("adm1"));
    }

    @Test
    void adminCancelWithBadTokenIsRejectedBeforeAnyWork() {
        assertThatThrownBy(() -> service.adminCancel(new AdminCancelInput("adm1", 5L, "YY", "r"))).isInstanceOf(TrainException.class);
        verify(store, never()).prepareCancelAsAdmin(anyLong(), anyString(), anyString(), anyString());
    }

    @Test
    void adminCancelUnknownBookingIs404() {
        when(store.prepareCancelAsAdmin(9L, "adm1", "YNNNNN", "r")).thenThrow(TrainException.notFound("Booking not found"));
        assertThatThrownBy(() -> service.adminCancel(new AdminCancelInput("adm1", 9L, "YNNNNN", "r")))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void adminFileTdrReservesAsAdminAndNotifies() {
        row.setAgentCanTxnId("TDRABC");
        when(store.prepareTdrAsAdmin(5L, "adm1", "YNNNNN", "3", "train cancelled"))
                .thenReturn(new Prepared(Mode.PROCEED, booking, row, "RES1"));
        when(irctc.getResult(anyString(), isNull(), any(Duration.class)))
                .thenReturn(IrctcResult.ok(200, json("{\"updateFlag\":\"true\",\"status\":\"OK\"}")));
        when(store.moveCancellation(anyLong(), any(), anyString(), any(), anyString())).thenReturn(true);

        LifecycleOutput out = service.adminFileTdr(new AdminTdrInput("adm1", 5L,
                new FileTdrRequest("YNNNNN", "3", null, null, null, null, null), "train cancelled"));

        assertThat(out.confirmed()).isTrue();
        verify(store).moveCancellation(eq(11L), any(), eq("FILED"), any(), eq("adm1"));
        verify(store, never()).prepareTdr(anyLong(), anyString(), anyString(), anyString());
        verify(notifier).notifyUser(any(), eq(TrainNotifier.Event.TDR_FILED), anyMap());
    }

    @Test
    void adminChargesUseTheAdminLookupNotTheOwnerOne() {
        CancellationChargesService charges = mock(CancellationChargesService.class);
        TrainCancellationService withCharges = new TrainCancellationService(store, charges, irctc,
                mock(StationDirectory.class), notifier, Clock.fixed(Instant.parse("2026-10-05T10:00:00Z"), ZoneOffset.UTC));
        LifecycleOutput expected = new LifecycleOutput(true, "Cancellation charges calculated", Map.of("mode", "irctc"));
        when(charges.chargesForAdmin(5L, "YNNNNN")).thenReturn(expected);

        assertThat(withCharges.adminCancellationCharges(new AdminChargesInput(5L, "YNNNNN"))).isSameAs(expected);
        verify(charges, never()).charges(anyString(), any());
    }
}
