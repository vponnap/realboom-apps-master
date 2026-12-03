package com.railcab.train.cancellation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.cancellation.CancellationBookingUpdater.Applied;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class CancellationBookingUpdaterTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");

    private static JsonNode json(String s) {
        try {
            return JSON.readTree(s);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static Applied apply(String br, String token, String resp, String pnr, String canId, String status) {
        return CancellationBookingUpdater.apply(json(br), token, json(resp), pnr == null ? null : json(pnr), canId, "RES1", NOW, status);
    }

    @Test
    void tokenMarksPassengersCancelledAndAllCancelledEndsBooking() {
        Applied a = apply("{\"psgnDtlList\":[{\"currentStatus\":\"CNF\",\"currentBerthNo\":\"5\"},{\"currentStatus\":\"CNF\"}]}",
                "YY", "{\"success\":\"true\",\"refundAmount\":90,\"cancellationCharges\":10,\"pnrNo\":\"P\"}", null, "can1", "SUCCESS");

        assertThat(a.newStatus()).isEqualTo(CancellationConstants.BOOKING_CANCELLED);
        assertThat(a.cancelledCount()).isEqualTo(2);
        assertThat(a.passengerStatuses()).containsExactly("CAN", "CAN");
        JsonNode first = a.updatedResponse().get("psgnDtlList").get(0);
        assertThat(first.get("bookingStatusDetails").asText()).isEqualTo("CANCELLED");
        assertThat(first.get("currentBerthNo").asText()).isEqualTo("0");
        assertThat(a.updatedResponse().get("txnId").asText()).isEqualTo("RES1");
        JsonNode entry = a.updatedResponse().get("cancellation_history").get(0);
        assertThat(entry.get("agentCanTxnId").asText()).isEqualTo("can1");
        assertThat(entry.get("response").get("pnrNo").asText()).isEqualTo("P");
        assertThat(entry.get("cancelled_at").asText()).isEqualTo(NOW.toString());
    }

    @Test
    void partialCancellationAndReportedStatusesWin() {
        Applied partial = apply("{\"passengerList\":[{\"currentStatus\":\"CNF\"},{\"currentStatus\":\"CNF\"},\"junk\"]}",
                "YNN", "{}", null, "c", "SUCCESS");
        assertThat(partial.newStatus()).isEqualTo(CancellationConstants.BOOKING_PARTIALLY_CANCELLED);
        assertThat(partial.passengerStatuses()).containsExactly("CAN", "CNF", null);
        assertThat(partial.updatedResponse().get("passengerList").get(2).get("currentStatus").isNull()).isTrue();

        Applied reported = apply("{\"psgnDtlList\":[{\"currentStatus\":\"CNF\"},{\"currentStatus\":\"CNF\"}]}",
                "NN", "{\"currentStatus\":[\"CAN\",null]}", null, "c", "SUCCESS");
        assertThat(reported.passengerStatuses()).containsExactly("CAN", "CNF");
        assertThat(reported.newStatus()).isEqualTo(CancellationConstants.BOOKING_PARTIALLY_CANCELLED);
    }

    @Test
    void nothingCancelledKeepsCurrentStatus() {
        Applied a = apply("{\"psgnDtlList\":[{\"currentStatus\":\"CNF\"}]}", "N", "{}", null, "c", "SUCCESS");
        assertThat(a.newStatus()).isEqualTo("SUCCESS");
        assertThat(a.cancelledCount()).isZero();
    }

    @Test
    void secondApplicationWithSameIdDoesNotDuplicateHistory() {
        Applied first = apply("{\"psgnDtlList\":[{}]}", "Y", "{}", null, "can1", "SUCCESS");
        Applied again = CancellationBookingUpdater.apply(first.updatedResponse(), "Y", json("{}"), null, "can1", "RES1", NOW, "CANCELLED");
        assertThat(again.updatedResponse().get("cancellation_history")).hasSize(1);
        Applied other = CancellationBookingUpdater.apply(first.updatedResponse(), "Y", json("{}"), null, "can2", "RES1", NOW, "CANCELLED");
        assertThat(other.updatedResponse().get("cancellation_history")).hasSize(2);
    }

    @Test
    void freshPnrPassengersAreMergedOverStoredOnes() {
        Applied a = apply("{\"psgnDtlList\":[{\"passengerName\":\"A\",\"currentStatus\":\"CNF\"}]}", "Y", "{}",
                "[{\"currentStatus\":\"CAN\",\"extra\":1},{\"passengerName\":\"B\"},\"skip\"]", "c", "SUCCESS");
        JsonNode merged = a.updatedResponse().get("psgnDtlList");
        assertThat(merged).hasSize(3);
        assertThat(merged.get(0).get("passengerName").asText()).isEqualTo("A");
        assertThat(merged.get(0).get("extra").asInt()).isEqualTo(1);
        assertThat(merged.get(1).get("passengerName").asText()).isEqualTo("B");
        assertThat(a.newStatus()).isEqualTo(CancellationConstants.BOOKING_PARTIALLY_CANCELLED);
    }

    @Test
    void pnrPassengersIgnoredWhenResponseHasNoPassengerList() {
        Applied a = apply("{}", "YN", "{}", "[{\"currentStatus\":\"CAN\"}]", "c", "SUCCESS");
        assertThat(a.updatedResponse().has("psgnDtlList")).isFalse();
        assertThat(a.passengerStatuses()).isEmpty();
        assertThat(a.newStatus()).isEqualTo(CancellationConstants.BOOKING_PARTIALLY_CANCELLED);
    }

    @Test
    void statusIsDerivedFromTokenWhenNoPassengerListExists() {
        assertThat(apply("{}", "YY", "{}", null, "c", "SUCCESS").newStatus()).isEqualTo(CancellationConstants.BOOKING_CANCELLED);
        assertThat(apply("{}", "NN", "{}", null, "c", "SUCCESS").newStatus()).isEqualTo("SUCCESS");
        assertThat(apply("[]", "Y", "{}", null, "c", "SUCCESS").updatedResponse().get("txnId").asText()).isEqualTo("RES1");
        assertThat(apply("{\"psgnDtlList\":\"oops\"}", "Y", "{}", null, "c", "S").passengerStatuses()).isEmpty();
        assertThat(apply("{\"psgnDtlList\":[]}", "Y", "{}", "[]", "c", "S").newStatus()).isEqualTo(CancellationConstants.BOOKING_CANCELLED);
    }

    @Test
    void emptyHistoryFieldOfWrongTypeIsReplaced() {
        Applied a = apply("{\"cancellation_history\":\"bad\",\"psgnDtlList\":[{}]}", "Y", "{}", null, "c", "S");
        assertThat(a.updatedResponse().get("cancellation_history")).hasSize(1);
    }
}
