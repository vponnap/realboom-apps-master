package com.rider.admin.surge.service;

import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.surge.SurgeConstants;
import com.rider.admin.surge.model.SurgeHistory;
import com.rider.admin.surge.model.SurgeOverride;
import com.rider.admin.surge.repository.SurgeRepository;
import com.rider.admin.surge.repository.ZoneSurgeStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Manual zone surges for the admin console. The surge is stored by Rider_PricingService on its geo zone (zoneId = Pricing
 * geo-zone id), where fares read it; each change is also written to this API's surge history. Pricing down = 503.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SurgeService {

    private final ZoneSurgeStore zoneSurgeStore;
    private final SurgeRepository surgeRepository;
    private final Clock clock;

    /** Zones with a manual surge that has not expired. */
    public List<SurgeOverride> getOverrides() {
        return zoneSurgeStore.findActive();
    }

    /** Sets the zone's manual surge in Pricing, then records it in the history. */
    public SurgeOverride setOverride(String zoneId, double multiplier, Instant expiresAt, AuthContext auth) {
        SurgeOverride saved = zoneSurgeStore.set(zoneId, multiplier, expiresAt, auth == null ? null : auth.getUserId());
        record(zoneId, multiplier);
        return saved;
    }

    /** Removes the zone's manual surge in Pricing, then records 1.0 in the history. */
    public void removeOverride(String zoneId) {
        zoneSurgeStore.clear(zoneId);
        record(zoneId, SurgeConstants.CLEARED_MULTIPLIER);
    }

    public List<SurgeHistory> getHistory(String zoneId) {
        return surgeRepository.findHistoryByZone(zoneId);
    }

    /**
     * Writes a history entry. The change is already live in Pricing, so a history write failure is logged and does
     * not turn the admin's successful change into an error.
     */
    private void record(String zoneId, double multiplier) {
        SurgeHistory history = new SurgeHistory();
        history.setZoneId(zoneId);
        history.setSurgeMultiplier(multiplier);
        history.setRecordedAt(clock.instant());
        try {
            surgeRepository.saveHistory(history);
        } catch (RuntimeException e) {
            log.warn("Surge history for zone {} could not be saved: {}", zoneId, e.getClass().getSimpleName());
        }
    }
}
