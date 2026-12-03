package com.rider.pricingservice.service;



import com.rider.pricingservice.config.MoneyProperties;
import com.rider.pricingservice.shared.money.Money;
import com.rider.pricingservice.config.PricingSettingKeys;
import com.rider.pricingservice.config.PricingSettings;
import com.rider.pricingservice.dto.LongPickupFeeRequest;
import com.rider.pricingservice.dto.LongPickupFeeResponse;
import com.rider.pricingservice.security.FareQuoteProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static com.rider.pricingservice.service.CityPricingFixture.callerIs;
import static com.rider.pricingservice.service.CityPricingFixture.configClient;
import static com.rider.pricingservice.service.CityPricingFixture.noCaller;
import static com.rider.pricingservice.service.CityPricingFixture.settings;
import static org.assertj.core.api.Assertions.assertThat;

/** Long-pickup fee: fee = min(max(0, d - freeKm) x perKmFee, maxFee when > 0); freeKm 0 = off. */
class LongPickupFeeServiceTest {

    @AfterEach
    void tearDown() {
        noCaller();
    }

    private static LongPickupFeeService service(Map<String, Object> values) {
        return new LongPickupFeeService(new PricingSettings(new FareQuoteProperties(), configClient(values)),
                new MoneyProperties());
    }

    @Test
    void formulaChargesOnlyTheDistanceBeyondTheFreeKm() {
        assertThat(LongPickupFeeService.fee(new BigDecimal("7.5"), new BigDecimal("3"), new BigDecimal("4"), BigDecimal.ZERO))
                .isEqualByComparingTo("18.00");
        assertThat(LongPickupFeeService.fee(new BigDecimal("2"), new BigDecimal("3"), new BigDecimal("4"), BigDecimal.ZERO))
                .isEqualByComparingTo("0.00");
    }

    @Test
    void capLimitsTheFeeOnlyWhenAboveZero() {
        assertThat(LongPickupFeeService.fee(new BigDecimal("20"), new BigDecimal("3"), new BigDecimal("4"), new BigDecimal("25")))
                .isEqualByComparingTo("25.00");
        assertThat(LongPickupFeeService.fee(new BigDecimal("20"), new BigDecimal("3"), new BigDecimal("4"), null))
                .isEqualByComparingTo("68.00");
    }

    @Test
    void freeKmZeroSwitchesTheFeeOff() {
        assertThat(LongPickupFeeService.fee(new BigDecimal("50"), BigDecimal.ZERO, new BigDecimal("4"), BigDecimal.ZERO))
                .isEqualByComparingTo("0.00");
        assertThat(LongPickupFeeService.fee(null, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO)).isEqualByComparingTo("0");
        assertThat(LongPickupFeeService.fee(BigDecimal.TEN, BigDecimal.ONE, null, BigDecimal.ZERO)).isEqualByComparingTo("0");
    }

    @Test
    void computeReadsTheCitysSettingsAndReturnsThem() {
        Map<String, Object> values = settings();
        values.put(PricingSettingKeys.LONG_PICKUP_FREE_KM + "|HYD", new BigDecimal("2"));
        values.put(PricingSettingKeys.LONG_PICKUP_PER_KM_FEE + "|HYD", new BigDecimal("6"));
        values.put(PricingSettingKeys.LONG_PICKUP_MAX_FEE + "|HYD", new BigDecimal("30"));
        callerIs("SERVICE", "org-a");

        LongPickupFeeResponse hyd = service(values).compute(new LongPickupFeeRequest("hyd", "BIKE", 5.0));
        assertThat(hyd.fee()).isEqualTo(Money.of(new java.math.BigDecimal("18"), "INR"));
        assertThat(hyd.freeKm()).isEqualByComparingTo("2");
        assertThat(hyd.perKmFee()).isEqualByComparingTo("6");
        assertThat(hyd.maxFee().value()).isEqualByComparingTo("30");

        LongPickupFeeResponse other = service(values).compute(new LongPickupFeeRequest("BLR", "BIKE", 50.0));
        assertThat(other.fee().value()).isEqualByComparingTo("0.00");
    }

    @Test
    void offWithoutLiveConfig() {
        LongPickupFeeService plain = new LongPickupFeeService(new PricingSettings(new FareQuoteProperties()), new MoneyProperties());

        assertThat(plain.compute(new LongPickupFeeRequest(null, null, 99.0)).fee().value()).isEqualByComparingTo("0");
        assertThat(plain.maxFeeShown(null, null)).isNull();
    }

    @Test
    void maxShownIsNullWhenUncappedOrNoPerKmFee() {
        Map<String, Object> values = settings();
        values.put(PricingSettingKeys.LONG_PICKUP_FREE_KM, new BigDecimal("2"));
        values.put(PricingSettingKeys.LONG_PICKUP_PER_KM_FEE, new BigDecimal("6"));
        assertThat(service(values).maxFeeShown(null, null)).isNull();

        values.put(PricingSettingKeys.LONG_PICKUP_PER_KM_FEE, BigDecimal.ZERO);
        values.put(PricingSettingKeys.LONG_PICKUP_MAX_FEE, BigDecimal.TEN);
        assertThat(service(values).maxFeeShown(null, null)).isNull();
    }
}
