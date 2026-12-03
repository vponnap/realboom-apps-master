package com.railcab.wallet.adapter.out.persistence.jdbc;

import com.railcab.wallet.config.WalletMoneyProperties;
import com.railcab.wallet.adapter.out.persistence.JdbcValues;
import com.railcab.wallet.domain.model.DailyJournalStat;
import com.railcab.wallet.domain.port.JournalDayAggregator;
import com.railcab.wallet.domain.port.WalletDailyStatsStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * PostgreSQL adapter of {@link WalletDailyStatsStore} (the {@code wallet_daily_stats} table, migration V13) and of
 * {@link JournalDayAggregator} (one grouped query over the journals, so the work stays in the database).
 */
@Component
public class WalletDailyStatsJdbcAdapter implements WalletDailyStatsStore, JournalDayAggregator {

    private final JdbcTemplate jdbc;
    private final Clock clock;
    /** Currency written next to every amount this adapter inserts (V17). */
    private final String currency;

    public WalletDailyStatsJdbcAdapter(JdbcTemplate jdbc, Clock clock, WalletMoneyProperties money) {
        this.currency = money.currency();
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public Map<String, List<DailyJournalStat>> aggregate(LocalDate from, LocalDate to, ZoneId zone) {
        Map<String, List<DailyJournalStat>> byTenant = new LinkedHashMap<>();
        jdbc.query("SELECT tenant_id, (posted_at AT TIME ZONE ?)::date AS stat_day, journal_type, COUNT(*) AS journals, "
                        + "COALESCE(SUM(total_amount), 0) AS amount FROM journal WHERE posted_at >= ? AND posted_at < ? "
                        + "GROUP BY 1, 2, 3 ORDER BY 2",
                rs -> {
                    byTenant.computeIfAbsent(rs.getString("tenant_id"), tenant -> new ArrayList<>()).add(new DailyJournalStat(
                            rs.getObject("stat_day", LocalDate.class), rs.getString("journal_type"), rs.getLong("journals"),
                            rs.getBigDecimal("amount")));
                },
                zone.getId(), JdbcValues.ts(from.atStartOfDay(zone).toInstant()), JdbcValues.ts(to.plusDays(1).atStartOfDay(zone).toInstant()));
        return byTenant;
    }

    @Override
    public List<DailyJournalStat> read(String tenantId, LocalDate from, LocalDate to) {
        return jdbc.query("SELECT stat_day, journal_type, journals, amount FROM wallet_daily_stats "
                        + "WHERE tenant_id = ? AND stat_day BETWEEN ? AND ? ORDER BY stat_day, journal_type",
                (rs, n) -> new DailyJournalStat(rs.getObject("stat_day", LocalDate.class), rs.getString("journal_type"),
                        rs.getLong("journals"), rs.getBigDecimal("amount")), tenantId, from, to);
    }

    @Override
    @Transactional
    public void replaceDay(String tenantId, LocalDate day, List<DailyJournalStat> stats) {
        jdbc.update("DELETE FROM wallet_daily_stats WHERE tenant_id = ? AND stat_day = ?", tenantId, day);
        var now = JdbcValues.ts(clock.instant());
        for (DailyJournalStat stat : stats) {
            jdbc.update("INSERT INTO wallet_daily_stats (tenant_id, stat_day, journal_type, journals, amount, computed_at, amount_currency) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?)", tenantId, day, stat.journalType(), stat.journals(), stat.amount(), now, currency);
        }
    }

    @Override
    public Set<String> tenantIds(LocalDate from, LocalDate to) {
        return new LinkedHashSet<>(jdbc.queryForList(
                "SELECT DISTINCT tenant_id FROM wallet_daily_stats WHERE stat_day BETWEEN ? AND ?", String.class, from, to));
    }

    @Override
    public Optional<LocalDate> oldestDay() {
        return Optional.ofNullable(jdbc.queryForObject("SELECT MIN(stat_day) FROM wallet_daily_stats", LocalDate.class));
    }
}
