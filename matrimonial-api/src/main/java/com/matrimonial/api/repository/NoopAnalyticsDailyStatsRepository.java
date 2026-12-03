package com.matrimonial.api.repository;

import com.matrimonial.api.domain.AnalyticsMetric;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;

/** The backends without a daily rollup table (Mongo, MySQL): nothing is stored, analytics stay live. */
@Repository
@Profile({"mongo", "mysql"})
public class NoopAnalyticsDailyStatsRepository implements AnalyticsDailyStatsRepository {

    @Override
    public boolean supported() {
        return false;
    }

    @Override
    public Set<LocalDate> computedDays(LocalDate from, LocalDate toExclusive) {
        return Set.of();
    }

    @Override
    public Map<LocalDate, Map<AnalyticsMetric, BigDecimal>> read(LocalDate from, LocalDate toExclusive, Scope scope) {
        return Map.of();
    }

    @Override
    public boolean rebuild(LocalDate from, LocalDate toExclusive, Instant computedAt) {
        return false;
    }
}
