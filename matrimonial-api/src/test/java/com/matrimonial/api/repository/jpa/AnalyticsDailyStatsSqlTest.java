package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.AnalyticsMetric;
import com.matrimonial.api.domain.AnalyticsRollupKeys;
import com.matrimonial.api.repository.NoopAnalyticsDailyStatsRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** The rollup SQL is not run here (no PostgreSQL in unit tests); these pin its shape against the live definitions. */
class AnalyticsDailyStatsSqlTest {

    @Test
    void thereIsOneInsertPerMetricInResponseOrder() {
        assertThat(AnalyticsDailyStatsSql.INSERT_METRICS).hasSameSizeAs(AnalyticsMetric.ALL);
        for (int i = 0; i < AnalyticsMetric.ALL.size(); i++) {
            assertThat(AnalyticsDailyStatsSql.INSERT_METRICS.get(i)).contains("'" + AnalyticsMetric.ALL.get(i).key() + "'");
        }
    }

    @Test
    void daysAreUtcAndRangesAreHalfOpen() {
        for (String sql : AnalyticsDailyStatsSql.INSERT_METRICS) {
            assertThat(sql).contains("AT TIME ZONE 'UTC')::date").contains(">= :from").contains("< :to").contains("GROUP BY 1, 2, 3");
        }
    }

    @Test
    void statusFiltersMatchTheLiveDefinitions() {
        var sql = AnalyticsDailyStatsSql.INSERT_METRICS;
        assertThat(sql.get(AnalyticsMetric.REVENUE_GROSS.ordinal())).contains("t.status = 'SUCCEEDED'").contains("SUM(t.amount)");
        assertThat(sql.get(AnalyticsMetric.PAYMENTS_FAILED.ordinal())).contains("t.status = 'FAILED'");
        assertThat(sql.get(AnalyticsMetric.REFUNDS.ordinal())).contains("f.status = 'SUCCEEDED'").contains("SUM(f.amount)");
        assertThat(sql.get(AnalyticsMetric.PROFILES_APPROVED.ordinal())).contains("a.action = 'PROFILE_APPROVED'");
        assertThat(sql.get(AnalyticsMetric.PROFILES_REJECTED.ordinal())).contains("a.action = 'PROFILE_REJECTED'");
    }

    @Test
    void messagesAreCountedForTheUnrestrictedViewOnly() {
        String sql = AnalyticsDailyStatsSql.INSERT_METRICS.get(AnalyticsMetric.MESSAGES_SENT.ordinal());
        assertThat(sql).contains("'" + AnalyticsRollupKeys.EVERYONE_ONLY + "'").contains("FROM messages s").contains("s.sent_at");
    }

    @Test
    void rowsWithoutAnOwnerAreKeptUnderTheUnrestrictedOnlyKey() {
        String sql = AnalyticsDailyStatsSql.INSERT_METRICS.get(AnalyticsMetric.INTERESTS_SENT.ordinal());
        assertThat(sql).contains("CASE WHEN u.id IS NULL THEN '" + AnalyticsRollupKeys.EVERYONE_ONLY + "'")
                .contains("LEFT JOIN profiles p ON p.id = i.sender_profile_id");
    }

    @Test
    void otherBackendsStoreNothing() {
        var noop = new NoopAnalyticsDailyStatsRepository();
        assertThat(noop.supported()).isFalse();
        assertThat(noop.computedDays(LocalDate.now(), LocalDate.now().plusDays(1))).isEmpty();
        assertThat(noop.rebuild(LocalDate.now(), LocalDate.now().plusDays(1), java.time.Instant.now())).isFalse();
    }
}
