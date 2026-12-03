package com.rider.pricingservice.service;

import com.rider.pricingservice.domain.FareConfigEntity;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Per-organization and per-city cache of the active fare configuration used by fare estimates, so an estimate (one per vehicle
 * type, several per booking screen) does not read the configuration from the database every time. Entries live for
 * {@code rider.pricing.fare-config-cache.ttl} (default 30 s) and the whole cache is cleared on every configuration
 * write in this instance (again after the write commits). Other instances pick a change up within the lifetime.
 *
 * <p>Holds only the configuration (rates and surge settings). Promo codes and their usage are never cached here.
 * The cached entities are shared between requests and must be treated as read-only.
 */
@Component
public class FareConfigCache {

    /** Key part used for callers with no organization (they get the shared configuration) and for no city. */
    private static final String NONE = "";
    /** Separates the organization and the city in a key. */
    private static final String KEY_SEPARATOR = "|";

    private record Entry(Optional<FareConfigEntity> config, long expiresAtMs) {
    }

    private final FareConfigCacheProperties properties;
    private final Clock clock;
    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    public FareConfigCache(FareConfigCacheProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * The organization's active configuration, from the cache when it holds a live entry, otherwise from
     * {@code loader} (whose answer, including "none", is then cached). A loader failure propagates and is not cached.
     */
    public Optional<FareConfigEntity> get(String tenantId, Supplier<Optional<FareConfigEntity>> loader) {
        return get(tenantId, null, loader);
    }

    /**
     * The card that prices fares in {@code cityCode} (null = no city) for the organization, from the cache when it holds
     * a live entry for that organization and city, otherwise from {@code loader}. One organization's or one city's
     * entry is never served for another.
     */
    public Optional<FareConfigEntity> get(String tenantId, String cityCode,
                                          Supplier<Optional<FareConfigEntity>> loader) {
        if (!properties.isEnabled()) {
            return loader.get();
        }
        String key = (tenantId == null ? NONE : tenantId) + KEY_SEPARATOR + (cityCode == null ? NONE : cityCode);
        long now = clock.millis();
        Entry entry = entries.get(key);
        if (entry != null && entry.expiresAtMs() > now) {
            return entry.config();
        }
        Optional<FareConfigEntity> loaded = loader.get();
        if (entries.size() >= properties.getMaxEntries() && !entries.containsKey(key)) {
            entries.clear();
        }
        entries.put(key, new Entry(loaded, now + properties.getTtl().toMillis()));
        return loaded;
    }

    /** Clears every entry now. */
    public void invalidateAll() {
        entries.clear();
    }

    /**
     * Clears every entry now and, inside a transaction, once more after it commits, so an estimate running during
     * the write cannot keep the old configuration cached for a full lifetime.
     */
    public void invalidateAfterCommit() {
        invalidateAll();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    invalidateAll();
                }
            });
        }
    }

    /** Number of (organization, city) entries currently cached. */
    int size() {
        return entries.size();
    }
}
