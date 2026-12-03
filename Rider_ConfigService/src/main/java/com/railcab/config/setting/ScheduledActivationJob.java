package com.railcab.config.setting;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Timer for {@link ScheduledActivationService}; switch off with {@code railcab.config.scheduling.activation-enabled=false}. */
@Component
@ConditionalOnProperty(name = "railcab.config.scheduling.activation-enabled", havingValue = "true", matchIfMissing = true)
public class ScheduledActivationJob {

    private final ScheduledActivationService activation;

    public ScheduledActivationJob(ScheduledActivationService activation) {
        this.activation = activation;
    }

    @Scheduled(initialDelayString = "${railcab.config.scheduling.activation-interval-ms:15000}",
            fixedDelayString = "${railcab.config.scheduling.activation-interval-ms:15000}")
    public void run() {
        activation.activateDue();
    }
}
