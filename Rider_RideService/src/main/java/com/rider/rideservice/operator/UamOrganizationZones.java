package com.rider.rideservice.operator;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.OperatorLookupClient;
import com.rider.rideservice.time.OrganizationZones;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * {@link OrganizationZones} from UAM's internal operating-model answer (the call the operator lookup already makes), kept for
 * {@code rider.operator.model-cache-ttl}. Bounded like the model cache. Never throws: when UAM cannot answer the last known zone is
 * used, else none (the caller then uses the ride's wall-clock day).
 */
@Slf4j
@Component
public class UamOrganizationZones implements OrganizationZones {

    private record Entry(Optional<ZoneId> zone, Instant fetchedAt) {
    }

    private final OperatorLookupClient lookups;
    private final RideOperatorProperties properties;
    private final Clock clock;
    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public UamOrganizationZones(ObjectProvider<OperatorLookupClient> lookups, RideOperatorProperties properties, Clock clock) {
        this(lookups.getIfAvailable(), properties, clock);
    }

    UamOrganizationZones(OperatorLookupClient lookups, RideOperatorProperties properties, Clock clock) {
        this.lookups = lookups;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public Optional<ZoneId> zoneOf(String tenantId) {
        if (lookups == null || tenantId == null || tenantId.isBlank()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        Entry cached = entries.get(tenantId);
        if (cached != null && cached.fetchedAt().plus(properties.getModelCacheTtl()).isAfter(now)) {
            return cached.zone();
        }
        try {
            Optional<ZoneId> zone = lookups.organizationTimeZone(tenantId).flatMap(UamOrganizationZones::parse);
            if (entries.size() >= properties.getMaxCachedOrganizations() && !entries.containsKey(tenantId)) {
                entries.clear();
            }
            entries.put(tenantId, new Entry(zone, now));
            return zone;
        } catch (DownstreamUnavailableException e) {
            log.warn("Organization {} time zone unavailable (UAM: {}); {}", tenantId, e.reason(),
                    cached != null ? "using the last known one" : "using the ride's wall-clock day");
            return cached != null ? cached.zone() : Optional.empty();
        }
    }

    private static Optional<ZoneId> parse(String name) {
        try {
            return Optional.of(ZoneId.of(name.trim()));
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }
}
