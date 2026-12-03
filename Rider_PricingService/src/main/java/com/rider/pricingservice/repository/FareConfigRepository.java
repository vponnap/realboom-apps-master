package com.rider.pricingservice.repository;

import com.rider.pricingservice.domain.FareConfigEntity;

import java.util.List;
import java.util.Optional;

/**
 * Persistence port for the {@code fare_configs} table — database-agnostic by design.
 * Implementations (e.g. {@code jpa.FareConfigRepositoryImpl}) own the storage-specific
 * details, so callers can swap the backing store without touching the service layer.
 */
public interface FareConfigRepository {

    FareConfigEntity save(FareConfigEntity fareConfig);

    Optional<FareConfigEntity> findById(String id);

    List<FareConfigEntity> findAll();

    /**
     * The newest active default card (no city) owned by exactly this organization; a null tenantId means the shared
     * cards.
     */
    Optional<FareConfigEntity> findActiveByTenant(String tenantId);

    /**
     * The newest active card of exactly this organization (null = shared) and city (upper case; null = the default
     * card).
     */
    Optional<FareConfigEntity> findActiveByTenantAndCity(String tenantId, String cityCode);

    /**
     * The card that prices a fare in {@code cityCode} for an organization: its own city card, else its own default
     * card, else the shared city card, else the shared default card (never another organization's). A null city is
     * {@link #findActiveFor(String)}.
     */
    default Optional<FareConfigEntity> findActiveFor(String tenantId, String cityCode) {
        if (cityCode == null) {
            return findActiveFor(tenantId);
        }
        if (tenantId != null) {
            Optional<FareConfigEntity> ownCity = findActiveByTenantAndCity(tenantId, cityCode);
            if (ownCity.isPresent()) {
                return ownCity;
            }
            Optional<FareConfigEntity> ownDefault = findActiveByTenant(tenantId);
            if (ownDefault.isPresent()) {
                return ownDefault;
            }
        }
        Optional<FareConfigEntity> sharedCity = findActiveByTenantAndCity(null, cityCode);
        return sharedCity.isPresent() ? sharedCity : findActiveByTenant(null);
    }

    /**
     * The active default card for an organization: its own when it has one, otherwise the shared one (never another
     * organization's).
     */
    default Optional<FareConfigEntity> findActiveFor(String tenantId) {
        if (tenantId != null) {
            Optional<FareConfigEntity> own = findActiveByTenant(tenantId);
            if (own.isPresent()) {
                return own;
            }
        }
        return findActiveByTenant(null);
    }

    List<FareConfigEntity> findAllByOrderByEffectiveFromDesc();
}
