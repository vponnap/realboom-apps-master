package com.matrimonial.api.service.identity;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Runs {@link UserTenantBackfill} once at start-up (switch off with {@code app.tenancy.backfill-on-startup=false}). Never stops the app from starting. */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserTenantBackfillRunner implements ApplicationRunner {

    private final UserTenantBackfill backfill;

    @Value("${app.tenancy.backfill-on-startup:true}")
    private boolean enabled;

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }
        try {
            backfill.run();
        } catch (RuntimeException e) {
            log.warn("Could not record the organization of existing members now ({}); it is retried at the next start", e.getClass().getSimpleName());
        }
    }
}
