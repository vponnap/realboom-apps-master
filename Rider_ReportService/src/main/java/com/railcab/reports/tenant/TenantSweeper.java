package com.railcab.reports.tenant;

import java.util.function.Consumer;

import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * Runs a piece of background work once per organization, each run bound to that organization. A failure in one
 * organization is logged and does not stop the sweep of the others.
 */
@Slf4j
@Component
public class TenantSweeper {

    private final TenantDirectory tenantDirectory;

    public TenantSweeper(TenantDirectory tenantDirectory) {
        this.tenantDirectory = tenantDirectory;
    }

    /** Calls {@code work} with each organization id while that organization is bound to the thread. */
    public void forEachTenant(Consumer<String> work) {
        for (String tenantId : tenantDirectory.listTenantIds()) {
            try {
                TenantContext.runAs(tenantId, () -> work.accept(tenantId));
            } catch (RuntimeException e) {
                log.error("Background work failed for organization {}", tenantId, e);
            }
        }
    }
}
