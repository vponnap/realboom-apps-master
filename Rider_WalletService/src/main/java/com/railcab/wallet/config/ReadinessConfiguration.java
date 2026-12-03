package com.railcab.wallet.config;

import com.railcab.wallet.application.port.WalletReadinessPort;
import com.railcab.wallet.application.readiness.ReadinessSettings;
import com.railcab.wallet.application.readiness.WalletReadinessService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** Wiring of the application-readiness use case: turns {@link ReadinessProperties} into {@link ReadinessSettings}. */
@Configuration
public class ReadinessConfiguration {

    /** @return the readiness limits the use case and its adapter need */
    @Bean
    public ReadinessSettings readinessSettings(ReadinessProperties properties) {
        return new ReadinessSettings(properties.timeBudget(), properties.maxConcurrency(), properties.queueCapacity());
    }

    /** @return the readiness use case (its worker pool is shut down when the context closes) */
    @Bean
    public WalletReadinessService walletReadinessService(WalletReadinessPort port, Clock clock,
                                                         ReadinessSettings settings) {
        return new WalletReadinessService(port, clock, settings);
    }
}
