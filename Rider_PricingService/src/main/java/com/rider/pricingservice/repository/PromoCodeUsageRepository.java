package com.rider.pricingservice.repository;

import com.rider.pricingservice.domain.PromoCodeUsageEntity;
import com.rider.pricingservice.security.TenantAccess;

/**
 * Persistence port for the {@code promo_code_usages} table — database-agnostic by design.
 * Implementations (e.g. {@code jpa.PromoCodeUsageRepositoryImpl}) own the storage-specific
 * details, so callers can swap the backing store without touching the service layer.
 */
public interface PromoCodeUsageRepository {

    PromoCodeUsageEntity save(PromoCodeUsageEntity usage);

    /**
     * Redemptions of {@code promoCode} by the user that the scope may see: everything when unrestricted, otherwise the
     * scope's organization plus legacy rows without one (a scope with no organization sees only the legacy rows).
     */
    long countByUserIdAndPromoCode(String userId, String promoCode, TenantAccess.Scope scope);
}
