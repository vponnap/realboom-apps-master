package com.railcab.franchise.adapter.out.persistence;

import static com.railcab.franchise.adapter.out.persistence.SqlParams.now;
import static com.railcab.franchise.adapter.out.persistence.SqlParams.tenant;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.payout.PayoutRequest;
import com.railcab.franchise.domain.payout.PayoutRequestStore;
import com.railcab.franchise.domain.payout.PayoutStatus;

/** Payout requests in {@code payout_request}. Every query filters on the organization. */
@Repository
class JdbcPayoutRequestStore implements PayoutRequestStore {

    private static final String COLUMNS = """
            id, franchise_id, party, party_user_id, amount, currency, fee_net, fee_gst, fee_gross, payable, status, requested_by, approved_by,
            decided_at, decision_note, rule_id, rule_version, gateway_ref, failure_reason, created_at, version""";

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    JdbcPayoutRequestStore(NamedParameterJdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public PayoutRequest insert(PayoutRequest r) {
        jdbc.update("""
                insert into payout_request (id, tenant_id, franchise_id, party, party_user_id, amount, currency, fee_net, fee_gst, fee_gross,
                    payable, status, requested_by, rule_id, rule_version, version, created_at, updated_at)
                values (:id, :t, :franchise, :party, :user, :amount, :currency, :feeNet, :feeGst, :feeGross, :payable, :status, :by, :rule,
                    :ruleVersion, 0, :now, :now)""",
                tenant(r.tenantId()).addValue("id", r.id()).addValue("franchise", r.franchiseId()).addValue("party", r.party().name())
                        .addValue("user", r.partyUserId()).addValue("amount", r.amount()).addValue("currency", r.currency())
                        .addValue("feeNet", r.feeNet()).addValue("feeGst", r.feeGst()).addValue("feeGross", r.feeGross())
                        .addValue("payable", r.payable()).addValue("status", PayoutStatus.REQUESTED.name()).addValue("by", r.requestedBy())
                        .addValue("rule", r.ruleId()).addValue("ruleVersion", r.ruleVersion()).addValue("now", now(clock)));
        return find(r.tenantId(), r.id()).orElseThrow();
    }

    @Override
    public Optional<PayoutRequest> find(String tenantId, String id) {
        return jdbc.query("select " + COLUMNS + " from payout_request where tenant_id = :t and id = :id", tenant(tenantId).addValue("id", id),
                mapper(tenantId)).stream().findFirst();
    }

    @Override
    public boolean decide(String tenantId, String id, PayoutStatus decision, String decidedBy, String note, Instant at) {
        return jdbc.update("""
                update payout_request set status = :decision, approved_by = :by, decided_at = :at, decision_note = :note,
                    version = version + 1, updated_at = :at
                where tenant_id = :t and id = :id and status = :requested""",
                tenant(tenantId).addValue("id", id).addValue("decision", decision.name()).addValue("by", decidedBy)
                        .addValue("at", Timestamp.from(at)).addValue("note", note).addValue("requested", PayoutStatus.REQUESTED.name())) > 0;
    }

    @Override
    public Paging.Result<PayoutRequest> list(String tenantId, Filter filter, Paging.Query page) {
        MapSqlParameterSource params = tenant(tenantId);
        StringBuilder where = new StringBuilder(" where tenant_id = :t");
        if (filter.status() != null) {
            where.append(" and status = :fStatus");
            params.addValue("fStatus", filter.status().name());
        }
        if (filter.franchiseId() != null && !filter.franchiseId().isBlank()) {
            where.append(" and franchise_id = :fFranchise");
            params.addValue("fFranchise", filter.franchiseId());
        }
        if (filter.partyUserId() != null && !filter.partyUserId().isBlank()) {
            where.append(" and party_user_id = :fUser");
            params.addValue("fUser", filter.partyUserId());
        }
        Long total = jdbc.queryForObject("select count(*) from payout_request" + where, params, Long.class);
        List<PayoutRequest> items = jdbc.query("select " + COLUMNS + " from payout_request" + where + " order by created_at desc, id limit :size offset :off",
                params.addValue("size", page.size()).addValue("off", page.offset()), mapper(tenantId));
        return new Paging.Result<>(items, page.page(), page.size(), total == null ? 0 : total);
    }

    @Override
    public BigDecimal reservedTotal(String tenantId, String franchiseId, CommissionParty party, String partyUserId, String currency) {
        BigDecimal sum = jdbc.queryForObject("""
                select coalesce(sum(amount), 0) from payout_request
                where tenant_id = :t and franchise_id = :franchise and party = :party and party_user_id = :user and currency = :currency
                  and status in ('REQUESTED', 'APPROVED')""",
                tenant(tenantId).addValue("franchise", franchiseId).addValue("party", party.name()).addValue("user", partyUserId)
                        .addValue("currency", currency), BigDecimal.class);
        return sum == null ? BigDecimal.ZERO : sum;
    }

    @Override
    public void lockPerson(String tenantId, String franchiseId, String partyUserId) {
        jdbc.queryForObject("select pg_advisory_xact_lock(hashtext(:key))::text",
                new MapSqlParameterSource("key", "payout|" + tenantId + '|' + franchiseId + '|' + partyUserId), String.class);
    }

    private static RowMapper<PayoutRequest> mapper(String tenantId) {
        return (rs, row) -> new PayoutRequest(rs.getString("id"), tenantId, rs.getString("franchise_id"),
                CommissionParty.valueOf(rs.getString("party")), rs.getString("party_user_id"), rs.getBigDecimal("amount"),
                rs.getString("currency"), rs.getBigDecimal("fee_net"), rs.getBigDecimal("fee_gst"), rs.getBigDecimal("fee_gross"),
                rs.getBigDecimal("payable"), PayoutStatus.valueOf(rs.getString("status")), rs.getString("requested_by"),
                rs.getString("approved_by"), rs.getTimestamp("decided_at") == null ? null : rs.getTimestamp("decided_at").toInstant(),
                rs.getString("decision_note"), rs.getString("rule_id"), (Integer) rs.getObject("rule_version"), rs.getString("gateway_ref"),
                rs.getString("failure_reason"), rs.getTimestamp("created_at").toInstant(), rs.getLong("version"));
    }
}
