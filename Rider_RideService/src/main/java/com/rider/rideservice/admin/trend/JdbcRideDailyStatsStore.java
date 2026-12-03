package com.rider.rideservice.admin.trend;

import com.rider.rideservice.shared.DefaultCurrency;
import com.rider.rideservice.shared.Money;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** PostgreSQL implementation of {@link RideDailyStatsStore} over the {@code ride_daily_stats} table (migrations V14, V20). */
@Component
public class JdbcRideDailyStatsStore implements RideDailyStatsStore {

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final DefaultCurrency currency;

    /**
     * @param jdbc  JDBC access to the service database
     * @param clock source of "now" for the computed-at stamp
     * @param currency the currency the revenue is recorded in ({@code rider.ride.currency})
     */
    public JdbcRideDailyStatsStore(JdbcTemplate jdbc, Clock clock, DefaultCurrency currency) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.currency = currency;
    }

    @Override
    public List<DailyRideStat> read(boolean unrestricted, String tenantId, LocalDate from, LocalDate to) {
        String tenant = tenantId == null ? RideTrendConstants.SHARED_TENANT : tenantId;
        return jdbc.query("""
                select stat_day, sum(requested) as requested, sum(completed) as completed, sum(cancelled) as cancelled,
                       sum(revenue) as revenue
                from ride_daily_stats
                where stat_day between ? and ? and (? or tenant_key in (?, ?))
                group by stat_day
                order by stat_day""",
                (rs, row) -> new DailyRideStat(rs.getObject("stat_day", LocalDate.class), rs.getLong("requested"),
                        rs.getLong("completed"), rs.getLong("cancelled"), rs.getBigDecimal("revenue")),
                from, to, unrestricted, RideTrendConstants.SHARED_TENANT, tenant);
    }

    @Override
    public void upsert(String tenantKey, DailyRideStat stat) {
        jdbc.update("""
                insert into ride_daily_stats (tenant_key, stat_day, requested, completed, cancelled, revenue, revenue_currency,
                                              computed_at)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                on conflict (tenant_key, stat_day) do update
                set requested = excluded.requested, completed = excluded.completed, cancelled = excluded.cancelled,
                    revenue = excluded.revenue, revenue_currency = excluded.revenue_currency,
                    computed_at = excluded.computed_at""",
                tenantKey, stat.day(), stat.requested(), stat.completed(), stat.cancelled(), stat.revenue(),
                Money.currencyOf(stat.revenue(), currency.currency()),
                Timestamp.from(clock.instant()));
    }

    @Override
    public Set<String> tenantKeys(LocalDate from, LocalDate to) {
        return new LinkedHashSet<>(jdbc.queryForList(
                "select distinct tenant_key from ride_daily_stats where stat_day between ? and ?", String.class, from, to));
    }

    @Override
    public Optional<LocalDate> oldestDay() {
        return Optional.ofNullable(jdbc.queryForObject("select min(stat_day) from ride_daily_stats", LocalDate.class));
    }
}
