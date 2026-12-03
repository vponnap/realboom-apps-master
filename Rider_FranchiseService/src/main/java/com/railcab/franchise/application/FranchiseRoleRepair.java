package com.railcab.franchise.application;

import java.util.List;

import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.UamAccess;

/**
 * Repairs the fixed franchise roles that already exist: an older release created them with no privileges, so owners and agents
 * could open no franchise screen. After start-up it asks UAM to ensure the owner and agent role of every application used by an
 * active franchise of any organization (the roles are platform-wide, so organizations do not matter here). UAM adds missing
 * privileges and never removes any, which makes the repair idempotent and safe when several instances start together, so no
 * lock is needed. A UAM that is down never blocks start-up: the failure is logged and counted, and the next start (or the next
 * franchise, application or agent added, which ensure the roles too) tries again.
 */
@Component
@ConditionalOnProperty(name = "franchise.role-repair.enabled", havingValue = "true", matchIfMissing = true)
public class FranchiseRoleRepair {
    private static final Logger log = LoggerFactory.getLogger(FranchiseRoleRepair.class);

    private final FranchiseStore franchises;
    private final FranchiseRoleProvisioner provisioner;
    private final MeterRegistry metrics;

    public FranchiseRoleRepair(FranchiseStore franchises, UamAccess uam, FranchiseSettings settings, MeterRegistry metrics) {
        this.franchises = franchises;
        this.provisioner = new FranchiseRoleProvisioner(uam, settings);
        this.metrics = metrics;
    }

    /** Starts the repair in the background once the service is up; start-up never waits for UAM. */
    @EventListener(ApplicationReadyEvent.class)
    public void repairInBackground() {
        Thread.ofVirtual().name("franchise-role-repair").start(this::repairAll);
    }

    /**
     * Ensures the roles of every application in use, one application at a time so one failure leaves the others repaired.
     *
     * @return how many applications were repaired successfully
     */
    public int repairAll() {
        List<String> applications;
        try {
            applications = franchises.applicationCodesInUse();
        } catch (RuntimeException e) {
            failed("*", e);
            return 0;
        }
        int repaired = 0;
        for (String application : applications) {
            try {
                provisioner.ensure(application);
                repaired++;
            } catch (RuntimeException e) {
                failed(application, e);
            }
        }
        log.info("Franchise roles checked for {} of {} application(s)", repaired, applications.size());
        return repaired;
    }

    private void failed(String application, RuntimeException cause) {
        metrics.counter(FranchiseConstants.ROLE_REPAIR_FAILURE_METRIC).increment();
        log.warn("Could not repair the franchise roles of application {}; will retry at the next start: {}", application, cause.getMessage());
    }
}
