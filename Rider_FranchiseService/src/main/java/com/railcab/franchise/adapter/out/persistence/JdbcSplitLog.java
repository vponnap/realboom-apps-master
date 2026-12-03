package com.railcab.franchise.adapter.out.persistence;

import static com.railcab.franchise.adapter.out.persistence.SqlParams.tenant;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.commission.CommissionConstants;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.reconciliation.SplitLog;

/** {@link SplitLog} on {@code ledger_entry}, read only. Every query filters on the organization except the tenant scan. */
@Repository
class JdbcSplitLog implements SplitLog {

    private static final String SELECT = """
            select id, tenant_id, franchise_id, event_id, event_type, party, party_ref, amount, currency, plan_id, plan_version, posted_at,
                   reverses_entry_id
            from ledger_entry where tenant_id = :t and reverses_entry_id is null""";

    private static final RowMapper<LedgerEntry> ROW = (rs, n) -> new LedgerEntry(rs.getString("id"), rs.getString("tenant_id"),
            rs.getString("franchise_id"), rs.getString("event_id"), rs.getString("event_type"), CommissionParty.valueOf(rs.getString("party")),
            rs.getString("party_ref"), rs.getBigDecimal("amount"), rs.getString("currency"), rs.getString("plan_id"), rs.getInt("plan_version"),
            rs.getTimestamp("posted_at").toInstant(), rs.getString("reverses_entry_id"));

    private final NamedParameterJdbcTemplate jdbc;

    JdbcSplitLog(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<LedgerEntry> originalsPostedBetween(String tenantId, Instant from, Instant to, int limit) {
        return jdbc.query(SELECT + " and posted_at >= :from and posted_at < :to order by posted_at, id limit :limit",
                tenant(tenantId).addValue("from", Timestamp.from(from)).addValue("to", Timestamp.from(to)).addValue("limit", limit), ROW);
    }

    @Override
    public List<LedgerEntry> originalsOf(String tenantId, Collection<String> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return List.of();
        }
        return jdbc.query(SELECT + " and event_id in (:events) order by posted_at, id", tenant(tenantId).addValue("events", eventIds), ROW);
    }

    @Override
    public Set<String> reversed(String tenantId, Collection<String> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return Set.of();
        }
        List<String> reversalIds = new ArrayList<>();
        eventIds.forEach(id -> reversalIds.add(CommissionConstants.REVERSAL_EVENT_PREFIX + id));
        Set<String> out = new HashSet<>();
        jdbc.queryForList("select distinct event_id from ledger_entry where tenant_id = :t and event_id in (:events)",
                        tenant(tenantId).addValue("events", reversalIds), String.class)
                .forEach(id -> out.add(id.substring(CommissionConstants.REVERSAL_EVENT_PREFIX.length())));
        return out;
    }

    @Override
    public List<String> tenantsWithEntriesSince(Instant since, int limit) {
        return jdbc.queryForList("select distinct tenant_id from ledger_entry where posted_at >= :since order by tenant_id limit :limit",
                new MapSqlParameterSource("since", Timestamp.from(since)).addValue("limit", limit), String.class);
    }
}
