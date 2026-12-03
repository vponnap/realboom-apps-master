package com.rider.rideservice.config;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import javax.sql.DataSource;

/**
 * Enables {@code @Scheduled} and backs {@code @SchedulerLock} (used by
 * {@link com.rider.rideservice.service.SosEscalationScheduler},
 * {@link com.rider.rideservice.service.StaleSearchScheduler},
 * {@link com.rider.rideservice.service.ScheduledRideService} and
 * {@link com.rider.rideservice.events.DurableEventOutbox}) with
 * a JDBC-based lock provider, so only one service instance runs a given scheduled job at a time
 * across a multi-instance deployment.
 */
@Configuration
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT1M")
public class ShedLockConfig {

    @Bean
    public LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(
                JdbcTemplateLockProvider.Configuration.builder()
                        .withJdbcTemplate(new org.springframework.jdbc.core.JdbcTemplate(dataSource))
                        .usingDbTime()
                        .build());
    }
}
