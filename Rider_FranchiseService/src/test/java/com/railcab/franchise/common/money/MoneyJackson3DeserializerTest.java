package com.railcab.franchise.common.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Boot 4 reads request bodies with Jackson 3: the same {code, value} and legacy shapes as the Jackson 2 deserializer. */
class MoneyJackson3DeserializerTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    record Holder(Money amount) {
    }

    @AfterEach
    void resetDefault() {
        MoneyDefaults.useCurrency(MoneyDefaults.FALLBACK_CURRENCY);
    }

    @Test
    void readsTheObjectAndWritesItBack() {
        Holder read = mapper.readValue("{\"amount\":{\"code\":\"aed\",\"value\":\"99.5\"}}", Holder.class);

        assertThat(read.amount()).isEqualTo(new Money("AED", new BigDecimal("99.50")));
        assertThat(mapper.writeValueAsString(read)).isEqualTo("{\"amount\":{\"code\":\"AED\",\"value\":99.50}}");
        assertThat(mapper.readValue("{\"amount\":{\"code\":\"INR\",\"value\":null}}", Holder.class).amount()).isNull();
        assertThat(mapper.readValue("{\"amount\":null}", Holder.class).amount()).isNull();
    }

    @Test
    void readsTheLegacyBareAmountInTheDeploymentCurrency() {
        assertThat(mapper.readValue("{\"amount\":150.5}", Holder.class).amount()).isEqualTo(new Money("INR", new BigDecimal("150.50")));
        MoneyDefaults.useCurrency("JPY");
        assertThat(mapper.readValue("{\"amount\":\"1500\"}", Holder.class).amount()).isEqualTo(new Money("JPY", new BigDecimal("1500")));
        assertThat(mapper.readValue("{\"amount\":{\"value\":10}}", Holder.class).amount().code()).isEqualTo("JPY");
    }

    @Test
    void refusesAnUnknownCodeTooManyDecimalsOrANonNumber() {
        assertThatThrownBy(() -> mapper.readValue("{\"amount\":{\"code\":\"XYZ\",\"value\":1}}", Holder.class)).isInstanceOf(JacksonException.class);
        assertThatThrownBy(() -> mapper.readValue("{\"amount\":{\"code\":\"INR\",\"value\":1.005}}", Holder.class)).isInstanceOf(JacksonException.class);
        assertThatThrownBy(() -> mapper.readValue("{\"amount\":\"abc\"}", Holder.class)).isInstanceOf(JacksonException.class);
        assertThatThrownBy(() -> mapper.readValue("{\"amount\":true}", Holder.class)).isInstanceOf(JacksonException.class);
    }

    @Test
    void nonNegativeMoneyAcceptsZeroAndRefusesNegativeOrTooLargeAmounts() {
        NonNegativeMoney.Validator validator = new NonNegativeMoney.Validator();
        assertThat(validator.isValid(null, null)).isTrue();
        assertThat(validator.isValid(Money.of(BigDecimal.ZERO, "INR"), null)).isTrue();
        assertThat(validator.isValid(Money.of(new BigDecimal("999999999999.99"), "INR"), null)).isTrue();
        assertThat(validator.isValid(Money.of(new BigDecimal("-1"), "INR"), null)).isFalse();
        assertThat(validator.isValid(Money.of(new BigDecimal("1000000000000"), "INR"), null)).isFalse();
    }
}
