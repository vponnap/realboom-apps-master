package com.railcab.train.cancellation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.cancellation.CancellationStore.Mode;
import com.railcab.train.cancellation.CancellationStore.Prepared;
import com.railcab.train.cancellation.TrainCancellationUseCase.AdminChargesInput;
import com.railcab.train.cancellation.TrainCancellationUseCase.BoardingInput;
import com.railcab.train.cancellation.TrainCancellationUseCase.BookingInput;
import com.railcab.train.cancellation.TrainCancellationUseCase.CancelInput;
import com.railcab.train.cancellation.TrainCancellationUseCase.ChargesInput;
import com.railcab.train.cancellation.TrainCancellationUseCase.LifecycleOutput;
import com.railcab.train.cancellation.TrainCancellationUseCase.OptVikalpInput;
import com.railcab.train.cancellation.TrainCancellationUseCase.RefundDetailsInput;
import com.railcab.train.cancellation.TrainCancellationUseCase.TdrDetailsInput;
import com.railcab.train.cancellation.TrainCancellationUseCase.TdrInput;
import com.railcab.train.cancellation.dto.CancelRequest;
import com.railcab.train.cancellation.dto.ChangeBoardingPointRequest;
import com.railcab.train.cancellation.dto.FileTdrRequest;
import com.railcab.train.cancellation.dto.OptVikalpRequest;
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
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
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
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Boarding point, Vikalp, enquiry and TDR paths of {@link TrainCancellationService}. */
class TrainCancellationEnquiriesTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final CancellationStore store = mock(CancellationStore.class);
    private final CancellationChargesService charges = mock(CancellationChargesService.class);
    private final IrctcClient irctc = mock(IrctcClient.class);
    private final StationDirectory stations = mock(StationDirectory.class);
    private final TrainNotifier notifier = mock(TrainNotifier.class);
    private TrainCancellationService service;
    private TrainBooking booking;

    @BeforeEach
    void setUp() {
        when(irctc.properties()).thenReturn(new IrctcProperties("http://base", "http://tkt", "http://tabkh", "http://reg",
                "http://auth", "http://profile", "http://wsap", "", "", "", "", ""));
        service = new TrainCancellationService(store, charges, irctc, stations, notifier,
                Clock.fixed(Instant.parse("2026-10-05T10:00:00Z"), ZoneOffset.UTC));
        booking = new TrainBooking();
        booking.setId(5L);
        booking.setUserId("u1");
        booking.setClientTxnId("TXN12345");
        booking.setPnr("1234567890");
        booking.setBoardingPoint("SBC");
        booking.setIrctcUserLogin("irctcuser");
        booking.setBookingResponse("{\"txnId\":\"RES 1\"}");
        when(store.loadOwned(5L, "u1")).thenReturn(booking);
    }

    private static JsonNode json(String s) {
        try {
            return JSON.readTree(s);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void irctcReturns(IrctcResult result) {
        when(irctc.getResult(anyString(), any(), any(Duration.class))).thenReturn(result);
    }

    private static TrainCancellation cancellation(long id, String agentId, String status, OffsetDateTime at) {
        TrainCancellation c = new TrainCancellation();
        c.setId(id);
        c.setBookingId(5L);
        c.setAgentCanTxnId(agentId);
        c.setTdrStatus(status);
        c.setCancelledAt(at);
        c.setClientTxnId("TXN12345");
        c.setPsgnToken("YNNNNN");
        return c;
    }

    // ---- boarding point ----

    private BoardingInput boarding(String station) {
        return new BoardingInput("u1", 5L, new ChangeBoardingPointRequest(station));
    }

    @Test
    @SuppressWarnings("unchecked")
    void boardingPointChangeIsRecordedAndNamed() {
        irctcReturns(IrctcResult.ok(200, json("{\"success\":\"true\",\"newBoardingPoint\":\"MAS\",\"oldBoardingPoint\":\"SBC\"}")));
        when(stations.codeToNameMap()).thenReturn(Map.of("MAS", "Chennai Central"));

        LifecycleOutput out = service.changeBoardingPoint(boarding(" mas "));

        assertThat(out.confirmed()).isTrue();
        assertThat(out.data()).containsEntry("boardingStation", "MAS").containsEntry("boardingStationName", "Chennai Central");
        verify(irctc).getResult(eq("http://tkt/changeBoardingPoint/1234567890/MAS"), isNull(), any(Duration.class));
        verify(store).applyBoardingChange(eq(5L), eq("MAS"), eq("SBC"), any(Instant.class), eq("u1"));
    }

    @Test
    void boardingPointAcceptsUpdateFlagAndFallsBackToStationCode() {
        irctcReturns(IrctcResult.ok(200, json("{\"updateFlag\":\"true\"}")));
        when(stations.codeToNameMap()).thenReturn(Map.of());
        LifecycleOutput out = service.changeBoardingPoint(boarding("ndls"));
        assertThat(out.data()).containsEntry("boardingStationName", "NDLS");
        verify(store).applyBoardingChange(eq(5L), eq("NDLS"), eq("SBC"), any(Instant.class), eq("u1"));
    }

    @Test
    void boardingPointStillSucceedsWhenRecordingFails() {
        irctcReturns(IrctcResult.ok(200, json("{\"success\":\"true\"}")));
        when(stations.codeToNameMap()).thenReturn(Map.of());
        when(store.applyBoardingChange(anyLong(), anyString(), any(), any(), anyString()))
                .thenThrow(new DataAccessResourceFailureException("db"));
        assertThat(service.changeBoardingPoint(boarding("ndls")).confirmed()).isTrue();
    }

    @Test
    void boardingPointFailurePaths() {
        booking.setPnr(null);
        assertThatThrownBy(() -> service.changeBoardingPoint(boarding("ndls")))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
        booking.setPnr("12AB");
        assertThatThrownBy(() -> service.changeBoardingPoint(boarding("ndls"))).hasMessageContaining("10-digit");
        booking.setPnr("1234567890");

        irctcReturns(IrctcResult.failure(Kind.TIMEOUT, 0, "t"));
        LifecycleOutput pending = service.changeBoardingPoint(boarding("ndls"));
        assertThat(pending.confirmed()).isFalse();
        assertThat(pending.data()).containsEntry("status", "PENDING_VERIFICATION");

        irctcReturns(IrctcResult.failure(Kind.HTTP_ERROR, 500, "x"));
        assertThatThrownBy(() -> service.changeBoardingPoint(boarding("ndls"))).hasMessageContaining("rejected");

        irctcReturns(IrctcResult.ok(200, json("{\"success\":\"false\",\"error\":\"Not allowed\"}")));
        assertThatThrownBy(() -> service.changeBoardingPoint(boarding("ndls"))).hasMessage("Not allowed");
        irctcReturns(IrctcResult.ok(200, json("{}")));
        assertThatThrownBy(() -> service.changeBoardingPoint(boarding("ndls"))).hasMessageContaining("did not confirm");
        verify(store, never()).applyBoardingChange(anyLong(), anyString(), any(), any(), anyString());
    }

    // ---- Vikalp ----

    @Test
    void vikalpTrainListIsMapped() {
        irctcReturns(IrctcResult.ok(200, json("{\"trainBtwnStnsList\":[{\"trainNumber\":\"1\"}],\"maxNoOfVikalpTrains\":2}")));
        LifecycleOutput out = service.vikalpTrains(new BookingInput("u1", 5L));
        assertThat(out.data()).containsEntry("reservationId", "RES 1").containsEntry("maxNoOfVikalpTrains", 2);
        verify(irctc).getResult(eq("http://tkt/vikalpTrainList/RES%201"), isNull(), any(Duration.class));
    }

    @Test
    void vikalpTrainListFailures() {
        irctcReturns(IrctcResult.ok(200, json("{\"errorMessage\":\"No vikalp\"}")));
        assertThatThrownBy(() -> service.vikalpTrains(new BookingInput("u1", 5L))).hasMessage("No vikalp");

        irctcReturns(IrctcResult.failure(Kind.TIMEOUT, 0, "t"));
        assertThatThrownBy(() -> service.vikalpTrains(new BookingInput("u1", 5L)))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT));
        irctcReturns(IrctcResult.failure(Kind.CIRCUIT_OPEN, 0, "t"));
        assertThatThrownBy(() -> service.vikalpTrains(new BookingInput("u1", 5L)))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        irctcReturns(IrctcResult.failure(Kind.HTTP_ERROR, 500, "t"));
        assertThatThrownBy(() -> service.vikalpTrains(new BookingInput("u1", 5L)))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));

        booking.setBookingResponse(null);
        assertThatThrownBy(() -> service.vikalpTrains(new BookingInput("u1", 5L)))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
    }

    private OptVikalpInput opt() {
        return new OptVikalpInput("u1", 5L, new OptVikalpRequest("0#2", "1"));
    }

    @Test
    void optVikalpRecordsTheChoice() {
        irctcReturns(IrctcResult.ok(200, json("{\"updateFlag\":\"true\",\"statusMessage\":\"ok\"}")));
        LifecycleOutput out = service.optVikalp(opt());
        assertThat(out.data()).containsEntry("selectedTrainCount", 2).containsEntry("token", "0#2")
                .containsEntry("statusMessage", "ok");
        verify(irctc).getResult(eq("http://tkt/optVikalp/RES%201/0%232/1"), isNull(), any(Duration.class));
        ArgumentCaptor<CancellationStore.OptEntry> entry = ArgumentCaptor.forClass(CancellationStore.OptEntry.class);
        verify(store).applyVikalp(eq(5L), eq("RES 1"), entry.capture(), any(Instant.class), eq("u1"));
        assertThat(entry.getValue().specialTrainFlag()).isEqualTo("1");
    }

    @Test
    void optVikalpSucceedsEvenIfRecordingFails() {
        irctcReturns(IrctcResult.ok(200, json("{\"success\":\"true\"}")));
        when(store.applyVikalp(anyLong(), anyString(), any(), any(), anyString())).thenThrow(new DataAccessResourceFailureException("db"));
        assertThat(service.optVikalp(opt()).confirmed()).isTrue();
    }

    @Test
    void optVikalpFailurePaths() {
        irctcReturns(IrctcResult.failure(Kind.TRANSPORT_ERROR, 0, "x"));
        LifecycleOutput pending = service.optVikalp(opt());
        assertThat(pending.confirmed()).isFalse();
        assertThat(pending.message()).isEqualTo(CancellationConstants.MSG_PENDING_VIKALP);

        irctcReturns(IrctcResult.failure(Kind.HTTP_ERROR, 500, "x"));
        assertThatThrownBy(() -> service.optVikalp(opt())).hasMessageContaining("rejected");

        irctcReturns(IrctcResult.ok(200, json("{\"errorMessage\":\"Too late\"}")));
        assertThatThrownBy(() -> service.optVikalp(opt())).hasMessage("Too late");
        irctcReturns(IrctcResult.ok(200, json("{}")));
        assertThatThrownBy(() -> service.optVikalp(opt())).hasMessage("Failed to opt for Vikalp");
        verify(store, never()).applyVikalp(anyLong(), anyString(), any(), any(), anyString());
    }

    // ---- TDR details ----

    @Test
    void tdrDetailsUseDefaultOrGivenStatus() {
        irctcReturns(IrctcResult.ok(200, json("{\"tdrReasonList\":[{\"a\":1}]}")));
        LifecycleOutput out = service.tdrDetails(new TdrDetailsInput("u1", 5L, null));
        assertThat(out.data()).containsEntry("tdrEligible", true).containsEntry("irctcUserLogin", "irctcuser");
        verify(irctc).getResult(eq("http://tabkh/historySearchByTxnId/irctcuser/RES%201"), eq(Map.of("currentStatus", "T")), any(Duration.class));

        service.tdrDetails(new TdrDetailsInput("u1", 5L, " "));
        service.tdrDetails(new TdrDetailsInput("u1", 5L, " X "));
        verify(irctc).getResult(anyString(), eq(Map.of("currentStatus", "X")), any(Duration.class));
    }

    @Test
    void tdrDetailsFailurePaths() {
        booking.setIrctcUserLogin(null);
        assertThatThrownBy(() -> service.tdrDetails(new TdrDetailsInput("u1", 5L, null)))
                .hasMessageContaining("IRCTC user login");
        booking.setIrctcUserLogin("irctcuser");
        irctcReturns(IrctcResult.failure(Kind.HTTP_ERROR, 500, "x"));
        assertThatThrownBy(() -> service.tdrDetails(new TdrDetailsInput("u1", 5L, null))).hasMessageContaining("TDR details request failed");
        booking.setBookingResponse(null);
        assertThatThrownBy(() -> service.tdrDetails(new TdrDetailsInput("u1", 5L, null))).hasMessageContaining("not found");
    }

    // ---- refund details ----

    @Test
    void refundDetailsPicksTheRequestedCancellationRow() {
        OffsetDateTime t1 = OffsetDateTime.parse("2026-10-01T10:00:00Z");
        when(store.cancellationsOf(5L)).thenReturn(List.of(
                cancellation(1, "CAN111", "DONE", t1), cancellation(2, "TDR222", "FILED", t1),
                cancellation(3, "CAN333", "PENDING_VERIFICATION", t1), cancellation(4, "CAN444", "CANCEL_REJECTED", t1),
                cancellation(5, "CAN555", "DONE", null)));
        irctcReturns(IrctcResult.ok(200, json("{\"canList\":[{\"pnrNo\":\"P\"}],\"totalAmount\":5}")));

        service.refundDetails(new RefundDetailsInput("u1", 5L, 0));
        verify(irctc).getResult(eq("http://tkt/refunddetails/RES%201"), eq(Map.of("agentCanId", "CAN111")), any(Duration.class));
        LifecycleOutput last = service.refundDetails(new RefundDetailsInput("u1", 5L, -1));
        assertThat(last.data()).containsEntry("agentCanId", "CAN555").containsEntry("cancelledAt", null);
        LifecycleOutput first = service.refundDetails(new RefundDetailsInput("u1", 5L, 0));
        assertThat(first.data()).containsEntry("cancelledAt", t1.toString());

        assertThatThrownBy(() -> service.refundDetails(new RefundDetailsInput("u1", 5L, 7))).hasMessageContaining("out of range (2");
        assertThatThrownBy(() -> service.refundDetails(new RefundDetailsInput("u1", 5L, -9))).hasMessageContaining("out of range");
    }

    @Test
    void refundDetailsFallBackToCancellationHistoryOnTheBooking() {
        when(store.cancellationsOf(5L)).thenReturn(List.of());
        booking.setBookingResponse("{\"txnId\":\"R1\",\"cancellation_history\":[{\"agentCanTxnId\":\"HIST1\",\"cancelled_at\":\"2026-01-01\"},"
                + "{\"agentCanTxnId\":\"HIST2\"}]}");
        irctcReturns(IrctcResult.ok(200, json("{}")));

        LifecycleOutput out = service.refundDetails(new RefundDetailsInput("u1", 5L, -2));
        assertThat(out.data()).containsEntry("agentCanId", "HIST1").containsEntry("cancelledAt", "2026-01-01");

        assertThatThrownBy(() -> service.refundDetails(new RefundDetailsInput("u1", 5L, 5))).hasMessageContaining("history has 2");
        assertThatThrownBy(() -> service.refundDetails(new RefundDetailsInput("u1", 5L, -3))).hasMessageContaining("out of range");
    }

    @Test
    void refundDetailsFailurePaths() {
        when(store.cancellationsOf(5L)).thenReturn(List.of());
        booking.setBookingResponse(null);
        assertThatThrownBy(() -> service.refundDetails(new RefundDetailsInput("u1", 5L, 0))).hasMessageContaining("no IRCTC confirmation");

        booking.setBookingResponse("{\"txnId\":\"R1\"}");
        assertThatThrownBy(() -> service.refundDetails(new RefundDetailsInput("u1", 5L, 0)))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

        booking.setBookingResponse("{\"txnId\":\"R1\",\"cancellation_history\":[{\"x\":1}]}");
        assertThatThrownBy(() -> service.refundDetails(new RefundDetailsInput("u1", 5L, 0)))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR));

        when(store.cancellationsOf(5L)).thenReturn(List.of(cancellation(1, "CAN1", "DONE", null)));
        booking.setBookingResponse(null);
        assertThatThrownBy(() -> service.refundDetails(new RefundDetailsInput("u1", 5L, 0))).hasMessageContaining("reservationId not found");
        booking.setBookingResponse("{\"txnId\":\"R1\"}");
        irctcReturns(IrctcResult.failure(Kind.TIMEOUT, 0, "t"));
        assertThatThrownBy(() -> service.refundDetails(new RefundDetailsInput("u1", 5L, 0))).hasMessageContaining("refund details request failed");
    }

    // ---- charges delegation ----

    @Test
    void chargeEnquiriesAreDelegated() {
        LifecycleOutput expected = new LifecycleOutput(true, "x", Map.of());
        var req = mock(com.railcab.train.cancellation.dto.CancellationChargesRequest.class);
        when(charges.charges("u1", req)).thenReturn(expected);
        when(charges.chargesForAdmin(5L, "YNNNNN")).thenReturn(expected);
        assertThat(service.cancellationCharges(new ChargesInput("u1", req))).isSameAs(expected);
        assertThat(service.adminCancellationCharges(new AdminChargesInput(5L, "YNNNNN"))).isSameAs(expected);
    }

    // ---- cancel modes ----

    private CancelInput cancelInput() {
        return new CancelInput("u1", 5L, new CancelRequest("YNNNNN"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void alreadyCancelledBookingReportsItsHistory() {
        booking.setBookingResponse("{\"cancellation_history\":[{\"refundAmount\":10},{\"refundAmount\":20}]}");
        when(store.prepareCancel(5L, "u1", "YNNNNN")).thenReturn(new Prepared(Mode.ALREADY_CANCELLED, booking, null, "R"));
        LifecycleOutput out = service.cancel(cancelInput());
        assertThat(out.confirmed()).isTrue();
        assertThat(out.data()).containsEntry("refundAmount", com.railcab.train.common.money.Money.of(new java.math.BigDecimal("20"), "INR"));
        assertThat((List<Object>) out.data().get("cancellationHistory")).hasSize(2);

        booking.setBookingResponse("{}");
        LifecycleOutput none = service.cancel(cancelInput());
        assertThat(none.data()).containsEntry("refundAmount", null).containsEntry("cancellationHistory", List.of());
    }

    @Test
    void inProgressAndAlreadyDoneAreIdempotent() {
        TrainCancellation row = cancellation(11, "CANABC", "PENDING_VERIFICATION", null);
        when(store.prepareCancel(5L, "u1", "YNNNNN")).thenReturn(new Prepared(Mode.IN_PROGRESS, booking, row, "R"));
        assertThat(service.cancel(cancelInput()).confirmed()).isFalse();

        booking.setIrctcBookingStatus("CANCELLED");
        when(store.prepareCancel(5L, "u1", "YNNNNN")).thenReturn(new Prepared(Mode.ALREADY_DONE, booking, row, "R"));
        LifecycleOutput done = service.cancel(cancelInput());
        assertThat(done.confirmed()).isTrue();
        assertThat(done.data()).containsEntry("cancellationType", "FULL");
        verify(irctc, never()).getResult(anyString(), any(), any(Duration.class));
    }

    @Test
    void duplicateInsertWithNoInFlightRowIsAConflict() {
        when(store.prepareCancel(5L, "u1", "YNNNNN")).thenThrow(new DataIntegrityViolationException("dup"));
        when(store.findInFlightCancel(5L, "YNNNNN")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.cancel(cancelInput()))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    // ---- TDR ----

    private TdrInput tdrInput(FileTdrRequest r) {
        return new TdrInput("u1", 5L, r);
    }

    @Test
    void tdrIsFiledWithEftParametersAndNotified() {
        TrainCancellation row = cancellation(11, "TDRABC", "TDR_PENDING_VERIFICATION", null);
        when(store.prepareTdr(5L, "u1", "YNNNNN", "3")).thenReturn(new Prepared(Mode.PROCEED, booking, row, "RES 1"));
        irctcReturns(IrctcResult.ok(200, json("{\"updateFlag\":\"true\",\"messageInfo\":\"filed\"}")));
        when(store.moveCancellation(anyLong(), any(), anyString(), any(), anyString())).thenReturn(true);

        LifecycleOutput out = service.fileTdr(tdrInput(new FileTdrRequest("YNNNNN", "3", "Y", "100", "N1", "01-02-2026", "please")));

        assertThat(out.confirmed()).isTrue();
        assertThat(out.data()).containsEntry("messageInfo", "filed");
        ArgumentCaptor<Map<String, String>> params = ArgumentCaptor.forClass(Map.class);
        verify(irctc).getResult(eq("http://tkt/fileTDR/RES%201/YNNNNN/3"), params.capture(), any(Duration.class));
        assertThat(params.getValue()).containsEntry("eftFlag", "Y").containsEntry("eftDate", "01022026")
                .containsEntry("remarks", "please").containsEntry("eftAmount", "100").containsEntry("eftNumber", "N1");
        verify(notifier).notifyUser(any(), eq(TrainNotifier.Event.TDR_FILED), anyMap());
    }

    @Test
    void tdrWithoutOptionalFieldsSendsNoParametersAndSurvivesFailedRecording() {
        TrainCancellation row = cancellation(11, "TDRABC", "TDR_PENDING_VERIFICATION", null);
        when(store.prepareTdr(5L, "u1", "YNNNNN", "3")).thenReturn(new Prepared(Mode.PROCEED, booking, row, "R1"));
        irctcReturns(IrctcResult.ok(200, json("{}")));
        when(store.moveCancellation(anyLong(), any(), anyString(), any(), anyString())).thenReturn(false);
        doThrow(new IllegalStateException("nms")).when(notifier).notifyUser(any(), any(), anyMap());

        assertThat(service.fileTdr(tdrInput(new FileTdrRequest("YNNNNN", "3", null, null, null, null, null))).confirmed()).isTrue();
        verify(irctc).getResult(anyString(), isNull(), any(Duration.class));
    }

    @Test
    void tdrModesAndRejections() {
        TrainCancellation row = cancellation(11, "TDRABC", "TDR_PENDING_VERIFICATION", null);
        FileTdrRequest req = new FileTdrRequest("YNNNNN", "3", null, null, null, null, null);
        when(store.prepareTdr(5L, "u1", "YNNNNN", "3")).thenReturn(new Prepared(Mode.ALREADY_DONE, booking, row, "R1"));
        assertThat(service.fileTdr(tdrInput(req)).message()).isEqualTo("TDR already filed");

        when(store.prepareTdr(5L, "u1", "YNNNNN", "3")).thenReturn(new Prepared(Mode.IN_PROGRESS, booking, row, "R1"));
        LifecycleOutput pending = service.fileTdr(tdrInput(req));
        assertThat(pending.confirmed()).isFalse();
        assertThat(pending.data()).containsEntry("tdrReference", "TDRABC");

        when(store.prepareTdr(5L, "u1", "YNNNNN", "3")).thenReturn(new Prepared(Mode.PROCEED, booking, row, "R1"));
        irctcReturns(IrctcResult.failure(Kind.HTTP_ERROR, 500, "x"));
        when(store.moveCancellation(anyLong(), any(), anyString(), any(), anyString())).thenReturn(true);
        assertThatThrownBy(() -> service.fileTdr(tdrInput(req))).hasMessageContaining("rejected the TDR");
        verify(store).moveCancellation(eq(11L), eq(Set.of("TDR_PENDING_VERIFICATION")), eq("REJECTED"), isNull(), eq("u1"));

        irctcReturns(IrctcResult.ok(200, json("{\"updateFlag\":\"false\"}")));
        assertThatThrownBy(() -> service.fileTdr(tdrInput(req))).hasMessage("TDR filing failed on IRCTC");
        irctcReturns(IrctcResult.ok(200, json("{\"updateFlag\":\"false\",\"error\":\"bad reason\"}")));
        assertThatThrownBy(() -> service.fileTdr(tdrInput(req))).hasMessage("bad reason");

        when(store.prepareTdr(5L, "u1", "YNNNNN", "3")).thenThrow(new DataIntegrityViolationException("dup"));
        assertThatThrownBy(() -> service.fileTdr(tdrInput(req)))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }
}
