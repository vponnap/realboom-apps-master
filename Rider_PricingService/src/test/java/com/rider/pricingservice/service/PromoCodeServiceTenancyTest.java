package com.rider.pricingservice.service;


import com.rider.pricingservice.shared.money.Money;
import com.rider.pricingservice.config.MoneyProperties;
import com.rider.pricingservice.discount.FlatDiscountStrategy;
import com.rider.pricingservice.domain.PromoCodeEntity;
import com.rider.pricingservice.domain.PromoCodeUsageEntity;
import com.rider.pricingservice.repository.PromoCodeRepository;
import com.rider.pricingservice.repository.PromoCodeUsageRepository;
import com.rider.pricingservice.security.AuthPrincipal;
import com.rider.pricingservice.security.TenantAccess;
import com.rider.pricingservice.security.TenantConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Promo lookup and redemption are scoped to the caller's organization. */
class PromoCodeServiceTenancyTest {

    private final PromoCodeRepository promos = mock(PromoCodeRepository.class);
    private final PromoCodeUsageRepository usages = mock(PromoCodeUsageRepository.class);
    private final PromoCodeService service = new PromoCodeService(promos, usages, List.of(new FlatDiscountStrategy()), new MoneyProperties());

    @AfterEach
    void clearCaller() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static void callerIs(String role, String tenantId) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(TenantConstants.PRINCIPAL_ATTRIBUTE, new AuthPrincipal("u1", role, tenantId));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private static PromoCodeEntity flat(String id, String tenantId) {
        return PromoCodeEntity.builder().id(id).code("SAVE").tenantId(tenantId).discountType("FLAT")
                .discountValue(new BigDecimal("10")).build();
    }

    @Test
    void validate_usesTheCallersOrganizationAndCountsRedemptionsInThatScope() {
        when(promos.findActiveByCodeFor("SAVE", "org-a")).thenReturn(Optional.of(flat("p-a", "org-a")));
        when(usages.countByUserIdAndPromoCode(eq("u1"), eq("SAVE"), any())).thenReturn(0L);
        callerIs("CUSTOMER", "org-a");

        assertThat(service.validate("save", "u1", "BIKE", Money.of(new BigDecimal("100"), "INR")).valid()).isTrue();

        ArgumentCaptor<TenantAccess.Scope> scope = ArgumentCaptor.forClass(TenantAccess.Scope.class);
        verify(usages).countByUserIdAndPromoCode(eq("u1"), eq("SAVE"), scope.capture());
        assertThat(scope.getValue().unrestricted()).isFalse();
        assertThat(scope.getValue().tenantId()).isEqualTo("org-a");
    }

    @Test
    void validate_userWithoutOrganizationOnlyReachesSharedPromos() {
        when(promos.findActiveByCodeFor("SAVE", null)).thenReturn(Optional.empty());
        callerIs("CUSTOMER", null);

        assertThat(service.validate("SAVE", "u1", "BIKE", Money.of(new BigDecimal("100"), "INR")).valid()).isFalse();
        verify(promos).findActiveByCodeFor("SAVE", null);
    }

    @Test
    void recordUsage_stampsTheOrganizationAndIncrementsTheResolvedPromoRow() {
        when(promos.findActiveByCodeFor("SAVE", "org-a")).thenReturn(Optional.of(flat("p-shared", null)));
        callerIs("CUSTOMER", "org-a");

        service.recordUsage("save", "u1", "ride-1", new BigDecimal("10"));

        ArgumentCaptor<PromoCodeUsageEntity> usage = ArgumentCaptor.forClass(PromoCodeUsageEntity.class);
        verify(usages).save(usage.capture());
        assertThat(usage.getValue().getTenantId()).isEqualTo("org-a");
        assertThat(usage.getValue().getDiscountAmountCurrency()).isEqualTo("INR");
        verify(promos).incrementUsedCount("p-shared");
    }

    @Test
    void recordUsage_serviceCallerWithoutOrganizationStoresNull() {
        when(promos.findActiveByCodeFor("SAVE", null)).thenReturn(Optional.of(flat("p-s", null)));
        callerIs("SERVICE", null);

        service.recordUsage("SAVE", "u1", "ride-1", BigDecimal.TEN);

        ArgumentCaptor<PromoCodeUsageEntity> usage = ArgumentCaptor.forClass(PromoCodeUsageEntity.class);
        verify(usages).save(usage.capture());
        assertThat(usage.getValue().getTenantId()).isNull();
    }

    @Test
    void recordUsage_recordsTheDiscountInThePromosCurrency() {
        PromoCodeEntity promo = flat("p-usd", "org-a");
        promo.setMinOrderAmountCurrency("USD");
        when(promos.findActiveByCodeFor("SAVE", "org-a")).thenReturn(Optional.of(promo));
        callerIs("CUSTOMER", "org-a");

        service.recordUsage("SAVE", "u1", "ride-1", new BigDecimal("5.50"));

        ArgumentCaptor<PromoCodeUsageEntity> usage = ArgumentCaptor.forClass(PromoCodeUsageEntity.class);
        verify(usages).save(usage.capture());
        assertThat(usage.getValue().getDiscountAmount()).isEqualByComparingTo("5.5");
        assertThat(usage.getValue().getDiscountAmountCurrency()).isEqualTo("USD");
    }

    @Test
    void recordUsage_unknownPromoUsesTheConfiguredCurrencyAndNoAmountGetsNoCurrency() {
        MoneyProperties money = new MoneyProperties();
        money.setCurrency("AED");
        PromoCodeService aed = new PromoCodeService(promos, usages, List.of(new FlatDiscountStrategy()), money);
        when(promos.findActiveByCodeFor("GONE", "org-a")).thenReturn(Optional.empty());
        callerIs("CUSTOMER", "org-a");

        aed.recordUsage("GONE", "u1", "ride-1", BigDecimal.ONE);
        aed.recordUsage("GONE", "u1", "ride-2", null);

        ArgumentCaptor<PromoCodeUsageEntity> usage = ArgumentCaptor.forClass(PromoCodeUsageEntity.class);
        verify(usages, times(2)).save(usage.capture());
        assertThat(usage.getAllValues()).extracting(PromoCodeUsageEntity::getDiscountAmountCurrency)
                .containsExactly("AED", null);
        verify(promos, never()).incrementUsedCount(any());
    }
}
