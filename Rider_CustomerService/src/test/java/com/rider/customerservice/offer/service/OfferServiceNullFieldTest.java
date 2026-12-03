package com.rider.customerservice.offer.service;


import com.rider.customerservice.shared.money.Money;
import com.rider.customerservice.offer.dto.OfferResponse;
import com.rider.customerservice.offer.entity.PromoCodeEntity;
import com.rider.customerservice.offer.repository.PromoCodeRepository;
import com.rider.customerservice.offer.repository.PromoCodeUsageRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Null-field and limit branches of {@link OfferService}. */
class OfferServiceNullFieldTest {

    private final PromoCodeRepository promos = mock(PromoCodeRepository.class);
    private final PromoCodeUsageRepository usage = mock(PromoCodeUsageRepository.class);
    private final OfferService service = new OfferService(promos, usage);

    private PromoCodeEntity.PromoCodeEntityBuilder base() {
        return PromoCodeEntity.builder().id("p").code("C").discountType("FLAT").discountValue(BigDecimal.TEN)
                .usedCount(0).isActive(true);
    }

    @Test
    void nullLimitsAndDatesAreTreatedAsUnbounded_andNullDisplayFieldsGetDefaults() {
        PromoCodeEntity p = base().usageLimit(null).perUserLimit(null).maxDiscountAmount(null).minOrderAmount(null).build();
        when(promos.findByIsActiveTrueOrderByValidUntilAsc()).thenReturn(List.of(p));
        when(usage.countByUserIdPerPromoCode(eq("u"), any())).thenReturn(java.util.Map.of("C", 0L));

        List<OfferResponse> out = service.listOffers("u");

        assertThat(out).hasSize(1);
        OfferResponse o = out.get(0);
        assertThat(o.maxDiscountAmount()).isEqualTo(new Money("INR", new BigDecimal("0.00")));
        assertThat(o.minOrderAmount()).isEqualTo(new Money("INR", new BigDecimal("0.00")));
        assertThat(o.validUntil()).isEmpty();
        assertThat(o.description()).isEmpty();
        assertThat(o.applicableVehicleTypes()).isEmpty();
    }

    @Test
    void nullPerUserLimitDefaultsToOneUse() {
        PromoCodeEntity p = base().usageLimit(null).perUserLimit(null).build();
        when(promos.findByIsActiveTrueOrderByValidUntilAsc()).thenReturn(List.of(p));
        when(usage.countByUserIdPerPromoCode(anyString(), any())).thenAnswer(inv -> ((java.util.Collection<String>) inv.getArgument(1)).stream().collect(java.util.stream.Collectors.toMap(c -> c, c -> 1L)));
        assertThat(service.listOffers("u")).isEmpty();
    }

    @Test
    void populatedPromoIsMappedAndRounded() {
        LocalDateTime until = LocalDateTime.now().plusDays(3);
        PromoCodeEntity p = base().usageLimit(5).usedCount(2).perUserLimit(3).description("d")
                .maxDiscountAmount(new BigDecimal("50.456")).maxDiscountAmountCurrency("AED").minOrderAmount(new BigDecimal("100"))
                .minOrderAmountCurrency("AED")
                .validFrom(LocalDateTime.now().minusDays(1)).validUntil(until)
                .applicableVehicleTypes(List.of("SEDAN")).build();
        when(promos.findByIsActiveTrueOrderByValidUntilAsc()).thenReturn(List.of(p));
        when(usage.countByUserIdPerPromoCode(eq("u"), any())).thenReturn(java.util.Map.of("C", 2L));

        OfferResponse o = service.listOffers("u").get(0);

        assertThat(o.maxDiscountAmount()).isEqualTo(new Money("AED", new BigDecimal("50.46")));
        assertThat(o.minOrderAmount()).isEqualTo(new Money("AED", new BigDecimal("100.00")));
        assertThat(o.validUntil()).isEqualTo(until.toString());
        assertThat(o.applicableVehicleTypes()).containsExactly("SEDAN");
    }
}
