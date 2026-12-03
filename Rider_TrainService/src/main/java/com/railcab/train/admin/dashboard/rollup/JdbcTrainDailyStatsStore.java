package com.railcab.train.admin.dashboard.rollup;

import com.railcab.train.common.money.AmountCurrency;
import com.railcab.train.config.TrainMoneyProperties;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** PostgreSQL implementation of {@link TrainDailyStatsStore} over the {@code train_daily_stats} table (migration V8). */
@Component
@ConditionalOnProperty(prefix = "railcab.train.persistence", name = "type", havingValue = "postgres")
public class JdbcTrainDailyStatsStore implements TrainDailyStatsStore {

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final TrainMoneyProperties money;

    /**
     * @param jdbc  JDBC access to the service database
     * @param clock source of "now" for the computed-at stamp
     * @param money the currency the revenue is recorded in (railcab.train.currency)
     */
    public JdbcTrainDailyStatsStore(JdbcTemplate jdbc, Clock clock, TrainMoneyProperties money) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.money = money;
    }

    @Override
    public List<DailyBookingStat> read(String tenantId, boolean unrestricted, LocalDate from, LocalDate to) {
        String tenant = tenantId == null ? RollupConstants.SHARED_TENANT : tenantId;
        return jdbc.query("""
                select stat_day, sum(bookings) as bookings, sum(revenue) as revenue
                from train_daily_stats
                where stat_day between ? and ? and (? or tenant_key in (?, ?))
                group by stat_day
                order by stat_day""",
                (rs, row) -> new DailyBookingStat(rs.getObject("stat_day", LocalDate.class), rs.getLong("bookings"), rs.getBigDecimal("revenue")),
                from, to, unrestricted, RollupConstants.SHARED_TENANT, tenant);
    }

    @Override
    public void upsert(String tenantKey, DailyBookingStat stat) {
        jdbc.update("""
                insert into train_daily_stats (tenant_key, stat_day, bookings, revenue, revenue_currency, computed_at)
                values (?, ?, ?, ?, ?, ?)
                on conflict (tenant_key, stat_day) do update
                set bookings = excluded.bookings, revenue = excluded.revenue, revenue_currency = excluded.revenue_currency,
                    computed_at = excluded.computed_at""",
                tenantKey, stat.day(), stat.bookings(), stat.revenue(), AmountCurrency.pick(stat.revenue(), null, money.getCurrency()),
                Timestamp.from(clock.instant()));
    }

    @Override
    public Set<String> tenantKeys(LocalDate from, LocalDate to) {
        return new LinkedHashSet<>(jdbc.queryForList(
                "select distinct tenant_key from train_daily_stats where stat_day between ? and ?", String.class, from, to));
    }

    @Override
    public Optional<LocalDate> oldestDay() {
        return Optional.ofNullable(jdbc.queryForObject("select min(stat_day) from train_daily_stats", LocalDate.class));
    }
}
