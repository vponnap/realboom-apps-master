package com.railcab.franchise.adapter.out.persistence;

import static com.railcab.franchise.adapter.out.persistence.SqlParams.tenant;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.commission.LedgerStore;

/**
 * The commission ledger in {@code ledger_entry}. Append-only: there is no update or delete here, and the table refuses both.
 * Every query filters on the organization.
 */
@Repository
class JdbcLedgerStore implements LedgerStore {

    private static final String SELECT = """
            select id, franchise_id, event_id, event_type, party, party_ref, amount, currency, plan_id, plan_version, posted_at, reverses_entry_id
            from ledger_entry where tenant_id = :t and event_id = :event""";

    private final NamedParameterJdbcTemplate jdbc;

    JdbcLedgerStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean append(LedgerEntry entry) {
        return jdbc.update("""
                insert into ledger_entry (id, tenant_id, franchise_id, operator_type, event_id, event_type, party, party_ref, amount, currency, plan_id,
                                          plan_version, posted_at, reverses_entry_id)
                values (:id, :t, :franchise, :operator, :event, :type, :party, :ref, :amount, :currency, :plan, :planVersion, :postedAt, :reverses)
                on conflict (tenant_id, event_id, party, party_ref) do nothing""",
                tenant(entry.tenantId()).addValue("id", entry.id()).addValue("franchise", entry.franchiseId())
                        .addValue("operator", entry.operatorType().name()).addValue("event", entry.eventId())
                        .addValue("type", entry.eventType()).addValue("party", entry.party().name()).addValue("ref", entry.partyRef())
                        .addValue("amount", entry.amount()).addValue("currency", entry.currency()).addValue("plan", entry.planId())
                        .addValue("planVersion", entry.planVersion()).addValue("postedAt", Timestamp.from(entry.postedAt()))
                        .addValue("reverses", entry.reversesEntryId())) > 0;
    }

    @Override
    public List<LedgerEntry> originalsOfEvent(String tenantId, String eventId) {
        return jdbc.query(SELECT + " and reverses_entry_id is null order by posted_at, party", tenant(tenantId).addValue("event", eventId), mapper(tenantId));
    }

    @Override
    public List<LedgerEntry> entriesOfEvent(String tenantId, String eventId) {
        return jdbc.query(SELECT + " order by posted_at, party", tenant(tenantId).addValue("event", eventId), mapper(tenantId));
    }

    @Override
    public List<LedgerEntry> reversalsOf(String tenantId, java.util.Collection<String> originalEntryIds) {
        if (originalEntryIds == null || originalEntryIds.isEmpty()) {
            return List.of();
        }
        return jdbc.query("""
                select id, franchise_id, event_id, event_type, party, party_ref, amount, currency, plan_id, plan_version, posted_at, reverses_entry_id
                from ledger_entry where tenant_id = :t and reverses_entry_id in (:ids) order by posted_at, party""",
                tenant(tenantId).addValue("ids", originalEntryIds), mapper(tenantId));
    }

    @Override
    public Map<CommissionParty, BigDecimal> totalsByParty(String tenantId, String franchiseId) {
        Map<CommissionParty, BigDecimal> totals = new EnumMap<>(CommissionParty.class);
        jdbc.query("select party, sum(amount) as total from ledger_entry where tenant_id = :t and franchise_id = :franchise group by party",
                tenant(tenantId).addValue("franchise", franchiseId),
                rs -> {
                    totals.put(CommissionParty.valueOf(rs.getString("party")), rs.getBigDecimal("total"));
                });
        return totals;
    }


    @Override
    public Paging.Result<LedgerEntry> search(String tenantId, Filter filter, Paging.Query page) {
        MapSqlParameterSource params = tenant(tenantId);
        String where = " where tenant_id = :t" + conditions(filter, params);
        Long total = jdbc.queryForObject("select count(*) from ledger_entry" + where, params, Long.class);
        List<LedgerEntry> items = jdbc.query("""
                select id, franchise_id, event_id, event_type, party, party_ref, amount, currency, plan_id, plan_version, posted_at, reverses_entry_id
                from ledger_entry""" + where + " order by posted_at desc, id limit :size offset :off",
                params.addValue("size", page.size()).addValue("off", page.offset()), mapper(tenantId));
        return new Paging.Result<>(items, page.page(), page.size(), total == null ? 0 : total);
    }

    @Override
    public List<PartyTotal> totals(String tenantId, Filter filter) {
        MapSqlParameterSource params = tenant(tenantId);
        return jdbc.query("select currency, party, sum(amount) as total, count(*) as entries from ledger_entry where tenant_id = :t"
                + conditions(filter, params) + " group by currency, party order by currency, party", params,
                (rs, row) -> new PartyTotal(rs.getString("currency"), CommissionParty.valueOf(rs.getString("party")),
                        rs.getBigDecimal("total"), rs.getLong("entries")));
    }

    @Override
    public BigDecimal balance(String tenantId, String franchiseId, CommissionParty party, String partyRef, String currency) {
        BigDecimal sum = jdbc.queryForObject("""
                select coalesce(sum(amount), 0) from ledger_entry
                where tenant_id = :t and franchise_id = :franchise and party = :party and party_ref = :ref and currency = :currency""",
                tenant(tenantId).addValue("franchise", franchiseId).addValue("party", party.name()).addValue("ref", partyRef)
                        .addValue("currency", currency), BigDecimal.class);
        return sum == null ? BigDecimal.ZERO : sum;
    }

    /** The optional conditions of a filter, with their parameters. */
    private static String conditions(Filter filter, MapSqlParameterSource params) {
        StringBuilder sql = new StringBuilder();
        if (filter == null) {
            return "";
        }
        if (filter.franchiseId() != null && !filter.franchiseId().isBlank()) {
            sql.append(" and franchise_id = :fFranchise");
            params.addValue("fFranchise", filter.franchiseId());
        }
        if (filter.party() != null) {
            sql.append(" and party = :fParty");
            params.addValue("fParty", filter.party().name());
        }
        if (filter.partyRef() != null && !filter.partyRef().isBlank()) {
            sql.append(" and party_ref = :fRef");
            params.addValue("fRef", filter.partyRef());
        }
        if (filter.eventType() != null && !filter.eventType().isBlank()) {
            sql.append(" and event_type = :fType");
            params.addValue("fType", filter.eventType());
        }
        if (filter.from() != null) {
            sql.append(" and posted_at >= :fFrom");
            params.addValue("fFrom", Timestamp.from(filter.from()));
        }
        if (filter.to() != null) {
            sql.append(" and posted_at < :fTo");
            params.addValue("fTo", Timestamp.from(filter.to()));
        }
        return sql.toString();
    }

    private static RowMapper<LedgerEntry> mapper(String tenantId) {
        return (rs, row) -> new LedgerEntry(rs.getString("id"), tenantId, rs.getString("franchise_id"), rs.getString("event_id"),
                rs.getString("event_type"), CommissionParty.valueOf(rs.getString("party")), rs.getString("party_ref"),
                rs.getBigDecimal("amount"), rs.getString("currency"), rs.getString("plan_id"), rs.getInt("plan_version"),
                rs.getTimestamp("posted_at").toInstant(), rs.getString("reverses_entry_id"));
    }
}
