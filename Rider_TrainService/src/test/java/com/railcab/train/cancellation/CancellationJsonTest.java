package com.railcab.train.cancellation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.railcab.train.booking.persistence.TrainBooking;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CancellationJsonTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode json(String s) {
        return CancellationJson.parse(s);
    }

    @Test
    void parseNeverThrows() {
        assertThat(json(null).isObject()).isTrue();
        assertThat(json("  ").isEmpty()).isTrue();
        assertThat(json("{broken").isEmpty()).isTrue();
        assertThat(json("").isEmpty()).isTrue();
        assertThat(json("{\"a\":1}").get("a").asInt()).isEqualTo(1);
    }

    @Test
    void textHelpers() {
        JsonNode n = json("{\"a\":\"x\",\"b\":null}");
        assertThat(CancellationJson.text(n, "a")).isEqualTo("x");
        assertThat(CancellationJson.text(n, "b")).isNull();
        assertThat(CancellationJson.text(n, "missing")).isNull();
        assertThat(CancellationJson.text(null, "a")).isNull();
        assertThat(CancellationJson.textOrEmpty(n, "b")).isEmpty();
        assertThat(CancellationJson.textOrEmpty(n, "a")).isEqualTo("x");
    }

    @Test
    void firstNonBlankFallsBackToTheLastValue() {
        assertThat(CancellationJson.firstNonBlank(null, " ", "v", "w")).isEqualTo("v");
        assertThat(CancellationJson.firstNonBlank(null, " ")).isEqualTo(" ");
        assertThat(CancellationJson.firstNonBlank()).isNull();
    }

    @Test
    void passengerListLookup() {
        assertThat(CancellationJson.passengerKey(null)).isNull();
        assertThat(CancellationJson.passengerKey(json("{\"psgnDtlList\":[]}"))).isEqualTo("psgnDtlList");
        assertThat(CancellationJson.passengerKey(json("{\"passengerList\":[]}"))).isEqualTo("passengerList");
        assertThat(CancellationJson.passengerKey(json("{}"))).isNull();
        assertThat(CancellationJson.passengers(json("{\"psgnDtlList\":[1]}"))).hasSize(1);
        assertThat(CancellationJson.passengers(json("{\"psgnDtlList\":\"x\"}"))).isNull();
        assertThat(CancellationJson.passengers(json("{}"))).isNull();
    }

    @Test
    void reservationIdFallbackOrder() {
        TrainBooking b = new TrainBooking();
        assertThat(CancellationJson.resolveReservationId(b, json("{}"))).isNull();
        b.setTransactionId("TX");
        assertThat(CancellationJson.resolveReservationId(b, json("{}"))).isEqualTo("TX");
        b.setReservationId("RS");
        assertThat(CancellationJson.resolveReservationId(b, json("{}"))).isEqualTo("RS");
        assertThat(CancellationJson.resolveReservationId(b, json("{\"reservationID\":\"C\"}"))).isEqualTo("C");
        assertThat(CancellationJson.resolveReservationId(b, json("{\"reservationID\":\"C\",\"reservationId\":\"B\"}"))).isEqualTo("B");
        assertThat(CancellationJson.resolveReservationId(b, json("{\"txnId\":\"A\",\"reservationId\":\"B\"}"))).isEqualTo("A");
    }

    @Test
    void numericParsing() {
        assertThat(CancellationJson.num(null, "a")).isEqualTo(BigDecimal.ZERO);
        assertThat(CancellationJson.num(json("{\"a\":12.5}"), "a")).isEqualByComparingTo("12.5");
        assertThat(CancellationJson.num(json("{\"a\":\"  -3.5 INR\"}"), "a")).isEqualByComparingTo("-3.5");
        assertThat(CancellationJson.num(json("{\"a\":\"abc\"}"), "a")).isEqualTo(BigDecimal.ZERO);
        assertThat(CancellationJson.num(json("{}"), "a")).isEqualTo(BigDecimal.ZERO);
        assertThat(CancellationJson.toBigDecimal(null)).isNull();
        assertThat(CancellationJson.toBigDecimal(JsonNodeFactory.instance.nullNode())).isNull();
        assertThat(CancellationJson.toBigDecimal(json("{\"a\":\".75\"}").get("a"))).isEqualByComparingTo("0.75");
        assertThat(CancellationJson.toBigDecimal(json("{\"a\":\"\"}").get("a"))).isNull();
    }

    @Test
    void arraysAndObjects() {
        assertThat(CancellationJson.arrayOrSingleton(null)).isEmpty();
        assertThat(CancellationJson.arrayOrSingleton(JsonNodeFactory.instance.nullNode())).isEmpty();
        assertThat(CancellationJson.arrayOrSingleton(json("{}").get("missing"))).isEmpty();
        assertThat(CancellationJson.arrayOrSingleton(json("[1,2]"))).hasSize(2);
        assertThat(CancellationJson.arrayOrSingleton(json("{\"a\":1}"))).hasSize(1);
        assertThat(CancellationJson.arrayOrSingleton(json("\"text\""))).isEmpty();
        assertThat(CancellationJson.firstOrObject(json("[{\"a\":1},{\"a\":2}]")).get("a").asInt()).isEqualTo(1);
        assertThat(CancellationJson.firstOrObject(json("[]")).isObject()).isTrue();
    }

    @Test
    void plainConversionAndEncoding() {
        assertThat(CancellationJson.plain(null)).isNull();
        assertThat(CancellationJson.plain(JsonNodeFactory.instance.nullNode())).isNull();
        assertThat(CancellationJson.plain(json("{\"a\":[1,\"x\"]}"))).isEqualTo(Map.of("a", List.of(1, "x")));
        assertThat(CancellationJson.nullSafe(null).isNull()).isTrue();
        JsonNode node = JSON.createObjectNode();
        assertThat(CancellationJson.nullSafe(node)).isSameAs(node);
        assertThat(CancellationJson.encode("a b/c")).isEqualTo("a%20b%2Fc");
    }
}
