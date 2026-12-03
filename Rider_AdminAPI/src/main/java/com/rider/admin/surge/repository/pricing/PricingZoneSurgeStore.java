package com.rider.admin.surge.repository.pricing;

import com.rider.admin.integration.pricing.PricingServiceClient;
import com.rider.admin.integration.pricing.PricingZoneSurge;
import com.rider.admin.surge.model.SurgeOverride;
import com.rider.admin.surge.repository.ZoneSurgeStore;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * {@link ZoneSurgeStore} backed by Rider_PricingService, which owns the manual zone surge on its geo zones and applies
 * it to fares. Maps Pricing's shape to the {@link SurgeOverride} the admin console already reads.
 */
@Repository
public class PricingZoneSurgeStore implements ZoneSurgeStore {

    private final PricingServiceClient pricing;

    public PricingZoneSurgeStore(PricingServiceClient pricing) {
        this.pricing = pricing;
    }

    @Override
    public List<SurgeOverride> findActive() {
        return pricing.listZoneSurges().stream().map(PricingZoneSurgeStore::toOverride).toList();
    }

    @Override
    public SurgeOverride set(String zoneId, double multiplier, Instant expiresAt, String setBy) {
        PricingZoneSurge saved = pricing.setZoneSurge(zoneId, BigDecimal.valueOf(multiplier), expiresAt, setBy);
        if (saved == null) {
            // Pricing answered 200 without a body: report what was asked for.
            return toOverride(new PricingZoneSurge(zoneId, null, null, BigDecimal.valueOf(multiplier), expiresAt,
                    setBy, true));
        }
        return toOverride(saved);
    }

    @Override
    public void clear(String zoneId) {
        pricing.clearZoneSurge(zoneId);
    }

    private static SurgeOverride toOverride(PricingZoneSurge surge) {
        SurgeOverride override = new SurgeOverride();
        override.setId(surge.zoneId());
        override.setZoneId(surge.zoneId());
        override.setMultiplier(surge.multiplier() == null ? 0.0 : surge.multiplier().doubleValue());
        override.setExpiresAt(surge.expiresAt());
        override.setActive(surge.active());
        override.setSetBy(surge.setBy());
        override.setZoneName(surge.zoneName());
        override.setCityCode(surge.cityCode());
        return override;
    }
}
