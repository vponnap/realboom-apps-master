package com.railcab.uam.readiness.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

import com.railcab.uam.readiness.domain.ApplicationReadiness;
import com.railcab.uam.readiness.domain.OverallReadinessStatus;

/** The cache: per organization and application, any code case, expiring after its lifetime. */
class ReadinessCacheTest {

    private static ApplicationReadiness result(String code) {
        return new ApplicationReadiness(code, code, Instant.EPOCH, OverallReadinessStatus.READY, 0, 0, 0, null, List.of());
    }

    @Test
    void keyedByOrganizationAndApplication() {
        AtomicLong ticks = new AtomicLong();
        ReadinessCache cache = new ReadinessCache(Duration.ofSeconds(30), 10, ticks::get);
        ApplicationReadiness forA = result("ECOMMERCE_APP");
        cache.put("org-a", "ecommerce_app", forA);

        assertThat(cache.get("org-a", "ECOMMERCE_APP")).containsSame(forA);
        assertThat(cache.get("org-b", "ECOMMERCE_APP")).isEmpty();
        assertThat(cache.get("org-a", "FOOD_DELIVER_APP")).isEmpty();

        ticks.addAndGet(Duration.ofSeconds(29).toNanos());
        assertThat(cache.get("org-a", "ECOMMERCE_APP")).isPresent();
        ticks.addAndGet(Duration.ofSeconds(2).toNanos());
        assertThat(cache.get("org-a", "ECOMMERCE_APP")).isEmpty();
    }

    @Test
    void evictingForgetsOnlyThatOrganizationsApplication() {
        ReadinessCache cache = new ReadinessCache(Duration.ofSeconds(30), 10, new AtomicLong()::get);
        cache.put("org-a", "ECOMMERCE_APP", result("ECOMMERCE_APP"));
        cache.put("org-a", "FOOD_DELIVER_APP", result("FOOD_DELIVER_APP"));
        cache.put("org-b", "ECOMMERCE_APP", result("ECOMMERCE_APP"));

        cache.evict("org-a", "ecommerce_app");

        assertThat(cache.get("org-a", "ECOMMERCE_APP")).isEmpty();
        assertThat(cache.get("org-a", "FOOD_DELIVER_APP")).isPresent();
        assertThat(cache.get("org-b", "ECOMMERCE_APP")).isPresent();
    }
}
