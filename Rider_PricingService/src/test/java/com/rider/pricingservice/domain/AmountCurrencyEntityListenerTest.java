package com.rider.pricingservice.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/** Every priced row written through JPA carries a currency next to each amount that is set (V8 checks). */
class AmountCurrencyEntityListenerTest {

    @SuppressWarnings("unchecked")
    private static AmountCurrencyEntityListener listener(String configured) {
        ObjectProvider<DefaultCurrency> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(configured == null ? null : () -> configured);
        return new AmountCurrencyEntityListener(provider);
    }

    @Test
    void aNewZoneTakesTheConfiguredCurrencyAndAMissingOverrideGetsNone() {
        GeoZoneEntity zone = new GeoZoneEntity();
        zone.setPickupFee(new BigDecimal("50.00"));

        listener("AED").recordCurrencies(zone);

        assertThat(zone.getBaseFareOverrideCurrency()).isEqualTo("AED");
        assertThat(zone.getPickupFeeCurrency()).isEqualTo("AED");
        assertThat(zone.getDropFeeCurrency()).isEqualTo("AED");
        assertThat(zone.getPerKmOverrideCurrency()).isNull();
    }

    @Test
    void aStoredZoneKeepsItsCurrencyAndAClearedAmountLosesIt() {
        GeoZoneEntity zone = new GeoZoneEntity();
        zone.setBaseFareOverrideCurrency("USD");
        zone.setPerKmOverrideCurrency("USD");
        zone.setPerKmOverride(null);

        listener("AED").recordCurrencies(zone);

        assertThat(zone.getBaseFareOverrideCurrency()).isEqualTo("USD");
        assertThat(zone.getPerKmOverrideCurrency()).isNull();
    }

    @Test
    void withoutAConfiguredCurrencyTheDefaultIsUsed() {
        PromoCodeUsageEntity usage = PromoCodeUsageEntity.builder().discountAmount(BigDecimal.TEN).build();
        PromoCodeUsageEntity none = PromoCodeUsageEntity.builder().build();

        listener(null).recordCurrencies(usage);
        listener(null).recordCurrencies(none);

        assertThat(usage.getDiscountAmountCurrency()).isEqualTo(PricingConstants.DEFAULT_CURRENCY);
        assertThat(none.getDiscountAmountCurrency()).isNull();
    }

    @Test
    void aPercentagePromoHasNoCurrencyOnItsValueAndAFlatOneHas() {
        PromoCodeEntity pct = PromoCodeEntity.builder().discountType(DiscountType.PERCENTAGE.name())
                .discountValue(BigDecimal.TEN).maxDiscountAmount(new BigDecimal("50")).build();
        PromoCodeEntity flat = PromoCodeEntity.builder().discountType(DiscountType.FLAT.name())
                .discountValue(BigDecimal.TEN).minOrderAmountCurrency("USD").build();

        listener("INR").recordCurrencies(pct);
        listener("INR").recordCurrencies(flat);

        assertThat(pct.getDiscountValueCurrency()).isNull();
        assertThat(pct.getMaxDiscountAmountCurrency()).isEqualTo("INR");
        assertThat(pct.getMinOrderAmountCurrency()).isEqualTo("INR");
        assertThat(flat.getDiscountValueCurrency()).isEqualTo("USD");
        assertThat(flat.getMaxDiscountAmountCurrency()).isNull();
        assertThat(flat.currencyOr("INR")).isEqualTo("USD");
    }

    @Test
    void everyRateOfACardGetsItsCurrencyAndOtherObjectsAreLeftAlone() {
        VehicleRateEmbeddable fresh = new VehicleRateEmbeddable();
        VehicleRateEmbeddable stored = new VehicleRateEmbeddable();
        stored.setBaseFareCurrency("USD");
        Map<String, VehicleRateEmbeddable> rates = new LinkedHashMap<>();
        rates.put("BIKE", fresh);
        rates.put("CAR", stored);
        FareConfigEntity card = new FareConfigEntity();
        card.setVehicleRates(rates);

        listener("INR").recordCurrencies(card);
        listener("INR").recordCurrencies("not an entity");

        assertThat(fresh.getPerKmRateCurrency()).isEqualTo("INR");
        assertThat(fresh.getWaitingChargePerMinCurrency()).isEqualTo("INR");
        assertThat(stored.getMinimumFareCurrency()).isEqualTo("USD");
    }
}
