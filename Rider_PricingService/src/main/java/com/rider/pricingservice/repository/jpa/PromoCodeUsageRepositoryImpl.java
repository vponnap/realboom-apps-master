package com.rider.pricingservice.repository.jpa;

import com.rider.pricingservice.domain.PromoCodeUsageEntity;
import com.rider.pricingservice.repository.PromoCodeUsageRepository;
import com.rider.pricingservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/** JPA/Postgres adapter for {@link PromoCodeUsageRepository}. */
@Repository
@RequiredArgsConstructor
class PromoCodeUsageRepositoryImpl implements PromoCodeUsageRepository {

    private final JpaPromoCodeUsageRepository jpaRepository;

    @Override
    public PromoCodeUsageEntity save(PromoCodeUsageEntity usage) {
        return jpaRepository.save(usage);
    }

    @Override
    public long countByUserIdAndPromoCode(String userId, String promoCode, TenantAccess.Scope scope) {
        if (scope.unrestricted()) {
            return jpaRepository.countByUserIdAndPromoCode(userId, promoCode);
        }
        return scope.hasTenant()
                ? jpaRepository.countVisibleToTenant(userId, promoCode, scope.tenantId())
                : jpaRepository.countByUserIdAndPromoCodeAndTenantIdIsNull(userId, promoCode);
    }
}
