package com.rider.locationservice.location.live;

import com.rider.locationservice.location.repository.DriverLocationRepository;
import com.rider.locationservice.location.repository.StoredLocation;
import com.rider.locationservice.security.TenantAccess;
import com.rider.locationservice.shared.exception.LocationServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Admin read model of the drivers that are online right now. Redis is the only store and is
 * ephemeral, so the result is a snapshot, not an audit record. Every request is bounded: the page
 * size and the activity window are capped, so one call can never read the whole index.
 */
@Service
@RequiredArgsConstructor
public class LiveFleetService {

    private final ActiveDriverRepository activeDrivers;
    private final DriverLocationRepository locations;
    private final Clock clock;

    /**
     * @param page                zero-based page, null for the first
     * @param size                page size, null for the default
     * @param activeWithinSeconds activity window, null for the default
     * @throws LocationServiceException when a parameter is out of range
     */
    public LiveDriversPage findLive(Integer page, Integer size, Integer activeWithinSeconds) {
        int safePage = page == null ? 0 : page;
        int safeSize = size == null ? LiveFleetConstants.DEFAULT_PAGE_SIZE : size;
        int window = activeWithinSeconds == null ? LiveFleetConstants.DEFAULT_ACTIVE_WITHIN_SECONDS : activeWithinSeconds;
        if (safePage < 0) {
            throw new LocationServiceException(LiveFleetConstants.PARAM_PAGE + " must not be negative");
        }
        if (safeSize < 1 || safeSize > LiveFleetConstants.MAX_PAGE_SIZE) {
            throw new LocationServiceException(
                    LiveFleetConstants.PARAM_SIZE + " must be between 1 and " + LiveFleetConstants.MAX_PAGE_SIZE);
        }
        if (window < 1 || window > LiveFleetConstants.MAX_ACTIVE_WITHIN_SECONDS) {
            throw new LocationServiceException(LiveFleetConstants.PARAM_ACTIVE_WITHIN
                    + " must be between 1 and " + LiveFleetConstants.MAX_ACTIVE_WITHIN_SECONDS);
        }

        long now = clock.millis();
        long since = now - window * 1000L;
        long offset = (long) safePage * safeSize;

        TenantAccess.Scope scope = TenantAccess.scope();
        if (!scope.unrestricted()) {
            return findLiveInScope(scope, since, offset, safePage, safeSize, window, now);
        }

        long total = activeDrivers.countActiveSince(since);
        List<LiveDriver> items = new ArrayList<>();
        for (String driverId : activeDrivers.findActiveSince(since, offset, safeSize)) {
            Optional<StoredLocation> location = locations.findByDriverId(driverId);
            // A heartbeat without a stored position (expired hash) cannot be drawn; skip it.
            location.ifPresent(l -> items.add(new LiveDriver(driverId, l.latitude(), l.longitude(), l.timestampMs())));
        }
        return new LiveDriversPage(List.copyOf(items), safePage, safeSize, total, window, now);
    }

    /**
     * A caller limited to one organization: the index is not partitioned by organization, so the most recent
     * {@link LiveFleetConstants#MAX_TENANT_SCAN} active drivers are filtered by the organization stored with their
     * position and then paged. The total counts the visible drivers within that bound.
     */
    private LiveDriversPage findLiveInScope(TenantAccess.Scope scope, long since, long offset, int page, int size,
                                            int window, long now) {
        List<LiveDriver> visible = new ArrayList<>();
        for (String driverId : activeDrivers.findActiveSince(since, 0, LiveFleetConstants.MAX_TENANT_SCAN)) {
            locations.findByDriverId(driverId)
                    .filter(l -> scope.allows(l.tenantId()))
                    .ifPresent(l -> visible.add(new LiveDriver(driverId, l.latitude(), l.longitude(), l.timestampMs())));
        }
        int from = (int) Math.min(offset, visible.size());
        int to = Math.min(from + size, visible.size());
        return new LiveDriversPage(List.copyOf(visible.subList(from, to)), page, size, visible.size(), window, now);
    }
}
