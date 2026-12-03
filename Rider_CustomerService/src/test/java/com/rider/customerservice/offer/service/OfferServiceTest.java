package com.rider.customerservice.offer.service;

import com.rider.customerservice.offer.entity.PromoCodeEntity;
import com.rider.customerservice.offer.repository.PromoCodeRepository;
import com.rider.customerservice.offer.repository.PromoCodeUsageRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OfferServiceTest {

    private final PromoCodeRepository promoCodeRepository = mock(PromoCodeRepository.class);
    private final PromoCodeUsageRepository usageRepository = mock(PromoCodeUsageRepository.class);
    private final OfferService offerService = new OfferService(promoCodeRepository, usageRepository);

    private PromoCodeEntity.PromoCodeEntityBuilder validPromo() {
        return PromoCodeEntity.builder()
                .id("p1")
                .code("SAVE10")
                .discountType("PERCENTAGE")
                .discountValue(new BigDecimal("10"))
                .usageLimit(0)
                .usedCount(0)
                .perUserLimit(1)
                .isActive(true);
    }

    @Test
    void excludesPromoNotYetValid() {
        when(promoCodeRepository.findByIsActiveTrueOrderByValidUntilAsc()).thenReturn(
                List.of(validPromo().validFrom(LocalDateTime.now().plusDays(1)).build()));

        assertThat(offerService.listOffers("user-1")).isEmpty();
    }

    @Test
    void excludesExpiredPromo() {
        when(promoCodeRepository.findByIsActiveTrueOrderByValidUntilAsc()).thenReturn(
                List.of(validPromo().validUntil(LocalDateTime.now().minusDays(1)).build()));

        assertThat(offerService.listOffers("user-1")).isEmpty();
    }

    @Test
    void excludesPromoAtUsageLimit() {
        when(promoCodeRepository.findByIsActiveTrueOrderByValidUntilAsc()).thenReturn(
                List.of(validPromo().usageLimit(5).usedCount(5).build()));

        assertThat(offerService.listOffers("user-1")).isEmpty();
    }

    @Test
    void unlimitedUsageLimitOfZeroIsNeverExcluded() {
        when(promoCodeRepository.findByIsActiveTrueOrderByValidUntilAsc()).thenReturn(
                List.of(validPromo().usageLimit(0).usedCount(1000).build()));
        when(usageRepository.countByUserIdPerPromoCode(eq("user-1"), any())).thenReturn(java.util.Map.of("SAVE10", 0L));

        assertThat(offerService.listOffers("user-1")).hasSize(1);
    }

    @Test
    void excludesPromoUserAlreadyUsedUpToPerUserLimit() {
        when(promoCodeRepository.findByIsActiveTrueOrderByValidUntilAsc()).thenReturn(
                List.of(validPromo().perUserLimit(1).build()));
        when(usageRepository.countByUserIdPerPromoCode(eq("user-1"), any())).thenReturn(java.util.Map.of("SAVE10", 1L));

        assertThat(offerService.listOffers("user-1")).isEmpty();
    }

    @Test
    void includesValidPromoNotYetUsedByUser() {
        when(promoCodeRepository.findByIsActiveTrueOrderByValidUntilAsc()).thenReturn(
                List.of(validPromo().build()));
        when(usageRepository.countByUserIdPerPromoCode(eq("user-1"), any())).thenReturn(java.util.Map.of("SAVE10", 0L));

        List<com.rider.customerservice.offer.dto.OfferResponse> offers = offerService.listOffers("user-1");

        assertThat(offers).hasSize(1);
        assertThat(offers.get(0).code()).isEqualTo("SAVE10");
        assertThat(offers.get(0).description()).isEqualTo("");
        assertThat(offers.get(0).applicableVehicleTypes()).isEmpty();
    }

    @Test
    void usageOfAllLivePromosIsCountedInOneGroupedQuery() {
        when(promoCodeRepository.findByIsActiveTrueOrderByValidUntilAsc()).thenReturn(List.of(
                validPromo().id("p1").code("A").perUserLimit(1).build(),
                validPromo().id("p2").code("B").perUserLimit(2).build(),
                validPromo().id("p3").code("C").perUserLimit(1).build(),
                validPromo().id("p4").code("OLD").validUntil(LocalDateTime.now().minusDays(1)).build()));
        // A used once (limit 1: gone), B used once (limit 2: kept), C never used (kept)
        when(usageRepository.countByUserIdPerPromoCode(eq("user-1"), any())).thenReturn(java.util.Map.of("A", 1L, "B", 1L));

        assertThat(offerService.listOffers("user-1")).extracting(o -> o.code()).containsExactly("B", "C");
        org.mockito.Mockito.verify(usageRepository).countByUserIdPerPromoCode("user-1", java.util.Set.of("A", "B", "C"));
        org.mockito.Mockito.verify(usageRepository, org.mockito.Mockito.never()).countByUserIdAndPromoCode(any(), any());
    }
}
