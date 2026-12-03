package com.rider.rideservice.operator;

import com.railcab.resilient.DownstreamUnavailableException;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;

/**
 * The organizations' models, reused for {@code modelCacheTtl} and, while UAM cannot answer, for up to {@code modelStaleTtl}, so
 * a short UAM outage does not stop bookings. Bounded: the cache starts over when it would grow past
 * {@code maxCachedOrganizations}. A model older than the stale limit is never used; the outage then reaches the caller.
 */
@Slf4j
class OperatingModelCache {

    private record Entry(String model, Instant fetchedAt) {
    }

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final RideOperatorProperties properties;
    private final Clock clock;

    OperatingModelCache(RideOperatorProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /** The organization's model, from the cache when fresh, else from {@code load} (stale on a UAM outage, within limits). */
    String modelOf(String tenantId, Supplier<String> load) {
        Instant now = clock.instant();
        Entry cached = entries.get(tenantId);
        if (cached != null && cached.fetchedAt().plus(properties.getModelCacheTtl()).isAfter(now)) {
            return cached.model();
        }
        try {
            String model = load.get();
            if (entries.size() >= properties.getMaxCachedOrganizations() && !entries.containsKey(tenantId)) {
                entries.clear();
            }
            entries.put(tenantId, new Entry(model, now));
            return model;
        } catch (DownstreamUnavailableException e) {
            if (cached != null && cached.fetchedAt().plus(properties.getModelStaleTtl()).isAfter(now)) {
                log.warn("Using the cached operating model of organization {} (UAM unavailable: {})", tenantId, e.reason());
                return cached.model();
            }
            throw e;
        }
    }
}
