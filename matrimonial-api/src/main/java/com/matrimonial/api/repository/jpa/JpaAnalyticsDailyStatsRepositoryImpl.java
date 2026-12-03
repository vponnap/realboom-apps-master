package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.AnalyticsMetric;
import com.matrimonial.api.repository.AnalyticsDailyStatsRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * PostgreSQL daily rollup of the ops analytics. All SQL for it lives in {@link AnalyticsDailyStatsSql}. A rebuild takes a
 * transaction-scoped advisory lock, so two instances never rebuild at once, and replaces its days in one transaction, so readers see
 * the old numbers until the new ones are complete.
 */
@Repository
@Profile("postgresql")
public class JpaAnalyticsDailyStatsRepositoryImpl implements AnalyticsDailyStatsRepository {

    private final NamedParameterJdbcTemplate jdbc;
    private final TransactionTemplate transaction;

    public JpaAnalyticsDailyStatsRepositoryImpl(NamedParameterJdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Override
    public boolean supported() {
        return true;
    }

    @Override
    public Set<LocalDate> computedDays(LocalDate from, LocalDate toExclusive) {
        Set<LocalDate> days = new HashSet<>();
        jdbc.query(AnalyticsDailyStatsSql.COMPUTED_DAYS,
                new MapSqlParameterSource("from", Date.valueOf(from)).addValue("to", Date.valueOf(toExclusive)),
                rs -> {
                    days.add(rs.getDate("stat_day").toLocalDate());
                });
        return days;
    }

    @Override
    public Map<LocalDate, Map<AnalyticsMetric, BigDecimal>> read(LocalDate from, LocalDate toExclusive, Scope scope) {
        MapSqlParameterSource params = new MapSqlParameterSource("from", Date.valueOf(from)).addValue("to", Date.valueOf(toExclusive));
        String sql = AnalyticsDailyStatsSql.READ_EVERYONE;
        if (!scope.everyone()) {
            params.addValue("tenant", scope.tenant());
            if (scope.franchises().isEmpty()) {
                sql = AnalyticsDailyStatsSql.READ_TENANT;
            } else {
                params.addValue("franchises", scope.franchises());
                sql = AnalyticsDailyStatsSql.READ_TENANT_FRANCHISES;
            }
        }
        Map<String, AnalyticsMetric> byKey = new HashMap<>();
        for (AnalyticsMetric metric : AnalyticsMetric.values()) {
            byKey.put(metric.key(), metric);
        }
        Map<LocalDate, Map<AnalyticsMetric, BigDecimal>> result = new HashMap<>();
        jdbc.query(sql, params, rs -> {
            AnalyticsMetric metric = byKey.get(rs.getString("metric"));
            if (metric != null) {
                result.computeIfAbsent(rs.getDate("stat_day").toLocalDate(), d -> new EnumMap<>(AnalyticsMetric.class))
                        .put(metric, rs.getBigDecimal("total"));
            }
        });
        return result;
    }

    @Override
    public boolean rebuild(LocalDate from, LocalDate toExclusive, Instant computedAt) {
        if (!from.isBefore(toExclusive)) {
            return true;
        }
        Boolean done = transaction.execute(status -> {
            Boolean locked = jdbc.queryForObject(AnalyticsDailyStatsSql.TRY_LOCK,
                    new MapSqlParameterSource("key", AnalyticsDailyStatsSql.LOCK_KEY), Boolean.class);
            if (!Boolean.TRUE.equals(locked)) {
                return false;
            }
            MapSqlParameterSource days = new MapSqlParameterSource("fromDay", Date.valueOf(from))
                    .addValue("toDay", Date.valueOf(toExclusive));
            jdbc.update(AnalyticsDailyStatsSql.DELETE_STATS, days);
            jdbc.update(AnalyticsDailyStatsSql.DELETE_MARKERS, days);
            MapSqlParameterSource window = new MapSqlParameterSource()
                    .addValue("from", OffsetDateTime.ofInstant(from.atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC))
                    .addValue("to", OffsetDateTime.ofInstant(toExclusive.atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC));
            for (String sql : AnalyticsDailyStatsSql.INSERT_METRICS) {
                jdbc.update(sql, window);
            }
            jdbc.update(AnalyticsDailyStatsSql.INSERT_MARKERS, days
                    .addValue("lastDay", Date.valueOf(toExclusive.minusDays(1)))
                    .addValue("computedAt", OffsetDateTime.ofInstant(computedAt, ZoneOffset.UTC)));
            return true;
        });
        return Boolean.TRUE.equals(done);
    }
}
