package com.railcab.train.commission.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class TrainClassCommissionCurrenciesTest {

    private static TrainClassCommission commission(String type) {
        TrainClassCommission c = new TrainClassCommission();
        c.setCommissionType(type);
        c.setCommissionValue(new BigDecimal("15.000"));
        return c;
    }

    @Test
    void aFlatValueIsAnAmountWithACurrency_aPercentageHasNone() {
        TrainClassCommission flat = commission("flat");
        TrainClassCommissionCurrencies.fill(flat, "INR");
        assertThat(flat.getCommissionValueCurrency()).isEqualTo("INR");

        TrainClassCommission pct = commission("Percentage");
        pct.setCommissionValueCurrency("INR");
        TrainClassCommissionCurrencies.fill(pct, "INR");
        assertThat(pct.getCommissionValueCurrency()).isNull();

        // switching a flat commission to a percentage drops the currency
        flat.setCommissionType("percentage");
        TrainClassCommissionCurrencies.fill(flat, "INR");
        assertThat(flat.getCommissionValueCurrency()).isNull();
        assertThat(TrainClassCommissionCurrencies.isPercentage(null)).isFalse();
    }
}
