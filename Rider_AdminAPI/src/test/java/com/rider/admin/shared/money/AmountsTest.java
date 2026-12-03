package com.rider.admin.shared.money;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.bson.types.Decimal128;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class AmountsTest {

    @Test
    void readsEveryStoredShapeThroughItsDecimalText() {
        assertThat(Amounts.of(new BigDecimal("12.34"))).isEqualByComparingTo("12.34");
        assertThat(Amounts.of(10.1d)).isEqualTo(new BigDecimal("10.1"));
        assertThat(Amounts.of(120)).isEqualByComparingTo("120");
        assertThat(Amounts.of(new Decimal128(new BigDecimal("99.99")))).isEqualByComparingTo("99.99");
        assertThat(Amounts.of(" 45.50 ")).isEqualByComparingTo("45.5");
    }

    @Test
    void anythingThatIsNotAFiniteNumberIsNoAmount() {
        assertThat(Amounts.of((Object) null)).isNull();
        assertThat(Amounts.of("")).isNull();
        assertThat(Amounts.of("abc")).isNull();
        assertThat(Amounts.of(Double.NaN)).isNull();
        assertThat(Amounts.of(Boolean.TRUE)).isNull();
    }

    @Test
    void firstOfSkipsValuesThatAreNotAmounts() {
        assertThat(Amounts.firstOf(null, "x", 7, 8)).isEqualByComparingTo("7");
        assertThat(Amounts.firstOf(null, "x")).isNull();
    }

    @Test
    void readsJsonNumbersOnly() throws Exception {
        JsonNode node = new ObjectMapper().readTree("{\"a\":10.25,\"b\":\"10\",\"c\":null,\"d\":3}");
        assertThat(Amounts.of(node, "a")).isEqualByComparingTo("10.25");
        assertThat(Amounts.of(node, "d")).isEqualByComparingTo("3");
        assertThat(Amounts.of(node, "b")).isNull();
        assertThat(Amounts.of(node, "c")).isNull();
        assertThat(Amounts.of(node, "missing")).isNull();
        assertThat(Amounts.of((JsonNode) null, "a")).isNull();
    }

    @Test
    void sumsRoundsAndAveragesHalfUp() {
        assertThat(Amounts.sum(Stream.of(new BigDecimal("0.10"), null, new BigDecimal("0.20")))).isEqualByComparingTo("0.30");
        assertThat(Amounts.orZero(null)).isEqualByComparingTo("0");
        assertThat(Amounts.money(new BigDecimal("2.345"))).isEqualTo(new BigDecimal("2.35"));
        assertThat(Amounts.money(null)).isNull();
        assertThat(Amounts.whole(new BigDecimal("2.5"))).isEqualTo(new BigDecimal("3"));
        assertThat(Amounts.whole(null)).isEqualTo(BigDecimal.ZERO);
        assertThat(Amounts.average(new BigDecimal("10"), 3)).isEqualTo(new BigDecimal("3.33"));
        assertThat(Amounts.average(new BigDecimal("10"), 0)).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void aCurrencyTravelsOnlyWithASetAmount() {
        assertThat(AmountCurrency.pick(null, "USD", "INR")).isNull();
        assertThat(AmountCurrency.pick(BigDecimal.ONE, "USD", "INR")).isEqualTo("USD");
        assertThat(AmountCurrency.pick(BigDecimal.ONE, null, "AED")).isEqualTo("AED");
        assertThat(AmountCurrency.stored(null, BigDecimal.ONE)).isEqualTo(MoneyConstants.DEFAULT_CURRENCY);
        assertThat(AmountCurrency.stored("USD", BigDecimal.ONE)).isEqualTo("USD");
        assertThat(AmountCurrency.stored("USD", null)).isNull();
    }

    @Test
    void theDeploymentCurrencyDefaultsToInr() {
        assertThat(new MoneyProperties().getCurrency()).isEqualTo("INR");
    }
}
