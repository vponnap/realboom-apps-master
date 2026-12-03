package com.railcab.configtest.support;

import java.time.Instant;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import com.railcab.config.lock.SchedulerLock;

/**
 * Test doubles for the clock, the Workflow service, the event bus and the scheduler lock. It lives in a package
 * OUTSIDE the scanned application package (com.railcab.config) on purpose and is imported explicitly by the tests
 * that want it, so it can never leak into another test's context through component scanning. Each double is the
 * only @Primary bean of its type: the production bean stays in the context but loses to it.
 */
@TestConfiguration
public class TestSupportConfiguration {

    /** Start of simulated time. */
    public static final Instant START = Instant.parse("2026-10-06T10:00:00Z");

    @Bean
    @Primary
    public MutableClock mutableClock() {
        return new MutableClock(START);
    }

    @Bean
    @Primary
    public FakeChangeRequestGateway fakeChangeRequestGateway() {
        return new FakeChangeRequestGateway();
    }

    @Bean
    @Primary
    public RecordingEventPublisher recordingEventPublisher() {
        return new RecordingEventPublisher();
    }

    /** H2 cannot run the PostgreSQL lease SQL, so tests always win the lease. */
    @Bean
    @Primary
    public SchedulerLock alwaysAcquiredLock() {
        return new SchedulerLock() {
            @Override
            public boolean tryAcquire(String name, long ttlMillis) {
                return true;
            }

            @Override
            public void release(String name) {
            }
        };
    }
}
