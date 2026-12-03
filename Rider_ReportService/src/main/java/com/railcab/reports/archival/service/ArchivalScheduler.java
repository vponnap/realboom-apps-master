package com.railcab.reports.archival.service;

import com.railcab.reports.constants.ReportsConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// Archival is optional (archival.enabled, off by default) -- don't even register the scheduled
// job when it's off, matching Hot/ArchiveMongoConfig's gate.
@Component
@ConditionalOnProperty(prefix = "archival", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class ArchivalScheduler {

    private final MongoArchivalService mongoArchivalService;
    private final com.railcab.reports.tenant.TenantSweeper tenantSweeper;

    // Single scheduler entrypoint:
    // 1) HOT -> WARM movement
    // 2) WARM -> COLD movement
    // Runs in configured business timezone for predictable operations.
    @Scheduled(cron = "${archival.cron}", zone = ReportsConstants.ZONE_ASIA_KOLKATA)
    public void executeArchival() {
        try {
            // Organization-owned collections are archived organization by organization (the hot/archive templates are
            // narrowed to the bound organization); a run for each also covers the shared product-data collections.
            tenantSweeper.forEachTenant(tenantId -> mongoArchivalService.runArchivalNow());
        } catch (Exception ex) {
            log.error("Archival scheduler failed", ex);
        }
    }
}
