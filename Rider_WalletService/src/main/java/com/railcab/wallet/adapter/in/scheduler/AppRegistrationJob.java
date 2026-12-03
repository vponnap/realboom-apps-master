package com.railcab.wallet.adapter.in.scheduler;

import com.railcab.wallet.application.WalletAppRegistrar;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Registers UAM applications as wallet apps shortly after startup and then every few minutes. The lease is taken inside the
 * use case, so only one instance runs a round. Off with {@code railcab.wallet.jobs.enabled=false} (tests) or
 * {@code railcab.wallet.auto-register-apps.enabled=false}.
 */
@Component
@ConditionalOnProperty(prefix = "railcab.wallet.jobs", name = "enabled", havingValue = "true", matchIfMissing = true)
public class AppRegistrationJob {

    private static final Logger log = LoggerFactory.getLogger(AppRegistrationJob.class);

    private final WalletAppRegistrar registrar;

    public AppRegistrationJob(WalletAppRegistrar registrar) {
        this.registrar = registrar;
    }

    /** One registration round; the first runs after {@code initial-delay-ms}. */
    @Scheduled(initialDelayString = "${railcab.wallet.auto-register-apps.initial-delay-ms:30000}",
            fixedDelayString = "${railcab.wallet.auto-register-apps.interval-ms:300000}")
    public void registerApps() {
        try {
            registrar.runScheduled();
        } catch (RuntimeException e) {
            log.error("wallet.job.app-registration.failed reason={}", e.getClass().getSimpleName(), e);
        }
    }
}
