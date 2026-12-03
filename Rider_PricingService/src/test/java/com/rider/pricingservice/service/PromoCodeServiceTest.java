package com.rider.pricingservice.service;


import com.rider.pricingservice.shared.money.Money;
import com.rider.pricingservice.config.MoneyProperties;
import com.rider.pricingservice.discount.FlatDiscountStrategy;
import com.rider.pricingservice.discount.PercentageDiscountStrategy;
import com.rider.pricingservice.domain.PromoCodeEntity;
import com.rider.pricingservice.dto.PromoValidateResponse;
import com.rider.pricingservice.exception.PricingException;
import com.rider.pricingservice.repository.PromoCodeRepository;
import com.rider.pricingservice.repository.PromoCodeUsageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Every rejection reason of promo validation plus the happy paths for both discount kinds. */
class PromoCodeServiceTest {

    private PromoCodeRepository promos;
    private PromoCodeUsageRepository usages;
    private PromoCodeService service;

    @BeforeEach
    void setUp() {
        promos = mock(PromoCodeRepository.class);
        usages = mock(PromoCodeUsageRepository.class);
        service = new PromoCodeService(promos, usages, List.of(new FlatDiscountStrategy(), new PercentageDiscountStrategy()), new MoneyProperties());
    }

    private PromoCodeEntity.PromoCodeEntityBuilder base() {
        return PromoCodeEntity.builder().id("p1").code("SAVE").discountType("FLAT").discountValue(new BigDecimal("20"));
    }

    private void promoIs(PromoCodeEntity promo) {
        when(promos.findActiveByCodeFor(eq("SAVE"), any())).thenReturn(Optional.of(promo));
        when(usages.countByUserIdAndPromoCode(eq("u1"), eq("SAVE"), any())).thenReturn(0L);
    }

    private PromoValidateResponse validate() {
        return service.validate(" save ", "u1", "BIKE", Money.of(new BigDecimal("100"), "INR"));
    }

    @Test
    void unknownCodeIsInvalid() {
        when(promos.findActiveByCodeFor(eq("SAVE"), any())).thenReturn(Optional.empty());

        PromoValidateResponse r = validate();

        assertThat(r.valid()).isFalse();
        assertThat(r.message()).contains("not found");
        assertThat(r.promoCode()).isEqualTo("SAVE");
    }

    @Test
    void notYetActiveAndExpiredAreInvalid() {
        promoIs(base().validFrom(LocalDateTime.now().plusDays(1)).build());
        assertThat(validate().message()).contains("not yet active");

        promoIs(base().validUntil(LocalDateTime.now().minusDays(1)).build());
        assertThat(validate().message()).contains("expired");
    }

    @Test
    void usageLimitReachedIsInvalidButZeroMeansUnlimited() {
        promoIs(base().usageLimit(5).usedCount(5).build());
        assertThat(validate().message()).contains("usage limit");

        promoIs(base().usageLimit(0).usedCount(99).build());
        assertThat(validate().valid()).isTrue();
    }

    @Test
    void minimumOrderAmountIsEnforced() {
        promoIs(base().minOrderAmount(new BigDecimal("500")).build());

        PromoValidateResponse r = validate();

        assertThat(r.valid()).isFalse();
        assertThat(r.message()).contains("500");
    }

    @Test
    void vehicleTypeRestrictionIsEnforced() {
        promoIs(base().applicableVehicleTypes(List.of("AUTO")).build());
        assertThat(validate().message()).contains("not valid for BIKE");

        promoIs(base().applicableVehicleTypes(List.of("BIKE")).build());
        assertThat(validate().valid()).isTrue();

        promoIs(base().applicableVehicleTypes(List.of()).build());
        assertThat(validate().valid()).isTrue();
    }

    @Test
    void perUserLimitIsEnforcedWithDefaultOfOne() {
        promoIs(base().perUserLimit(null).build());
        when(usages.countByUserIdAndPromoCode(eq("u1"), eq("SAVE"), any())).thenReturn(1L);
        assertThat(validate().message()).contains("already used");

        promoIs(base().perUserLimit(3).build());
        when(usages.countByUserIdAndPromoCode(eq("u1"), eq("SAVE"), any())).thenReturn(2L);
        assertThat(validate().valid()).isTrue();
    }

    @Test
    void flatDiscountIsAppliedAndFinalAmountNeverNegative() {
        promoIs(base().build());
        PromoValidateResponse ok = validate();
        assertThat(ok.valid()).isTrue();
        assertThat(ok.discountAmount()).isEqualTo(Money.of(new BigDecimal("20"), "INR"));
        assertThat(ok.finalAmount().value()).isEqualByComparingTo("80.00");
        assertThat(ok.discountType()).isEqualTo("FLAT");

        promoIs(base().discountValue(new BigDecimal("500")).build());
        assertThat(validate().finalAmount().value()).isEqualByComparingTo("0");
    }

    @Test
    void percentageDiscountMessageMentionsPercent() {
        promoIs(base().discountType("PERCENTAGE").discountValue(new BigDecimal("10")).build());

        PromoValidateResponse r = validate();

        assertThat(r.valid()).isTrue();
        assertThat(r.discountAmount().value()).isEqualByComparingTo("10");
        assertThat(r.message()).contains("10%");
    }

    @Test
    void unknownDiscountTypeFailsLoudly() {
        promoIs(base().discountType("BOGUS").build());

        assertThatThrownBy(this::validate).isInstanceOf(PricingException.class).hasMessageContaining("BOGUS");
    }
}
