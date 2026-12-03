package com.rider.dispatchservice.dispatch.service;

import com.railcab.configclient.city.GeoPoint;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.dispatchservice.client.PricingServiceClient;
import com.rider.dispatchservice.client.dto.PricingGeoZone;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The queue-enabled zones of an organization's city, read from Rider_PricingService (which owns the zones) and cached
 * for {@link DispatchConstants#GEO_ZONE_CACHE_TTL} per organization and city, so a dispatch round does not call Pricing
 * each time. A Pricing outage is answered with "not known" (empty), never with "no zones", and is not cached: the
 * caller then skips the queue ordering and the next round asks again. Bounded LRU cache; thread-safe.
 */
@Component
@Slf4j
public class QueueZoneDirectory {

    /** One cached answer. */
    private record Entry(List<QueueZone> zones, Instant fetchedAt) {
    }

    private final PricingServiceClient pricingServiceClient;
    private final Clock clock;
    private final Map<String, Entry> cache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Entry> eldest) {
            return size() > DispatchConstants.GEO_ZONE_CACHE_MAX_ENTRIES;
        }
    };

    public QueueZoneDirectory(PricingServiceClient pricingServiceClient, Clock clock) {
        this.pricingServiceClient = pricingServiceClient;
        this.clock = clock;
    }

    /**
     * Active, queue-enabled zones with a usable boundary.
     *
     * @param cityCode the ride's city, null for every zone of the organization
     * @param tenantId the ride's organization
     * @return the zones (possibly none), or empty when Pricing could not answer
     */
    public Optional<List<QueueZone>> queueZones(String cityCode, String tenantId) {
        String key = (tenantId == null ? "" : tenantId) + "|" + (cityCode == null ? "" : cityCode);
        Instant now = clock.instant();
        synchronized (cache) {
            Entry cached = cache.get(key);
            if (cached != null && cached.fetchedAt().plus(DispatchConstants.GEO_ZONE_CACHE_TTL).isAfter(now)) {
                return Optional.of(cached.zones());
            }
        }
        List<PricingGeoZone> zones;
        try {
            zones = pricingServiceClient.findGeoZones(cityCode, tenantId);
        } catch (DownstreamUnavailableException e) {
            log.warn("Geo zones unavailable from {} ({}); airport queue ordering skipped for city {}",
                    e.downstream(), e.reason(), cityCode);
            return Optional.empty();
        }
        List<QueueZone> queueZones = zones.stream()
                .filter(z -> z != null && Boolean.TRUE.equals(z.queueEnabled()) && !Boolean.FALSE.equals(z.active()))
                .map(QueueZoneDirectory::toQueueZone)
                .flatMap(Optional::stream)
                .toList();
        synchronized (cache) {
            cache.put(key, new Entry(queueZones, now));
        }
        return Optional.of(queueZones);
    }

    /** Drops every cached answer, so the next read asks Pricing again. */
    public void invalidateAll() {
        synchronized (cache) {
            cache.clear();
        }
    }

    /** The zone with its valid {@code [lat, lng]} points; empty when fewer than three are left. */
    private static Optional<QueueZone> toQueueZone(PricingGeoZone zone) {
        List<GeoPoint> polygon = new ArrayList<>();
        List<List<Double>> points = zone.polygonCoordinates() == null ? List.of() : zone.polygonCoordinates();
        for (List<Double> point : points) {
            if (point != null && point.size() >= 2 && point.get(0) != null && point.get(1) != null) {
                GeoPoint p = new GeoPoint(point.get(0), point.get(1));
                if (p.isValid()) {
                    polygon.add(p);
                }
            }
        }
        if (polygon.size() < DispatchConstants.MIN_ZONE_POLYGON_POINTS) {
            log.warn("Ignoring queue zone {}: its boundary has fewer than {} valid points", zone.id(),
                    DispatchConstants.MIN_ZONE_POLYGON_POINTS);
            return Optional.empty();
        }
        return Optional.of(new QueueZone(zone.id(), zone.name(), polygon));
    }
}
