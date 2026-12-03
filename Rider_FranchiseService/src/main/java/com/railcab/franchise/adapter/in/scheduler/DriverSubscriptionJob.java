package com.railcab.franchise.adapter.in.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.railcab.franchise.application.DriverSubscriptionJobService;

/**
 * Renews driver subscriptions, credits the cashback due and sends the reminders, every few minutes. Safe on several instances: each
 * step claims its rows under a database lease ({@code for update skip locked}) and every Wallet call is idempotent. A failing step
 * does not stop the others.
 */
@Component
class DriverSubscriptionJob {

    private static final Logger log = LoggerFactory.getLogger(DriverSubscriptionJob.class);

    private final DriverSubscriptionJobService jobs;

    DriverSubscriptionJob(DriverSubscriptionJobService jobs) {
        this.jobs = jobs;
    }

    @Scheduled(fixedDelayString = "${franchise.driver-subscription.interval-ms:300000}",
            initialDelayString = "${franchise.driver-subscription.interval-ms:300000}")
    void run() {
        step("renewals", jobs::renewDue);
        step("cashback", jobs::creditDueCashback);
        step("reminders", jobs::remindDue);
    }

    private static void step(String name, java.util.function.IntSupplier work) {
        try {
            int done = work.getAsInt();
            if (done > 0) {
                log.info("franchise.driver-subscription.{} done={}", name, done);
            }
        } catch (RuntimeException e) {
            // the next run tries again; a claimed row is released when its lease runs out
            log.warn("franchise.driver-subscription.{}-failed reason={}", name, e.getMessage());
        }
    }
}
