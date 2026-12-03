package com.railcab.franchise.config;


import com.railcab.franchise.common.money.MoneyDefaults;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.resilient.ResilientCaller;

/** Wiring: the resilient callers for UAM, the wallet and NMS, the bounded mail executor, and the franchise settings. */
@Configuration
public class ResilienceConfig {

    @Bean
    public ResilientCaller uamResilientCaller(UamProperties properties) {
        return new ResilientCaller("uam-service", properties.resilience().toProfile());
    }

    @Bean
    public ResilientCaller walletResilientCaller(WalletProperties properties) {
        return new ResilientCaller("wallet-service", properties.resilience().toProfile());
    }

    @Bean
    public ResilientCaller nmsResilientCaller(NmsProperties properties) {
        return new ResilientCaller("nms-service", properties.resilience().toProfile());
    }

    /** Mails are sent off the request thread on a bounded pool; when it is full the mail is dropped (and logged), never the request. */
    @Bean
    public Executor franchiseNotificationExecutor(NmsProperties properties) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(properties.executor().coreSize());
        executor.setMaxPoolSize(properties.executor().maxSize());
        executor.setQueueCapacity(properties.executor().queueCapacity());
        executor.setThreadNamePrefix("franchise-mail-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.initialize();
        return executor;
    }

    /**
     * The franchise settings. Also publishes {@code franchise.currency} as the currency a legacy bare amount (a number without a
     * currency) is read in, and the currency of amounts this service keeps without one of their own (commission and referral
     * plans).
     */
    @Bean
    public FranchiseSettings franchiseSettings(FranchiseProperties properties) {
        FranchiseSettings settings = properties.toSettings();
        MoneyDefaults.useCurrency(settings.currency());
        return settings;
    }
}
