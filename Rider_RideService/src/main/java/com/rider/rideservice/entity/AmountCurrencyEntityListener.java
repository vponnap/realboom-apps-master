package com.rider.rideservice.entity;

import com.rider.rideservice.shared.DefaultCurrency;
import com.rider.rideservice.shared.Money;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import org.springframework.beans.factory.ObjectProvider;

/**
 * Makes every JPA write of a ride or trip-history row satisfy the V20 checks: before an insert or update each amount gets its
 * currency (the one the row is already recorded in, else the configured default) and an amount that is not set loses it.
 * Fares, fees and charges are set in many places of the ride flow, so the currency is recorded here once rather than next to
 * every setter. Hibernate builds this listener through Spring, so the configured {@link DefaultCurrency} is injected; without
 * one (a slice test that does not load it) {@link Money#DEFAULT_CURRENCY} is used.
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
            case RideRequestEntity ride -> ride.recordAmountsIn(fallback);
            case TripHistoryEntity history -> history.recordAmountsIn(fallback);
            default -> { }
        }
    }

    private String fallback() {
        DefaultCurrency source = defaultCurrency.getIfAvailable();
        String code = source == null ? null : source.currency();
        return code == null ? Money.DEFAULT_CURRENCY : code;
    }
}
