package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.AnalyticsMetric;
import com.matrimonial.api.domain.AnalyticsRollupKeys;

import java.util.List;

/**
 * SQL of the daily rollup (PostgreSQL). The definitions mirror the live time-series in AnalyticsRangeService: UTC day buckets, the
 * same status filters, and each row owned by the tenant and franchise of the user behind it (the member itself, the owner of the
 * profile, or the acting ops user). A row whose owner is gone is kept under {@link AnalyticsRollupKeys#EVERYONE_ONLY}, which only
 * the unrestricted view sums, exactly as the live organization filter drops it.
 */
final class AnalyticsDailyStatsSql {

    /** Advisory lock key held (per transaction) while a rebuild runs. */
    static final long LOCK_KEY = 7_340_021_001L;

    static final String TRY_LOCK = "SELECT pg_try_advisory_xact_lock(:key)";

    static final String COMPUTED_DAYS =
            "SELECT stat_day FROM matrimony_daily_stat_days WHERE stat_day >= :from AND stat_day < :to";

    static final String READ_EVERYONE =
            "SELECT stat_day, metric, SUM(value) AS total FROM matrimony_daily_stats "
                    + "WHERE stat_day >= :from AND stat_day < :to GROUP BY stat_day, metric";
    static final String READ_TENANT =
            "SELECT stat_day, metric, SUM(value) AS total FROM matrimony_daily_stats "
                    + "WHERE stat_day >= :from AND stat_day < :to AND tenant_id = :tenant GROUP BY stat_day, metric";
    static final String READ_TENANT_FRANCHISES =
            "SELECT stat_day, metric, SUM(value) AS total FROM matrimony_daily_stats "
                    + "WHERE stat_day >= :from AND stat_day < :to AND tenant_id = :tenant AND franchise_key IN (:franchises) "
                    + "GROUP BY stat_day, metric";

    static final String DELETE_STATS = "DELETE FROM matrimony_daily_stats WHERE stat_day >= :fromDay AND stat_day < :toDay";
    static final String DELETE_MARKERS = "DELETE FROM matrimony_daily_stat_days WHERE stat_day >= :fromDay AND stat_day < :toDay";
    static final String INSERT_MARKERS =
            "INSERT INTO matrimony_daily_stat_days (stat_day, computed_at) "
                    + "SELECT CAST(g AS date), :computedAt FROM generate_series(CAST(:fromDay AS timestamp), CAST(:lastDay AS timestamp), interval '1 day') g";

    private static final String USER_VIA_PROFILE = " LEFT JOIN profiles p ON p.id = %s LEFT JOIN users u ON u.id = p.user_id";

    /** One INSERT per metric, in {@link AnalyticsMetric#ALL} order; each takes :from and :to (UTC midnights). */
    static final List<String> INSERT_METRICS = List.of(
            insert(AnalyticsMetric.SIGNUPS, "1", "users u", userOwner(), "TRUE", "u.created_at"),
            insert(AnalyticsMetric.PROFILES_CREATED, "1",
                    "profiles p LEFT JOIN users u ON u.id = p.user_id", ownerOrOrphan(), "TRUE", "p.created_at"),
            insert(AnalyticsMetric.INTERESTS_SENT, "1",
                    "interests i" + USER_VIA_PROFILE.formatted("i.sender_profile_id"), ownerOrOrphan(), "TRUE", "i.created_at"),
            insert(AnalyticsMetric.MUTUAL_MATCHES, "1",
                    "mutual_matches m" + USER_VIA_PROFILE.formatted("m.profile_a_id"), ownerOrOrphan(), "TRUE", "m.created_at"),
            insert(AnalyticsMetric.REPORTS_RAISED, "1",
                    "reports r" + USER_VIA_PROFILE.formatted("r.reported_profile_id"), ownerOrOrphan(), "TRUE", "r.created_at"),
            insert(AnalyticsMetric.PROFILES_APPROVED, "1",
                    "audit_logs a LEFT JOIN users u ON u.id = a.actor_user_id", ownerOrOrphan(),
                    "a.action = 'PROFILE_APPROVED'", "a.created_at"),
            insert(AnalyticsMetric.PROFILES_REJECTED, "1",
                    "audit_logs a LEFT JOIN users u ON u.id = a.actor_user_id", ownerOrOrphan(),
                    "a.action = 'PROFILE_REJECTED'", "a.created_at"),
            // Message counts are not kept per member: only the unrestricted view counts them.
            insert(AnalyticsMetric.MESSAGES_SENT, "1", "messages s",
                    new String[]{"'" + AnalyticsRollupKeys.EVERYONE_ONLY + "'", "'" + AnalyticsRollupKeys.NO_FRANCHISE + "'"},
                    "TRUE", "s.sent_at"),
            insert(AnalyticsMetric.REVENUE_GROSS, "t.amount",
                    "payment_transactions t" + USER_VIA_PROFILE.formatted("t.profile_id"),
                    ownerOrOrphan(), "t.status = 'SUCCEEDED' AND t.amount IS NOT NULL", "t.created_at"),
            insert(AnalyticsMetric.PAYMENTS_FAILED, "1",
                    "payment_transactions t" + USER_VIA_PROFILE.formatted("t.profile_id"),
                    ownerOrOrphan(), "t.status = 'FAILED'", "t.created_at"),
            insert(AnalyticsMetric.REFUNDS, "f.amount",
                    "refunds f" + USER_VIA_PROFILE.formatted("f.profile_id"),
                    ownerOrOrphan(), "f.status = 'SUCCEEDED' AND f.amount IS NOT NULL", "f.created_at"));

    private AnalyticsDailyStatsSql() {
    }

    /** Tenant and franchise of the user {@code u} itself. */
    private static String[] userOwner() {
        return new String[]{"COALESCE(TRIM(u.tenant_id), '')",
                "COALESCE(u.franchise_id, '" + AnalyticsRollupKeys.NO_FRANCHISE + "')"};
    }

    /** Tenant and franchise of the joined user {@code u}, or the unrestricted-only key when the user does not exist. */
    private static String[] ownerOrOrphan() {
        return new String[]{
                "CASE WHEN u.id IS NULL THEN '" + AnalyticsRollupKeys.EVERYONE_ONLY + "' ELSE COALESCE(TRIM(u.tenant_id), '') END",
                "CASE WHEN u.id IS NULL THEN '" + AnalyticsRollupKeys.NO_FRANCHISE
                        + "' ELSE COALESCE(u.franchise_id, '" + AnalyticsRollupKeys.NO_FRANCHISE + "') END"};
    }

    private static String insert(AnalyticsMetric metric, String value, String from, String[] owner, String where, String timeColumn) {
        return "INSERT INTO matrimony_daily_stats (stat_day, tenant_id, franchise_key, metric, value) "
                + "SELECT (" + timeColumn + " AT TIME ZONE 'UTC')::date, " + owner[0] + ", " + owner[1] + ", '" + metric.key()
                + "', SUM(" + value + ") FROM " + from
                + " WHERE " + timeColumn + " >= :from AND " + timeColumn + " < :to AND " + where
                + " GROUP BY 1, 2, 3";
    }
}
