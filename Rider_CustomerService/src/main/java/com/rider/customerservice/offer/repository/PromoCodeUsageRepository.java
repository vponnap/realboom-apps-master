package com.rider.customerservice.offer.repository;

import java.util.Collection;
import java.util.Map;

/**
 * Database-agnostic persistence port for promo code usage. Implementations (e.g.
 * {@code jpa.PromoCodeUsageRepositoryImpl}) own the storage-specific details, so callers
 * can swap the backing store without touching the service layer.
 */
public interface PromoCodeUsageRepository {

    /**
     * Redemptions of {@code promoCode} by {@code userId} within the caller's organization (strictly per organization:
     * another organization's redemptions never count; rows stored before organizations count for everyone).
     */
    long countByUserIdAndPromoCode(String userId, String promoCode);

    /**
     * Same count as {@link #countByUserIdAndPromoCode} for several promo codes in one grouped query, with the same
     * organization rule.
     *
     * @return redemptions by promo code; a code the user never redeemed is absent (count zero)
     */
    Map<String, Long> countByUserIdPerPromoCode(String userId, Collection<String> promoCodes);
}
