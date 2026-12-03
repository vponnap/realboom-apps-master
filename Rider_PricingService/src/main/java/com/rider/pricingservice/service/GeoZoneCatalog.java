package com.rider.pricingservice.service;

import com.rider.pricingservice.domain.GeoZoneEntity;
import com.rider.pricingservice.repository.GeoZoneRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-organization cache of the active geo zones used by fare estimates (own zones plus shared ones), so a booking
 * screen's estimates do not read the zone table every time. Same lifetime and size settings as the fare-config cache
 * ({@code rider.pricing.fare-config-cache.*}); cleared at once on every zone write in this instance (again after the
 * write commits). The cached entities are shared between requests and must be treated as read-only.
 */
@Component
public class GeoZoneCatalog {

    /** Key used for callers with no organization (they get the shared zones). */
    private static final String SHARED_KEY = "";

    private record Entry(List<GeoZoneEntity> zones, long expiresAtMs) {
    }

    private final GeoZoneRepository repository;
    private final FareConfigCacheProperties properties;
    private final Clock clock;
    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    public GeoZoneCatalog(GeoZoneRepository repository, FareConfigCacheProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    /** Active zones of {@code cityCode} (plus zones with no city) for the organization; null city = every zone. */
    public List<GeoZoneEntity> activeZones(String tenantId, String cityCode) {
        return GeoZoneMatcher.forCity(activeZones(tenantId), cityCode);
    }

    /** Every active zone that applies to the organization (own and shared), highest priority first. */
    public List<GeoZoneEntity> activeZones(String tenantId) {
        if (!properties.isEnabled()) {
            return repository.findActiveForTenant(tenantId);
        }
        String key = tenantId == null ? SHARED_KEY : tenantId;
        long now = clock.millis();
        Entry entry = entries.get(key);
        if (entry != null && entry.expiresAtMs() > now) {
            return entry.zones();
        }
        List<GeoZoneEntity> loaded = List.copyOf(repository.findActiveForTenant(tenantId));
        if (entries.size() >= properties.getMaxEntries() && !entries.containsKey(key)) {
            entries.clear();
        }
        entries.put(key, new Entry(loaded, now + properties.getTtl().toMillis()));
        return loaded;
    }

    /** Clears every entry now and, inside a transaction, once more after it commits. */
    public void invalidateAfterCommit() {
        entries.clear();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    entries.clear();
                }
            });
        }
    }

    /** Number of organizations currently cached. */
    int size() {
        return entries.size();
    }
}
