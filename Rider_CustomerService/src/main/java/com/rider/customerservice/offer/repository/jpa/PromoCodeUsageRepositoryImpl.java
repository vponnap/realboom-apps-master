package com.rider.customerservice.offer.repository.jpa;

import com.rider.customerservice.offer.repository.PromoCodeUsageRepository;
import com.rider.customerservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** JPA/Postgres adapter for {@link PromoCodeUsageRepository}. */
@Repository
@RequiredArgsConstructor
class PromoCodeUsageRepositoryImpl implements PromoCodeUsageRepository {

    private final JpaPromoCodeUsageRepository jpaRepository;

    @Override
    public long countByUserIdAndPromoCode(String userId, String promoCode) {
        TenantAccess.Scope scope = TenantAccess.scope();
        return jpaRepository.countByUserIdAndPromoCode(userId, promoCode, scope.unrestricted(), scope.tenantId());
    }

    @Override
    public Map<String, Long> countByUserIdPerPromoCode(String userId, Collection<String> promoCodes) {
        Map<String, Long> counts = new HashMap<>();
        if (promoCodes.isEmpty()) {
            return counts;
        }
        TenantAccess.Scope scope = TenantAccess.scope();
        for (Object[] row : jpaRepository.countByUserIdPerPromoCode(userId, promoCodes, scope.unrestricted(),
                scope.tenantId())) {
            counts.put((String) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }
}
