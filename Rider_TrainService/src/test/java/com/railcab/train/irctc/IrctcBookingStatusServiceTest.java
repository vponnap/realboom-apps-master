package com.railcab.train.irctc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.irctc.IrctcBookingStatusLookup.IrctcBookingStatus;
import com.railcab.train.irctc.IrctcBookingStatusLookup.Outcome;
import com.railcab.train.irctc.IrctcResult.Kind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IrctcBookingStatusServiceTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final IrctcClient irctc = mock(IrctcClient.class);
    private final IrctcBookingStatusService service = new IrctcBookingStatusService(irctc);

    @BeforeEach
    void setUp() {
        when(irctc.properties()).thenReturn(new IrctcProperties("http://base", "http://tkt", "http://tabkh", "http://reg",
                "http://auth", "http://profile", "http://wsap", "", "", "", "", ""));
    }

    private static JsonNode json(String s) {
        try {
            return JSON.readTree(s);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private IrctcBookingStatus lookup(IrctcResult result) {
        when(irctc.getResult(anyString(), any(), any(Duration.class))).thenReturn(result);
        return service.lookup("TXN12345");
    }

    @Test
    void couldNotAskIrctcIsUnknown() {
        for (Kind kind : new Kind[] {Kind.TIMEOUT, Kind.TRANSPORT_ERROR, Kind.CIRCUIT_OPEN, Kind.HTTP_ERROR}) {
            assertThat(lookup(IrctcResult.failure(kind, 0, "x")).outcome()).isEqualTo(Outcome.UNKNOWN);
        }
    }

    @Test
    void errorMessageOrMissingReservationIsUnknownNotFailed() {
        assertThat(lookup(IrctcResult.ok(200, json("{\"errorMessage\":\"Invalid Agent transaction Id\"}"))).outcome())
                .isEqualTo(Outcome.UNKNOWN);
        assertThat(lookup(IrctcResult.ok(200, json("{}"))).outcome()).isEqualTo(Outcome.UNKNOWN);
    }

    @Test
    void pnrOrSuccessReasonOrConfirmedPassengerIsSuccess() {
        IrctcBookingStatus s = lookup(IrctcResult.ok(200, json("{\"reservationId\":\"R1\",\"pnrNumber\":\"1234567890\"}")));
        assertThat(s.outcome()).isEqualTo(Outcome.SUCCESS);
        assertThat(s.pnr()).isEqualTo("1234567890");
        assertThat(s.reservationId()).isEqualTo("R1");
        assertThat(lookup(IrctcResult.ok(200, json("{\"reservationId\":\"R1\",\"reasonType\":\"S\"}"))).outcome()).isEqualTo(Outcome.SUCCESS);
        assertThat(lookup(IrctcResult.ok(200, json("{\"reservationId\":\"R1\",\"psgnDtlList\":[{\"currentStatus\":\"CNF\"}]}"))).outcome())
                .isEqualTo(Outcome.SUCCESS);
    }

    @Test
    void explicitFailureIsFailedButSilenceIsPending() {
        assertThat(lookup(IrctcResult.ok(200, json("{\"reservationId\":\"R1\",\"bookingErrorMessage\":\"No seats\"}"))).outcome())
                .isEqualTo(Outcome.FAILED);
        assertThat(lookup(IrctcResult.ok(200, json("{\"reservationId\":\"R1\",\"reasonType\":\"F\"}"))).outcome()).isEqualTo(Outcome.FAILED);
        assertThat(lookup(IrctcResult.ok(200, json("{\"reservationId\":\"R1\"}"))).outcome()).isEqualTo(Outcome.PENDING);
    }

    @Test
    void neverThrows() {
        when(irctc.getResult(anyString(), any(), any(Duration.class))).thenThrow(new IllegalStateException("boom"));
        assertThat(service.lookup("TXN12345").outcome()).isEqualTo(Outcome.UNKNOWN);
        assertThat(service.lookup(null).outcome()).isEqualTo(Outcome.UNKNOWN);
    }

    @Test
    void pnrEnquiryWithPassengersIsSuccess() {
        assertThat(lookupPnr(IrctcResult.ok(200, json("{\"psgnDtlList\":[{\"currentStatus\":\"WL 3\"}]}"))).outcome())
                .isEqualTo(Outcome.SUCCESS);
        assertThat(lookupPnr(IrctcResult.failure(Kind.TIMEOUT, 0, "x")).outcome()).isEqualTo(Outcome.UNKNOWN);
    }

    private IrctcBookingStatus lookupPnr(IrctcResult result) {
        when(irctc.getResult(anyString(), any(), any(Duration.class))).thenReturn(result);
        return service.lookupByPnr("TXN12345", "1234567890");
    }
}
