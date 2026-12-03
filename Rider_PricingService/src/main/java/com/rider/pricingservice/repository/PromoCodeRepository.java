package com.rider.pricingservice.repository;

import com.rider.pricingservice.domain.PromoCodeEntity;

import java.util.List;
import java.util.Optional;

/**
 * Persistence port for the {@code promo_codes} table — database-agnostic by design.
 * Implementations (e.g. {@code jpa.PromoCodeRepositoryImpl}) own the storage-specific
 * details, so callers can swap the backing store without touching the service layer.
 */
public interface PromoCodeRepository {

    /** The active promo with this code owned by exactly this organization; a null tenantId means the shared promos. */
    Optional<PromoCodeEntity> findActiveByCodeAndTenant(String code, String tenantId);

    /** The active promo for an organization: its own row for the code first, otherwise the shared one (never another organization's). */
    default Optional<PromoCodeEntity> findActiveByCodeFor(String code, String tenantId) {
        if (tenantId != null) {
            Optional<PromoCodeEntity> own = findActiveByCodeAndTenant(code, tenantId);
            if (own.isPresent()) {
                return own;
            }
        }
        return findActiveByCodeAndTenant(code, null);
    }

    List<PromoCodeEntity> findByIsActiveTrueOrderByValidUntilAsc();

    // Atomic increment of one promo row (by id, so a shared and an organization row with the same code never mix).
    void incrementUsedCount(String promoId);
}
