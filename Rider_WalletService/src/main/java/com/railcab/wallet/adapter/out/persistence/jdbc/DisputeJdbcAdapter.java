package com.railcab.wallet.adapter.out.persistence.jdbc;

import com.railcab.wallet.config.WalletMoneyProperties;
import com.railcab.wallet.adapter.out.persistence.AmountCurrency;
import com.railcab.wallet.adapter.out.persistence.JdbcValues;
import com.railcab.wallet.domain.model.Dispute;
import com.railcab.wallet.domain.model.DisputeOutcome;
import com.railcab.wallet.domain.model.DisputeStatus;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.DisputeRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** PostgreSQL adapter of {@link DisputeRepository}. */
@Component
public class DisputeJdbcAdapter implements DisputeRepository {

    private static final String COLUMNS = "id, tenant_id, journal_id, subject_user_id, amount, reason, status, outcome, outcome_note, "
            + "raised_by, raised_at, request_key, resolved_by, resolved_at, resolution_journal_id";

    private static final RowMapper<Dispute> ROW = (rs, n) -> new Dispute(JdbcValues.uuid(rs, "id"), rs.getString("tenant_id"),
            JdbcValues.uuid(rs, "journal_id"), rs.getString("subject_user_id"),
            rs.getBigDecimal("amount") == null ? null : Money.of(rs.getBigDecimal("amount")), rs.getString("reason"),
            DisputeStatus.valueOf(rs.getString("status")), rs.getString("outcome") == null ? null : DisputeOutcome.valueOf(rs.getString("outcome")),
            rs.getString("outcome_note"), rs.getString("raised_by"), JdbcValues.instant(rs, "raised_at"), rs.getString("request_key"),
            rs.getString("resolved_by"), JdbcValues.instant(rs, "resolved_at"), JdbcValues.uuid(rs, "resolution_journal_id"));

    private final JdbcTemplate jdbc;
    /** Currency written next to every amount this adapter inserts (V17). */
    private final String currency;

    public DisputeJdbcAdapter(JdbcTemplate jdbc, WalletMoneyProperties money) {
        this.currency = money.currency();
        this.jdbc = jdbc;
    }

    @Override
    public boolean insert(Dispute d) {
        return jdbc.update("INSERT INTO wallet_dispute (" + COLUMNS + ", amount_currency) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) "
                        + "ON CONFLICT (tenant_id, raised_by, request_key) DO NOTHING",
                d.id(), d.tenantId(), d.journalId(), d.subjectUserId(), d.amount() == null ? null : d.amount().value(), d.reason(),
                d.status().name(), d.outcome() == null ? null : d.outcome().name(), d.outcomeNote(), d.raisedBy(),
                JdbcValues.ts(d.raisedAt()), d.requestKey(), d.resolvedBy(), JdbcValues.ts(d.resolvedAt()), d.resolutionJournalId(),
                AmountCurrency.of(d.amount(), currency)) == 1;
    }

    @Override
    public Optional<Dispute> findByKey(String tenantId, String raisedBy, String requestKey) {
        return jdbc.query("SELECT " + COLUMNS + " FROM wallet_dispute WHERE tenant_id = ? AND raised_by = ? AND request_key = ?",
                ROW, tenantId, raisedBy, requestKey).stream().findFirst();
    }

    @Override
    public Optional<Dispute> findById(String tenantId, UUID id) {
        return jdbc.query("SELECT " + COLUMNS + " FROM wallet_dispute WHERE tenant_id = ? AND id = ?", ROW, tenantId, id).stream().findFirst();
    }

    @Override
    public List<Dispute> list(String tenantId, DisputeStatus status, int limit) {
        if (status == null) {
            return jdbc.query("SELECT " + COLUMNS + " FROM wallet_dispute WHERE tenant_id = ? ORDER BY raised_at DESC, id LIMIT ?", ROW, tenantId, limit);
        }
        return jdbc.query("SELECT " + COLUMNS + " FROM wallet_dispute WHERE tenant_id = ? AND status = ? ORDER BY raised_at DESC, id LIMIT ?",
                ROW, tenantId, status.name(), limit);
    }

    @Override
    public boolean resolve(String tenantId, UUID id, DisputeOutcome outcome, String note, String by, Instant at) {
        return jdbc.update("UPDATE wallet_dispute SET status = 'RESOLVED', outcome = ?, outcome_note = ?, resolved_by = ?, resolved_at = ? "
                + "WHERE tenant_id = ? AND id = ? AND status = 'OPEN'", outcome.name(), note, by, JdbcValues.ts(at), tenantId, id) == 1;
    }

    @Override
    public void attachJournal(UUID id, UUID journalId) {
        jdbc.update("UPDATE wallet_dispute SET resolution_journal_id = ? WHERE id = ?", journalId, id);
    }
}
