package com.railcab.franchise.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.UamAccess;
import com.railcab.franchise.domain.setup.OperatingModels;
import com.railcab.resilient.DownstreamUnavailableException;

/**
 * Reads the organization's operating model through UAM's internal lookup (the one the set-up checklist uses) and keeps each
 * answer for {@link FranchiseConstants#OPERATING_MODEL_CACHE_SECONDS} seconds, so listing franchises does not ask UAM every time.
 * The cache is bounded ({@link FranchiseConstants#OPERATING_MODEL_CACHE_MAX_ENTRIES} organizations; it is emptied when full). A
 * UAM outage or refusal answers false and is not cached, so the next list asks again.
 */
@Service
public class DirectOrganizationService implements DirectOrganizationUseCase {

    private static final Logger log = LoggerFactory.getLogger(DirectOrganizationService.class);

    private record Cached(boolean direct, Instant expiresAt) {
    }

    private final UamAccess uam;
    private final Clock clock;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    public DirectOrganizationService(UamAccess uam, Clock clock) {
        this.uam = uam;
        this.clock = clock;
    }

    @Override
    public boolean directWithActiveFranchises(String tenantId, Collection<FranchiseView> franchises) {
        if (tenantId == null || tenantId.isBlank() || franchises == null || franchises.stream().noneMatch(FranchiseView::active)) {
            return false;
        }
        return organizationIsDirect(tenantId.trim());
    }

    @Override
    public boolean warnIfOpenedInDirectOrganization(String tenantId, FranchiseView created) {
        if (created == null || !directWithActiveFranchises(tenantId, java.util.List.of(created))) {
            return false;
        }
        log.warn("franchise.create.direct-organization tenant={} franchise={}: the organization runs DIRECT, so this franchise "
                + "receives no sales until its operating model is FRANCHISE or HYBRID", tenantId, created.code());
        return true;
    }

    private boolean organizationIsDirect(String tenant) {
        Instant now = clock.instant();
        Cached cached = cache.get(tenant);
        if (cached != null && now.isBefore(cached.expiresAt())) {
            return cached.direct();
        }
        boolean direct;
        try {
            direct = OperatingModels.DIRECT.equals(OperatingModels.normalize(uam.operatingModel(tenant)));
        } catch (DownstreamUnavailableException | FranchiseException e) {
            log.warn("franchise.direct-organization.model-unavailable tenant={} reason={}", tenant, e.getMessage());
            return false;
        }
        if (cache.size() >= FranchiseConstants.OPERATING_MODEL_CACHE_MAX_ENTRIES) {
            cache.clear();
        }
        cache.put(tenant, new Cached(direct, now.plusSeconds(FranchiseConstants.OPERATING_MODEL_CACHE_SECONDS)));
        return direct;
    }
}
