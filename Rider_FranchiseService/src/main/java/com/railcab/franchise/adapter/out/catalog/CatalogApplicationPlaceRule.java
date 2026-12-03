package com.railcab.franchise.adapter.out.catalog;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import com.railcab.franchise.application.EventTypeCatalog;
import com.railcab.franchise.domain.ApplicationPlaceRule;

/**
 * {@link ApplicationPlaceRule} backed by the event type catalog (docs/FRANCHISE_PLAN.md, steps 2 and 5): an application is sold by
 * place when the shared catalog has an active, location-based event type for it. When the catalog has no row at all for the
 * application (not seeded yet) the fixed list {@link ConstantApplicationPlaceRule} answers, so Best Ride and Royal Food keep
 * needing a place.
 */
@Component
@Primary
public class CatalogApplicationPlaceRule implements ApplicationPlaceRule {

    private final EventTypeCatalog catalog;
    private final ApplicationPlaceRule fallback;

    public CatalogApplicationPlaceRule(EventTypeCatalog catalog, ConstantApplicationPlaceRule fallback) {
        this.catalog = catalog;
        this.fallback = fallback;
    }

    @Override
    public boolean isLocationBased(String applicationCode) {
        if (applicationCode == null || applicationCode.isBlank()) {
            return false;
        }
        return catalog.hasApplication(applicationCode) ? catalog.isLocationBased(applicationCode) : fallback.isLocationBased(applicationCode);
    }
}
