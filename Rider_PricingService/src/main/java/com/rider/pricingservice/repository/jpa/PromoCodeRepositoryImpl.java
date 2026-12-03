package com.rider.pricingservice.repository.jpa;

import com.rider.pricingservice.domain.PromoCodeEntity;
import com.rider.pricingservice.repository.PromoCodeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** JPA/Postgres adapter for {@link PromoCodeRepository}. */
@Repository
@RequiredArgsConstructor
class PromoCodeRepositoryImpl implements PromoCodeRepository {

    private final JpaPromoCodeRepository jpaRepository;

    @Override
    public Optional<PromoCodeEntity> findActiveByCodeAndTenant(String code, String tenantId) {
        return tenantId == null
                ? jpaRepository.findFirstByCodeAndTenantIdIsNullAndIsActiveTrueOrderByIdAsc(code)
                : jpaRepository.findByCodeAndTenantIdAndIsActiveTrue(code, tenantId);
    }

    @Override
    public List<PromoCodeEntity> findByIsActiveTrueOrderByValidUntilAsc() {
        return jpaRepository.findByIsActiveTrueOrderByValidUntilAsc();
    }

    @Override
    public void incrementUsedCount(String promoId) {
        jpaRepository.incrementUsedCount(promoId);
    }
}
