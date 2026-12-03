package com.railcab.train.cancellation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CancellationResponseMapperTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode json(String s) {
        try {
            return JSON.readTree(s);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void vikalpTrainsMapsListAndDefaults() {
        JsonNode resp = json("{\"trainBtwnStnsList\":[{\"trainNumber\":\"1\",\"avlClasses\":[\"SL\"],\"runningMon\":\"Y\",\"sNo\":1}],"
                + "\"quotaList\":[\"GN\"],\"maxNoOfVikalpTrains\":3,\"vikalpInSpecialTrains\":true,\"serverId\":\"s\"}");
        Map<String, Object> d = CancellationResponseMapper.vikalpTrains(7L, "tx", "res", resp);
        assertThat(d).containsEntry("bookingId", 7L).containsEntry("maxNoOfVikalpTrains", 3)
                .containsEntry("vikalpInSpecialTrains", true).containsEntry("serverId", "s");
        Map<String, Object> t = ((List<Map<String, Object>>) d.get("trainList")).get(0);
        assertThat(t).containsEntry("trainNumber", "1").containsEntry("avlClasses", List.of("SL"));
        assertThat((Map<String, Object>) t.get("runningDays")).containsEntry("mon", "Y").containsEntry("tue", null);
        assertThat(t.get("trainType")).isEqualTo(List.of());

        Map<String, Object> empty = CancellationResponseMapper.vikalpTrains(1L, "t", "r", json("{}"));
        assertThat(empty).containsEntry("maxNoOfVikalpTrains", 5).containsEntry("vikalpInSpecialTrains", Boolean.FALSE)
                .containsEntry("quotaList", List.of());
        assertThat((List<?>) empty.get("trainList")).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void tdrDetailsMapsBookingPassengersAndReservation() {
        JsonNode resp = json("{\"bookingResponseList\":[{\"pnrNumber\":\"P\",\"trainNumber\":\"12\",\"totalCollectibleAmount\":100,"
                + "\"psgnDtlList\":[{\"passengerName\":\"A\",\"currentStatus\":\"CNF\"}],"
                + "\"resvDetails\":{\"reservationId\":\"R1\",\"totalAmntRes\":90}}],"
                + "\"tdrReasonList\":[{\"code\":1}],\"eligibleForCancel\":\"true\"}");
        Map<String, Object> d = CancellationResponseMapper.tdrDetails(1L, "tx", "res", "login", resp);
        assertThat(d).containsEntry("tdrEligible", true).containsEntry("irctcUserLogin", "login");
        Map<String, Object> booking = (Map<String, Object>) d.get("booking");
        assertThat(booking).containsEntry("pnr", "P").containsEntry("trainNumber", "12")
                .containsEntry("eligibleForCancel", "true").containsEntry("totalCollectible", com.railcab.train.common.money.Money.of(new java.math.BigDecimal("100"), "INR"));
        assertThat(((List<Map<String, Object>>) d.get("passengers")).get(0)).containsEntry("name", "A");
        assertThat((Map<String, Object>) d.get("reservationDetails")).containsEntry("reservationId", "R1").containsEntry("totalAmount", com.railcab.train.common.money.Money.of(new java.math.BigDecimal("90"), "INR"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void tdrDetailsWithEmptyResponse() {
        Map<String, Object> d = CancellationResponseMapper.tdrDetails(1L, "tx", "res", "login", json("{\"tdrReasonList\":[]}"));
        assertThat(d).containsEntry("tdrEligible", false);
        assertThat(((Map<String, Object>) d.get("booking"))).containsEntry("eligibleForCancel", "false");
        assertThat((List<?>) d.get("passengers")).isEmpty();
        Map<String, Object> noReasons = CancellationResponseMapper.tdrDetails(1L, "tx", "res", "l", json("{}"));
        assertThat(noReasons).containsEntry("tdrEligible", false).containsEntry("tdrReasonList", List.of());
    }

    @Test
    @SuppressWarnings("unchecked")
    void refundDetailsUsesCanListOrFallback() {
        JsonNode withCan = json("{\"canList\":[{\"pnrNo\":\"P\",\"name\":\"A\",\"refundAmount\":50}],\"totalAmount\":50}");
        Map<String, Object> d = CancellationResponseMapper.refundDetails(1L, "tx", "res", "can", "now", withCan);
        assertThat(d).containsEntry("agentCanId", "can").containsEntry("totalRefundAmount", com.railcab.train.common.money.Money.of(new java.math.BigDecimal("50"), "INR")).containsEntry("cancelledAt", "now");
        assertThat(((List<Map<String, Object>>) d.get("cancellations")).get(0)).containsEntry("pnr", "P").containsEntry("refundAmount", com.railcab.train.common.money.Money.of(new java.math.BigDecimal("50"), "INR"));

        JsonNode fallback = json("{\"canList\":null,\"cancellationDetailList\":{\"pnrNo\":\"Q\"}}");
        Map<String, Object> f = CancellationResponseMapper.refundDetails(1L, "tx", "res", "can", "now", fallback);
        assertThat(((List<Map<String, Object>>) f.get("cancellations")).get(0)).containsEntry("pnr", "Q");

        Map<String, Object> none = CancellationResponseMapper.refundDetails(1L, "tx", "res", "can", "now", json("{}"));
        assertThat((List<?>) none.get("cancellations")).isEmpty();
    }
}
