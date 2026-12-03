package com.railcab.wallet.adapter.out.persistence.jdbc;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.wallet.adapter.out.persistence.JdbcValues;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.PeriodClose;
import com.railcab.wallet.domain.model.PeriodSummaryRow;
import com.railcab.wallet.domain.port.PeriodCloseRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** PostgreSQL adapter of {@link PeriodCloseRepository}. The summary is kept as JSON next to the close. */
@Component
public class PeriodCloseJdbcAdapter implements PeriodCloseRepository {

    private static final TypeReference<List<Map<String, Object>>> ROWS = new TypeReference<>() {
    };

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public PeriodCloseJdbcAdapter(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public boolean insert(PeriodClose c) {
        List<Map<String, Object>> rows = c.summary().stream().map(r -> Map.<String, Object>of("appCode", r.appCode(),
                "journalType", r.journalType(), "count", r.count(), "total", r.total().value().toPlainString())).toList();
        try {
            return jdbc.update("INSERT INTO wallet_period_close (id, tenant_id, period_end, closed_by, closed_at, note, summary) "
                            + "VALUES (?,?,?,?,?,?, ?::jsonb) ON CONFLICT (tenant_id, period_end) DO NOTHING",
                    c.id(), c.tenantId(), c.periodEnd(), c.closedBy(), JdbcValues.ts(c.closedAt()), c.note(), json.writeValueAsString(rows)) == 1;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot store the period summary", e);
        }
    }

    @Override
    public List<PeriodClose> list(String tenantId, int limit) {
        return jdbc.query("SELECT id, tenant_id, period_end, closed_by, closed_at, note, summary::text AS summary FROM wallet_period_close "
                + "WHERE tenant_id = ? ORDER BY period_end DESC LIMIT ?", (rs, n) -> new PeriodClose(JdbcValues.uuid(rs, "id"),
                rs.getString("tenant_id"), rs.getObject("period_end", LocalDate.class), rs.getString("closed_by"),
                JdbcValues.instant(rs, "closed_at"), rs.getString("note"), parse(rs.getString("summary"))), tenantId, limit);
    }

    private List<PeriodSummaryRow> parse(String text) {
        try {
            return json.readValue(text, ROWS).stream().map(m -> new PeriodSummaryRow((String) m.get("appCode"), (String) m.get("journalType"),
                    ((Number) m.get("count")).longValue(), Money.of(new java.math.BigDecimal((String) m.get("total"))))).toList();
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot read the period summary", e);
        }
    }

    @Override
    public Optional<LocalDate> latestPeriodEnd(String tenantId) {
        return jdbc.query("SELECT MAX(period_end) AS d FROM wallet_period_close WHERE tenant_id = ?",
                (rs, n) -> rs.getObject("d", LocalDate.class), tenantId).stream().filter(java.util.Objects::nonNull).findFirst();
    }

    @Override
    public List<PeriodSummaryRow> summarise(String tenantId, Instant from, Instant to) {
        return jdbc.query("SELECT app_code, journal_type, COUNT(*) AS n, COALESCE(SUM(total_amount), 0) AS total FROM journal "
                        + "WHERE tenant_id = ? AND (?::timestamptz IS NULL OR posted_at >= ?) AND posted_at < ? "
                        + "GROUP BY app_code, journal_type ORDER BY app_code, journal_type",
                (rs, n) -> new PeriodSummaryRow(rs.getString("app_code"), rs.getString("journal_type"), rs.getLong("n"),
                        Money.of(rs.getBigDecimal("total"))),
                tenantId, JdbcValues.ts(from), JdbcValues.ts(from), JdbcValues.ts(to));
    }
}
