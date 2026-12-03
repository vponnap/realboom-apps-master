package com.railcab.franchise.application;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.UamAccess;

/**
 * Gives every application the two fixed franchise roles (owner and agent) shortly after it is created in UAM, so an administrator
 * can see and grant them in Access management before the first franchise takes the application. On a schedule it asks UAM for the
 * active applications and ensures the roles of each one it has not done yet in this run. Only this service calls UAM here, never
 * the other way round, so there is no call cycle; a new application gets its roles within one interval.
 *
 * <p>Ensuring is idempotent and additive in UAM (it creates a missing role and adds missing privileges, never removing one), so
 * several instances may run it at once without a lock. A UAM that is down never fails anything: the failure is logged and counted
 * in {@code franchise_role_reconcile_failures_total} and the next run tries again. The roles are still also made on demand when a
 * franchise, an application or an agent is added, and repaired for applications in use at start-up ({@link FranchiseRoleRepair}).
 * An application already done in this run is not asked about again until the service restarts; a role someone deleted in UAM is
 * therefore brought back by the next start, or by the next franchise action for that application.
 */
@Component
@ConditionalOnProperty(name = "franchise.role-reconcile.enabled", havingValue = "true", matchIfMissing = true)
public class FranchiseRoleReconciler {
    private static final Logger log = LoggerFactory.getLogger(FranchiseRoleReconciler.class);

    private final UamAccess uam;
    private final FranchiseRoleProvisioner provisioner;
    private final MeterRegistry metrics;
    /** Applications whose roles were ensured successfully since this instance started; bounded by the number of applications. */
    private final Set<String> ensured = ConcurrentHashMap.newKeySet();

    public FranchiseRoleReconciler(UamAccess uam, FranchiseSettings settings, MeterRegistry metrics) {
        this.uam = uam;
        this.provisioner = new FranchiseRoleProvisioner(uam, settings);
        this.metrics = metrics;
    }

    /** One run per interval; a run is never started while the previous one is still going (fixed delay, not fixed rate). */
    @Scheduled(fixedDelayString = "${franchise.role-reconcile.interval-ms:300000}",
            initialDelayString = "${franchise.role-reconcile.initial-delay-ms:60000}")
    public void run() {
        reconcileOnce();
    }

    /**
     * Ensures the roles of every active application not yet done, one at a time so one failure leaves the others made.
     *
     * @return how many applications got their roles in this run
     */
    public int reconcileOnce() {
        List<String> applications;
        try {
            applications = uam.applicationCodes();
        } catch (RuntimeException e) {
            failed("*", e);
            return 0;
        }
        int made = 0;
        for (String application : applications) {
            if (ensured.contains(application)) {
                continue;
            }
            try {
                provisioner.ensure(application);
                ensured.add(application);
                made++;
            } catch (RuntimeException e) {
                failed(application, e);
            }
        }
        if (made > 0) {
            log.info("Franchise roles made for {} new application(s) of {} active", made, applications.size());
        }
        return made;
    }

    private void failed(String application, RuntimeException cause) {
        metrics.counter(FranchiseConstants.ROLE_RECONCILE_FAILURE_METRIC).increment();
        log.warn("Could not make the franchise roles of application {}; will retry at the next run: {}", application, cause.getMessage());
    }
}
