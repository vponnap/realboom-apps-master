package com.rider.workflowservice.callback;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/** A small background pool for the after-commit delivery of callbacks, so a slow owner never holds up a workflow action. */
@Configuration
public class CallbackConfig {

    @Bean(name = "callbackExecutor")
    public Executor callbackExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("wf-callback-");
        executor.initialize();
        return executor;
    }
}
