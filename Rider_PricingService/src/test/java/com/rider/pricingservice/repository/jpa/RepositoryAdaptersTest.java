package com.rider.pricingservice.repository.jpa;

import com.rider.pricingservice.domain.FareConfigEntity;
import com.rider.pricingservice.domain.PromoCodeEntity;
import com.rider.pricingservice.domain.PromoCodeUsageEntity;
import com.rider.pricingservice.security.TenantAccess;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The adapters pick the right Spring Data query for the organization scope. */
class RepositoryAdaptersTest {

    @Test
    void promoLookupUsesTheSharedQueryForNullTenantAndTheOwnQueryOtherwise() {
        JpaPromoCodeRepository jpa = mock(JpaPromoCodeRepository.class);
        PromoCodeRepositoryImpl repo = new PromoCodeRepositoryImpl(jpa);
        PromoCodeEntity shared = new PromoCodeEntity();
        PromoCodeEntity own = new PromoCodeEntity();
        when(jpa.findFirstByCodeAndTenantIdIsNullAndIsActiveTrueOrderByIdAsc("C")).thenReturn(Optional.of(shared));
        when(jpa.findByCodeAndTenantIdAndIsActiveTrue("C", "org-a")).thenReturn(Optional.of(own));

        assertThat(repo.findActiveByCodeAndTenant("C", null)).containsSame(shared);
        assertThat(repo.findActiveByCodeAndTenant("C", "org-a")).containsSame(own);
    }

    @Test
    void promoListAndIncrementDelegate() {
        JpaPromoCodeRepository jpa = mock(JpaPromoCodeRepository.class);
        PromoCodeRepositoryImpl repo = new PromoCodeRepositoryImpl(jpa);
        List<PromoCodeEntity> list = List.of(new PromoCodeEntity());
        when(jpa.findByIsActiveTrueOrderByValidUntilAsc()).thenReturn(list);

        assertThat(repo.findByIsActiveTrueOrderByValidUntilAsc()).isSameAs(list);
        repo.incrementUsedCount("p1");
        verify(jpa).incrementUsedCount("p1");
    }

    @Test
    void usageCountFollowsTheScope() {
        JpaPromoCodeUsageRepository jpa = mock(JpaPromoCodeUsageRepository.class);
        PromoCodeUsageRepositoryImpl repo = new PromoCodeUsageRepositoryImpl(jpa);
        when(jpa.countByUserIdAndPromoCode("u", "C")).thenReturn(1L);
        when(jpa.countVisibleToTenant("u", "C", "org-a")).thenReturn(2L);
        when(jpa.countByUserIdAndPromoCodeAndTenantIdIsNull("u", "C")).thenReturn(3L);

        assertThat(repo.countByUserIdAndPromoCode("u", "C", new TenantAccess.Scope(true, null))).isEqualTo(1L);
        assertThat(repo.countByUserIdAndPromoCode("u", "C", new TenantAccess.Scope(false, "org-a"))).isEqualTo(2L);
        assertThat(repo.countByUserIdAndPromoCode("u", "C", new TenantAccess.Scope(false, null))).isEqualTo(3L);
    }

    @Test
    void usageSaveDelegates() {
        JpaPromoCodeUsageRepository jpa = mock(JpaPromoCodeUsageRepository.class);
        PromoCodeUsageEntity usage = new PromoCodeUsageEntity();
        when(jpa.save(usage)).thenReturn(usage);

        assertThat(new PromoCodeUsageRepositoryImpl(jpa).save(usage)).isSameAs(usage);
    }

    @Test
    void fareConfigAdapterDelegatesAndPicksTenantQuery() {
        JpaFareConfigRepository jpa = mock(JpaFareConfigRepository.class);
        FareConfigRepositoryImpl repo = new FareConfigRepositoryImpl(jpa);
        FareConfigEntity e = new FareConfigEntity();
        when(jpa.save(e)).thenReturn(e);
        when(jpa.findById("1")).thenReturn(Optional.of(e));
        when(jpa.findAll()).thenReturn(List.of(e));
        when(jpa.findAllByOrderByEffectiveFromDesc()).thenReturn(List.of(e));
        when(jpa.findFirstByActiveTrueAndTenantIdIsNullAndCityCodeIsNullOrderByEffectiveFromDesc()).thenReturn(Optional.of(e));
        when(jpa.findFirstByActiveTrueAndTenantIdAndCityCodeIsNullOrderByEffectiveFromDesc("org-a")).thenReturn(Optional.empty());

        assertThat(repo.save(e)).isSameAs(e);
        assertThat(repo.findById("1")).containsSame(e);
        assertThat(repo.findAll()).containsExactly(e);
        assertThat(repo.findAllByOrderByEffectiveFromDesc()).containsExactly(e);
        assertThat(repo.findActiveByTenant(null)).containsSame(e);
        assertThat(repo.findActiveByTenant("org-a")).isEmpty();
        // an organization without its own config falls back to the shared one (port default)
        assertThat(repo.findActiveFor("org-a")).containsSame(e);
        verify(jpa, never()).findFirstByActiveTrueAndTenantIdAndCityCodeIsNullOrderByEffectiveFromDesc("other");
    }
}
