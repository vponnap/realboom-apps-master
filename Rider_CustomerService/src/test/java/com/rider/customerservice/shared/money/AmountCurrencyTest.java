package com.rider.customerservice.shared.money;

import com.rider.customerservice.config.MoneyProperties;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class AmountCurrencyTest {

    @Test
    void currencyIsSetOnlyWhereTheAmountIsSet() {
        assertThat(AmountCurrency.of(new BigDecimal("10.50"), "INR")).isEqualTo("INR");
        assertThat(AmountCurrency.of(BigDecimal.ZERO, "AED")).isEqualTo("AED");
        assertThat(AmountCurrency.of(null, "INR")).isNull();
    }

    @Test
    void deploymentCurrencyDefaultsToInr() {
        assertThat(new MoneyProperties().getCurrency()).isEqualTo("INR");
    }
}
