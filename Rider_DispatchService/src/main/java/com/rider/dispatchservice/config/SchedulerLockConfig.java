package com.rider.dispatchservice.config;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.time.Clock;

/**
 * Backs {@code @SchedulerLock} with the {@code shedlock} table so only one service instance runs
 * a given scheduled job at a time (offer timeouts, dispatch retries, outbox drain). Same setup as
 * Rider_RideService. Also exposes the system {@link Clock} so time-dependent services can be tested
 * with a fixed clock.
 */
@Configuration
@EnableSchedulerLock(defaultLockAtMostFor = "PT1M")
public class SchedulerLockConfig {

    /** JDBC lease-lock provider using the database clock. */
    @Bean
    public LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(
                JdbcTemplateLockProvider.Configuration.builder()
                        .withJdbcTemplate(new JdbcTemplate(dataSource))
                        .usingDbTime()
                        .build());
    }

    /** System default-zone clock (matches the existing LocalDateTime.now() usage); replaced by a fixed clock in tests. */
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
