package com.railcab.wallet.adapter.out.persistence.jdbc;

import com.railcab.wallet.config.WalletMoneyProperties;
import com.railcab.wallet.adapter.out.persistence.JdbcValues;
import com.railcab.wallet.domain.model.CashHandover;
import com.railcab.wallet.domain.model.CashHandoverStatus;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.CashHandoverRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** PostgreSQL adapter of {@link CashHandoverRepository}. */
@Component
public class CashHandoverJdbcAdapter implements CashHandoverRepository {

    private static final RowMapper<CashHandover> ROW = (rs, n) -> new CashHandover(JdbcValues.uuid(rs, "id"),
            rs.getString("tenant_id"), rs.getString("collector_user_id"), Money.of(rs.getBigDecimal("amount")),
            rs.getString("note"), CashHandoverStatus.valueOf(rs.getString("status")), rs.getString("request_key"),
            JdbcValues.instant(rs, "requested_at"), rs.getString("decided_by"), JdbcValues.instant(rs, "decided_at"),
            rs.getString("decision_note"), rs.getString("app_code"), JdbcValues.uuid(rs, "journal_id"));

    private final JdbcTemplate jdbc;
    /** Currency written next to every amount this adapter inserts (V17). */
    private final String currency;

    public CashHandoverJdbcAdapter(JdbcTemplate jdbc, WalletMoneyProperties money) {
        this.currency = money.currency();
        this.jdbc = jdbc;
    }

    @Override
    public boolean insert(CashHandover h) {
        return jdbc.update(CashHandoverSql.INSERT, h.id(), h.tenantId(), h.collectorUserId(), h.amount().value(), h.note(),
                h.status().name(), h.requestKey(), JdbcValues.ts(h.requestedAt()), h.decidedBy(), JdbcValues.ts(h.decidedAt()),
                h.decisionNote(), h.appCode(), h.journalId(), currency) == 1;
    }

    @Override
    public Optional<CashHandover> findByKey(String tenantId, String collectorUserId, String requestKey) {
        return jdbc.query(CashHandoverSql.BY_KEY, ROW, tenantId, collectorUserId, requestKey).stream().findFirst();
    }

    @Override
    public Optional<CashHandover> findById(String tenantId, UUID id) {
        return jdbc.query(CashHandoverSql.BY_ID, ROW, tenantId, id).stream().findFirst();
    }

    @Override
    public List<CashHandover> listByCollector(String tenantId, String collectorUserId, int limit) {
        return jdbc.query(CashHandoverSql.BY_COLLECTOR, ROW, tenantId, collectorUserId, limit);
    }

    @Override
    public List<CashHandover> listByStatus(String tenantId, CashHandoverStatus status, int limit) {
        return jdbc.query(CashHandoverSql.BY_STATUS, ROW, tenantId, status.name(), limit);
    }

    @Override
    public Money pendingTotal(String tenantId, String collectorUserId) {
        BigDecimal total = jdbc.queryForObject(CashHandoverSql.PENDING_TOTAL, BigDecimal.class, tenantId, collectorUserId);
        return Money.of(total == null ? BigDecimal.ZERO : total);
    }

    @Override
    public boolean decide(UUID id, CashHandoverStatus status, String decidedBy, Instant decidedAt, String decisionNote,
                          String appCode, UUID journalId) {
        return jdbc.update(CashHandoverSql.DECIDE, status.name(), decidedBy, JdbcValues.ts(decidedAt), decisionNote, appCode,
                journalId, id) == 1;
    }
}
