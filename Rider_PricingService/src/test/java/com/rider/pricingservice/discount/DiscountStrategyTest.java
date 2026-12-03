package com.rider.pricingservice.discount;

import com.rider.pricingservice.domain.PromoCodeEntity;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class DiscountStrategyTest {

    private final PercentageDiscountStrategy percentage = new PercentageDiscountStrategy();
    private final FlatDiscountStrategy flat = new FlatDiscountStrategy();

    private static PromoCodeEntity promo(String value, String maxDiscount) {
        PromoCodeEntity promo = new PromoCodeEntity();
        promo.setDiscountValue(value == null ? null : new BigDecimal(value));
        promo.setMaxDiscountAmount(maxDiscount == null ? null : new BigDecimal(maxDiscount));
        return promo;
    }

    @Test
    void percentage_roundsHalfUpToTwoDecimals() {
        // 12.5% of 33.33 = 4.166250 -> 4.17
        assertThat(percentage.calculate(promo("12.5", null), new BigDecimal("33.33"))).isEqualByComparingTo("4.17");
    }

    @Test
    void percentage_isCappedByMaxDiscountAmount() {
        assertThat(percentage.calculate(promo("50", "30"), new BigDecimal("200.00"))).isEqualByComparingTo("30.00");
    }

    @Test
    void percentage_hasNoBinaryFloatingPointDrift() {
        // 0.1 + 0.2 style drift: 10% of 0.30 must be exactly 0.03
        assertThat(percentage.calculate(promo("10", null), new BigDecimal("0.30"))).isEqualByComparingTo("0.03");
    }

    @Test
    void percentage_withoutValueGivesZero() {
        assertThat(percentage.calculate(promo(null, null), new BigDecimal("100.00"))).isEqualByComparingTo("0.00");
    }

    @Test
    void flat_isCappedByTheFare() {
        assertThat(flat.calculate(promo("80", null), new BigDecimal("60.00"))).isEqualByComparingTo("60.00");
        assertThat(flat.calculate(promo("20", null), new BigDecimal("60.00"))).isEqualByComparingTo("20.00");
    }
}
