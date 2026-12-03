package com.rider.pricingservice.service;

import com.rider.pricingservice.domain.FareConfigEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Per-organization lifetime, eviction on writes (also after commit), bound, failures not cached, switch-off. */
class FareConfigCacheTest {

    /** A clock the test moves by hand. */
    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-11-02T10:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private MutableClock clock;
    private FareConfigCacheProperties properties;
    private FareConfigCache cache;
    private AtomicInteger loads;

    @BeforeEach
    void setUp() {
        clock = new MutableClock();
        properties = new FareConfigCacheProperties();
        cache = new FareConfigCache(properties, clock);
        loads = new AtomicInteger();
    }

    private Supplier<Optional<FareConfigEntity>> loader(String id) {
        return () -> {
            loads.incrementAndGet();
            FareConfigEntity e = new FareConfigEntity();
            e.setId(id);
            return Optional.of(e);
        };
    }

    @Test
    void defaultLifetimeIsWithinThirtyToSixtySeconds() {
        assertThat(properties.getTtl()).isBetween(Duration.ofSeconds(30), Duration.ofSeconds(60));
    }

    @Test
    void reusesTheConfigWithinTheLifetimeAndReloadsAfter() {
        assertThat(cache.get("org-a", loader("v1")).orElseThrow().getId()).isEqualTo("v1");
        clock.advance(Duration.ofSeconds(29));
        assertThat(cache.get("org-a", loader("v2")).orElseThrow().getId()).isEqualTo("v1");
        clock.advance(Duration.ofSeconds(1));
        assertThat(cache.get("org-a", loader("v2")).orElseThrow().getId()).isEqualTo("v2");
        assertThat(loads).hasValue(2);
    }

    @Test
    void organizationsAreCachedSeparately() {
        cache.get("org-a", loader("a"));
        cache.get("org-b", loader("b"));
        cache.get(null, loader("shared"));

        assertThat(cache.get("org-a", loader("x")).orElseThrow().getId()).isEqualTo("a");
        assertThat(cache.get("org-b", loader("x")).orElseThrow().getId()).isEqualTo("b");
        assertThat(cache.get(null, loader("x")).orElseThrow().getId()).isEqualTo("shared");
        assertThat(loads).hasValue(3);
    }

    @Test
    void noActiveConfigIsCachedToo() {
        cache.get("org-a", () -> {
            loads.incrementAndGet();
            return Optional.empty();
        });

        assertThat(cache.get("org-a", loader("x"))).isEmpty();
        assertThat(loads).hasValue(1);
    }

    @Test
    void aFailedLoadIsNotCached() {
        assertThatThrownBy(() -> cache.get("org-a", () -> {
            throw new IllegalStateException("db down");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(cache.get("org-a", loader("v1")).orElseThrow().getId()).isEqualTo("v1");
    }

    @Test
    void invalidateAfterCommitClearsNowAndAgainAfterCommit() {
        cache.get("org-a", loader("v1"));
        TransactionSynchronizationManager.initSynchronization();
        try {
            cache.invalidateAfterCommit();
            assertThat(cache.size()).isZero();

            // An estimate during the write re-caches the old value; the commit clears it again.
            cache.get("org-a", loader("old"));
            for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCommit();
            }
            assertThat(cache.size()).isZero();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void invalidateOutsideATransactionClearsImmediately() {
        cache.get("org-a", loader("v1"));

        cache.invalidateAfterCommit();

        assertThat(cache.get("org-a", loader("v2")).orElseThrow().getId()).isEqualTo("v2");
    }

    @Test
    void fullCacheIsClearedBeforeAddingANewOrganization() {
        properties.setMaxEntries(2);
        cache.get("a", loader("a"));
        cache.get("b", loader("b"));
        cache.get("c", loader("c"));

        assertThat(cache.size()).isEqualTo(1);
    }

    @Test
    void disabledCacheAlwaysLoads() {
        properties.setEnabled(false);

        cache.get("org-a", loader("v1"));
        cache.get("org-a", loader("v1"));

        assertThat(loads).hasValue(2);
        assertThat(cache.size()).isZero();
    }
}
