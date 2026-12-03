package com.railcab.train.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.search.dto.PnrStatusResponse;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PnrStatusMapperTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String RAW = "{\"pnrNumber\":\"1234567890\",\"journeyDate\":\"20261020\",\"trainNumber\":\"12627\","
            + "\"trainName\":\"KARNATAKA EXP\",\"journeyClass\":\"3A\",\"sourceStation\":\"SBC\",\"sourceStationName\":\"KSR BENGALURU\","
            + "\"destinationStation\":\"NDLS\",\"destinationStationName\":\"NEW DELHI\",\"boardingPoint\":\"SBC\","
            + "\"chartStatus\":\"CHART NOT PREPARED\",\"numberOfpassenger\":2,\"bookingFare\":\"1500\",\"quota\":\"GN\","
            + "\"unknownNested\":{\"a\":[1,2]},"
            + "\"passengerList\":[{\"passengerSerialNumber\":1,\"bookingStatus\":\"CNF\",\"currentStatus\":\"CNF\","
            + "\"bookingCoachId\":\"B2\",\"bookingBerthNo\":34,\"foodChoice\":\"V\"},"
            + "{\"passengerSerialNumber\":2,\"bookingStatus\":\"WL/3\",\"currentStatus\":\"WL/2\"}]}";

    private static JsonNode raw() throws Exception {
        return JSON.readTree(RAW);
    }

    @Test
    void mapsDocumentedFieldsAndKeepsEverythingElse() throws Exception {
        PnrStatusResponse r = PnrStatusMapper.toResponse(raw());

        assertThat(r.pnrNumber()).isEqualTo("1234567890");
        assertThat(r.trainName()).isEqualTo("KARNATAKA EXP");
        assertThat(r.journeyClass()).isEqualTo("3A");
        assertThat(r.sourceStationName()).isEqualTo("KSR BENGALURU");
        assertThat(r.reservationUpto()).isNull();
        assertThat(r.numberOfPassengers()).isEqualTo(2);
        assertThat(r.passengerList()).hasSize(2);
        assertThat(r.passengerList().get(0).passengerSerialNumber()).isEqualTo("1");
        assertThat(r.passengerList().get(0).bookingBerthNo()).isEqualTo("34");
        assertThat(r.passengerList().get(0).extra()).containsEntry("foodChoice", "V");
        assertThat(r.passengerList().get(1).currentStatus()).isEqualTo("WL/2");
        assertThat(r.extra()).containsEntry("bookingFare", "1500").containsEntry("quota", "GN").containsKey("unknownNested");
        assertThat(r.extra()).doesNotContainKeys("pnrNumber", "passengerList", "numberOfpassenger");
    }

    @Test
    void serialisesFlatLikeIrctcsOwnResponseWithBothJacksonGenerations() throws Exception {
        PnrStatusResponse r = PnrStatusMapper.toResponse(raw());

        JsonNode v2 = JSON.readTree(JSON.writeValueAsString(r));
        assertFlat(v2);

        tools.jackson.databind.json.JsonMapper v3 = tools.jackson.databind.json.JsonMapper.builder().build();
        JsonNode viaV3 = JSON.readTree(v3.writeValueAsString(r));
        assertFlat(viaV3);
    }

    private static void assertFlat(JsonNode out) {
        assertThat(out.get("pnrNumber").asText()).isEqualTo("1234567890");
        assertThat(out.get("bookingFare").asText()).isEqualTo("1500");
        assertThat(out.get("unknownNested").get("a").get(1).asInt()).isEqualTo(2);
        assertThat(out.has("extra")).isFalse();
        assertThat(out.has("reservationUpto")).isFalse();
        assertThat(out.get("passengerList").get(0).get("foodChoice").asText()).isEqualTo("V");
        assertThat(out.get("passengerList").get(0).has("extra")).isFalse();
        assertThat(out.get("numberOfPassengers").asInt()).isEqualTo(2);
    }

    @Test
    void toleratesAnEmptyOrOddlyTypedBody() throws Exception {
        PnrStatusResponse empty = PnrStatusMapper.toResponse(JSON.readTree("{}"));
        assertThat(empty.pnrNumber()).isNull();
        assertThat(empty.passengerList()).isNull();
        assertThat(empty.extra()).isEmpty();

        PnrStatusResponse odd = PnrStatusMapper.toResponse(JSON.readTree(
                "{\"trainName\":{\"x\":1},\"passengerList\":\"none\",\"numberOfpassenger\":\"two\",\"boardingPoint\":7}"));
        assertThat(odd.trainName()).isNull();
        assertThat(odd.extra()).containsKeys("trainName", "passengerList");
        assertThat(odd.numberOfPassengers()).isNull();
        assertThat(odd.boardingPoint()).isEqualTo("7");
    }
}
