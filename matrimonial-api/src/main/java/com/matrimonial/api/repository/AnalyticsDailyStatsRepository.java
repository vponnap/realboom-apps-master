package com.matrimonial.api.repository;

import com.matrimonial.api.domain.AnalyticsMetric;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.Set;

/**
 * Port to the precomputed per-day ops analytics (UTC days). Only a SQL backend with the rollup table supports it; the others
 * report {@link #supported()} false and the analytics are then always computed live.
 */
public interface AnalyticsDailyStatsRepository {

    /**
     * Whose figures to sum: everyone, or one tenant's members optionally limited to some franchises.
     *
     * @param everyone   true when nothing is left out
     * @param tenant     the tenant (when not everyone)
     * @param franchises franchise ids to keep (empty means every franchise of the tenant)
     */
    record Scope(boolean everyone, String tenant, Set<String> franchises) {
        public static Scope all() {
            return new Scope(true, null, Set.of());
        }

        public static Scope of(String tenant, Collection<String> franchises) {
            return new Scope(false, tenant, franchises == null ? Set.of() : Set.copyOf(franchises));
        }
    }

    /** Whether this backend keeps daily stats at all. */
    boolean supported();

    /** The days in [from, toExclusive) that have been computed. */
    Set<LocalDate> computedDays(LocalDate from, LocalDate toExclusive);

    /** Per stored day and metric, the sum over the scope; a computed day with nothing in the scope has no entry or zeros. */
    Map<LocalDate, Map<AnalyticsMetric, BigDecimal>> read(LocalDate from, LocalDate toExclusive, Scope scope);

    /**
     * Recomputes the days in [from, toExclusive) from the source data and replaces what was stored, all or nothing. Idempotent.
     *
     * @return false when another instance is rebuilding at the moment (nothing was changed)
     */
    boolean rebuild(LocalDate from, LocalDate toExclusive, Instant computedAt);
}
