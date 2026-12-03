package com.rider.pricingservice.domain;

import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import org.springframework.beans.factory.ObjectProvider;

/**
 * Makes every write of a priced row satisfy the V8 checks: before an insert or update each amount gets its currency (the
 * one the row already has, else the configured default) and an amount that is not set loses it. The services record the
 * currency themselves; this also covers any other write path (a repository save from a job, a fixture or a later feature).
 * Hibernate builds it through Spring, so the configured {@link DefaultCurrency} is injected; without one (a slice test that
 * does not load it) {@link PricingConstants#DEFAULT_CURRENCY} is used.
 */
public class AmountCurrencyEntityListener {

    private final ObjectProvider<DefaultCurrency> defaultCurrency;

    /** @param defaultCurrency the deployment's configured currency, when it is loaded */
    public AmountCurrencyEntityListener(ObjectProvider<DefaultCurrency> defaultCurrency) {
        this.defaultCurrency = defaultCurrency;
    }

    /** Records the currency of each amount of {@code entity} before it is written. */
    @PrePersist
    @PreUpdate
    public void recordCurrencies(Object entity) {
        String fallback = fallback();
        switch (entity) {
            case GeoZoneEntity zone -> zone.recordAmountsIn(fallback);
            case FareConfigEntity config -> config.recordAmountsIn(fallback);
            case PromoCodeEntity promo -> promo.recordAmountsIn(fallback);
            case PromoCodeUsageEntity usage -> usage.recordAmountsIn(fallback);
            default -> { }
        }
    }

    private String fallback() {
        DefaultCurrency source = defaultCurrency.getIfAvailable();
        String code = source == null ? null : source.currency();
        return code == null ? PricingConstants.DEFAULT_CURRENCY : code;
    }
}
