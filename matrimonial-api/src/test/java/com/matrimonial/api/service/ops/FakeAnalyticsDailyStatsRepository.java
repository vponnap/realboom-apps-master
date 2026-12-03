package com.matrimonial.api.service.ops;

import com.matrimonial.api.domain.AnalyticsMetric;
import com.matrimonial.api.repository.AnalyticsDailyStatsRepository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** In-memory stand-in for the daily rollup store: tests put numbers in and see what was read or rebuilt. */
public class FakeAnalyticsDailyStatsRepository implements AnalyticsDailyStatsRepository {
    public boolean supported = true;
    public boolean lockedByOther = false;
    public boolean failReads = false;
    public final Set<LocalDate> markers = new HashSet<>();
    public final Map<LocalDate, Map<AnalyticsMetric, BigDecimal>> values = new TreeMap<>();
    public final List<Scope> scopesRead = new ArrayList<>();
    /** Each rebuild as {from, toExclusive}. */
    public final List<LocalDate[]> rebuilds = new ArrayList<>();

    public void putDay(LocalDate day, Map<AnalyticsMetric, BigDecimal> metrics) {
        markers.add(day);
        values.put(day, new HashMap<>(metrics));
    }

    @Override
    public boolean supported() {
        return supported;
    }

    @Override
    public Set<LocalDate> computedDays(LocalDate from, LocalDate toExclusive) {
        if (failReads) {
            throw new IllegalStateException("db down");
        }
        Set<LocalDate> result = new HashSet<>();
        for (LocalDate d : markers) {
            if (!d.isBefore(from) && d.isBefore(toExclusive)) {
                result.add(d);
            }
        }
        return result;
    }

    @Override
    public Map<LocalDate, Map<AnalyticsMetric, BigDecimal>> read(LocalDate from, LocalDate toExclusive, Scope scope) {
        scopesRead.add(scope);
        Map<LocalDate, Map<AnalyticsMetric, BigDecimal>> result = new HashMap<>();
        values.forEach((d, m) -> {
            if (!d.isBefore(from) && d.isBefore(toExclusive)) {
                result.put(d, m);
            }
        });
        return result;
    }

    @Override
    public boolean rebuild(LocalDate from, LocalDate toExclusive, Instant computedAt) {
        if (lockedByOther) {
            return false;
        }
        rebuilds.add(new LocalDate[]{from, toExclusive});
        for (LocalDate d = from; d.isBefore(toExclusive); d = d.plusDays(1)) {
            markers.add(d);
        }
        return true;
    }
}
