package com.railcab.wallet.common.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The wire amount {code, value}: written as an object with a number, read from the object or from the legacy forms (a bare
 * number or a decimal string, in the ledger currency), by both Jackson 3 (web) and Jackson 2 (outbox, clients).
 */
class MoneyAmountTest {

    private final tools.jackson.databind.ObjectMapper jackson3 = tools.jackson.databind.json.JsonMapper.builder().build();
    private final com.fasterxml.jackson.databind.ObjectMapper jackson2 = new com.fasterxml.jackson.databind.ObjectMapper();

    record Body(MoneyAmount amount) {
    }

    private String before;

    /** The ledger currency is JVM-wide (Spring tests set XTS): pin INR here and give the previous value back. */
    @BeforeEach
    void pinLedgerCurrency() {
        before = LedgerCurrency.code();
        LedgerCurrency.configure(MoneyConstants.DEFAULT_CURRENCY);
    }

    @AfterEach
    void restoreLedgerCurrency() {
        LedgerCurrency.configure(before);
    }

    @Test
    void ofNormalisesTheCodeAndRoundsToTheCurrencyDecimals() {
        assertThat(MoneyAmount.of(new BigDecimal("10.005"), "inr")).isEqualTo(new MoneyAmount("INR", new BigDecimal("10.01")));
        assertThat(MoneyAmount.of(new BigDecimal("10.5"), "JPY").value()).isEqualByComparingTo("11");
        assertThat(MoneyAmount.of(new BigDecimal("1.2345"), "KWD").value().scale()).isEqualTo(3);
        assertThat(MoneyAmount.ofNullable(null, "INR")).isNull();
        assertThatThrownBy(() -> MoneyAmount.of(BigDecimal.ONE, "RUPEES")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MoneyAmount.of(null, "INR")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void writesTheObjectWithANumberValue() throws Exception {
        String json = jackson3.writeValueAsString(new Body(MoneyAmount.of(new BigDecimal("150"), "INR")));
        assertThat(json).isEqualTo("{\"amount\":{\"code\":\"INR\",\"value\":150.00}}");
        assertThat(jackson2.writeValueAsString(new Body(MoneyAmount.of(new BigDecimal("150"), "INR"))))
                .isEqualTo("{\"amount\":{\"code\":\"INR\",\"value\":150.00}}");
    }

    @Test
    void readsTheObjectWithANumberOrAStringValue() throws Exception {
        for (String json : new String[] {"{\"amount\":{\"code\":\"INR\",\"value\":150.50}}",
                "{\"amount\":{\"code\":\"INR\",\"value\":\"150.50\"}}"}) {
            assertThat(jackson3.readValue(json, Body.class).amount()).as(json).isEqualTo(new MoneyAmount("INR", new BigDecimal("150.50")));
            assertThat(jackson2.readValue(json, Body.class).amount()).as(json).isEqualTo(new MoneyAmount("INR", new BigDecimal("150.50")));
        }
    }

    @Test
    void readsTheLegacyNumberAndStringInTheLedgerCurrency() throws Exception {
        LedgerCurrency.configure("aed");
        for (String json : new String[] {"{\"amount\":99.95}", "{\"amount\":\"99.95\"}"}) {
            assertThat(jackson3.readValue(json, Body.class).amount()).as(json).isEqualTo(new MoneyAmount("AED", new BigDecimal("99.95")));
            assertThat(jackson2.readValue(json, Body.class).amount()).as(json).isEqualTo(new MoneyAmount("AED", new BigDecimal("99.95")));
        }
        // numbers are read from their text, never through a double
        assertThat(jackson3.readValue("{\"amount\":1234567890123456.78}", Body.class).amount().value())
                .isEqualByComparingTo("1234567890123456.78");
    }

    @Test
    void missingOrBlankAmountsStayNullAndAMissingCodeIsTheLedgerCurrency() throws Exception {
        assertThat(jackson3.readValue("{\"amount\":null}", Body.class).amount()).isNull();
        assertThat(jackson3.readValue("{\"amount\":\" \"}", Body.class).amount()).isNull();
        assertThat(jackson3.readValue("{}", Body.class).amount()).isNull();
        assertThat(jackson3.readValue("{\"amount\":{\"value\":5}}", Body.class).amount()).isEqualTo(new MoneyAmount("INR", new BigDecimal("5")));
        assertThat(jackson2.readValue("{\"amount\":{\"value\":5}}", Body.class).amount()).isEqualTo(new MoneyAmount("INR", new BigDecimal("5")));
    }

    @Test
    void somethingThatIsNotAnAmountIsRefused() {
        assertThatThrownBy(() -> jackson3.readValue("{\"amount\":\"ten\"}", Body.class)).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> jackson3.readValue("{\"amount\":true}", Body.class)).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> jackson2.readValue("{\"amount\":{\"code\":\"INR\",\"value\":[1]}}", Body.class))
                .isInstanceOf(Exception.class);
    }

    @Test
    void theLedgerCurrencyHelperRoundsAndKeepsNull() {
        assertThat(LedgerCurrency.amount(new BigDecimal("3"))).isEqualTo(new MoneyAmount("INR", new BigDecimal("3.00")));
        assertThat(LedgerCurrency.amount(null)).isNull();
        assertThatThrownBy(() -> LedgerCurrency.configure("nope")).isInstanceOf(IllegalArgumentException.class);
        assertThat(Map.of("k", LedgerCurrency.code())).containsEntry("k", "INR");
    }
}
