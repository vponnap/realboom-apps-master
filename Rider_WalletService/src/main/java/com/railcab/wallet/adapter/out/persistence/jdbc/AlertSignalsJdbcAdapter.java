package com.railcab.wallet.adapter.out.persistence.jdbc;

import com.railcab.wallet.adapter.out.persistence.JdbcValues;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.AlertSignals;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** PostgreSQL adapter of {@link AlertSignals}: read-only queries over the ledger. */
@Component
public class AlertSignalsJdbcAdapter implements AlertSignals {

    private final JdbcTemplate jdbc;

    public AlertSignalsJdbcAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<LowFloat> lowFloats(String tenantId, Money threshold, int limit) {
        return jdbc.query("SELECT id, owner_id, app_code, balance FROM ledger_account WHERE tenant_id = ? "
                        + "AND account_type = 'AGENT_FLOAT' AND status = 'ACTIVE' AND balance < ? ORDER BY balance, id LIMIT ?",
                (rs, n) -> new LowFloat(rs.getString("id"), rs.getString("owner_id"), rs.getString("app_code"),
                        Money.of(rs.getBigDecimal("balance"))), tenantId, threshold.value(), limit);
    }

    @Override
    public List<LargePosting> largePostings(String tenantId, Instant since, Money threshold, int limit) {
        return jdbc.query("SELECT id, journal_type, app_code, total_amount, posted_at FROM journal WHERE tenant_id = ? "
                        + "AND posted_at > ? AND total_amount >= ? ORDER BY posted_at, id LIMIT ?",
                (rs, n) -> new LargePosting(rs.getString("id"), rs.getString("journal_type"), rs.getString("app_code"),
                        Money.of(rs.getBigDecimal("total_amount")), JdbcValues.instant(rs, "posted_at")),
                tenantId, JdbcValues.ts(since), threshold.value(), limit);
    }

    @Override
    public Optional<FailedCheck> failedCheckSince(Instant since) {
        return jdbc.query("SELECT id, mismatch_count, started_at FROM reconciliation_run WHERE status = 'FAILED' AND started_at >= ? "
                        + "ORDER BY started_at DESC LIMIT 1",
                (rs, n) -> new FailedCheck(rs.getString("id"), rs.getInt("mismatch_count"), JdbcValues.instant(rs, "started_at")),
                JdbcValues.ts(since)).stream().findFirst();
    }

    @Override
    public long undeliveredEvents() {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM wallet_outbox WHERE status = 'FAILED'", Long.class);
        return n == null ? 0 : n;
    }
}
