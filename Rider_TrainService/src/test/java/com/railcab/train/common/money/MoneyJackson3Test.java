package com.railcab.train.common.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.json.JsonMapper;

/** Spring MVC in this service uses Jackson 3: the same shape must be written and read there. */
class MoneyJackson3Test {

    private final JsonMapper mapper = JsonMapper.builder().build();

    record Holder(Money amount) {
    }

    @AfterEach
    void resetDefault() {
        MoneyDefaults.useCurrency(MoneyDefaults.FALLBACK_CURRENCY);
    }

    @Test
    void writesTheObject() {
        assertThat(mapper.writeValueAsString(new Holder(Money.of(new BigDecimal("1500"), "INR"))))
                .isEqualTo("{\"amount\":{\"code\":\"INR\",\"value\":1500.00}}");
    }

    @Test
    void readsTheObjectAndTheLegacyShape() {
        assertThat(mapper.readValue("{\"amount\":{\"code\":\"aed\",\"value\":\"9.5\"}}", Holder.class).amount())
                .isEqualTo(new Money("AED", new BigDecimal("9.50")));
        assertThat(mapper.readValue("{\"amount\":12}", Holder.class).amount()).isEqualTo(new Money("INR", new BigDecimal("12.00")));
        MoneyDefaults.useCurrency("USD");
        assertThat(mapper.readValue("{\"amount\":\"3.10\"}", Holder.class).amount()).isEqualTo(new Money("USD", new BigDecimal("3.10")));
        assertThat(mapper.readValue("{\"amount\":{\"code\":\"INR\",\"value\":null}}", Holder.class).amount()).isNull();
        assertThat(mapper.readValue("{\"amount\":null}", Holder.class).amount()).isNull();
    }

    @Test
    void refusesAnInvalidAmount() {
        assertThatThrownBy(() -> mapper.readValue("{\"amount\":{\"code\":\"ZZZ\",\"value\":1}}", Holder.class))
                .isInstanceOf(DatabindException.class);
        assertThatThrownBy(() -> mapper.readValue("{\"amount\":{\"code\":\"INR\",\"value\":1.001}}", Holder.class))
                .isInstanceOf(DatabindException.class);
        assertThatThrownBy(() -> mapper.readValue("{\"amount\":\"x\"}", Holder.class)).isInstanceOf(DatabindException.class);
    }

    @Test
    void amountsUseTheRowsCurrencyOrTheDeployments() {
        assertThat(Amounts.of(new BigDecimal("5"), "AED")).isEqualTo(new Money("AED", new BigDecimal("5.00")));
        assertThat(Amounts.of(new BigDecimal("5"), null).code()).isEqualTo("INR");
        assertThat(Amounts.of(new BigDecimal("5")).code()).isEqualTo("INR");
        assertThat(Amounts.of(null)).isNull();
    }
}
