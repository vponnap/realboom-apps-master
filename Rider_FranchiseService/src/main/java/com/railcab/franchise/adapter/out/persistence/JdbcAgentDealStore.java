package com.railcab.franchise.adapter.out.persistence;

import static com.railcab.franchise.adapter.out.persistence.SqlParams.now;
import static com.railcab.franchise.adapter.out.persistence.SqlParams.tenant;

import java.sql.Date;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.deal.AgentDeal;
import com.railcab.franchise.domain.deal.AgentDealStore;
import com.railcab.franchise.domain.deal.PayoutCycle;

/** The agent deals in {@code agent_deal}. Every query filters on the organization; writes run in the caller's transaction. */
@Repository
class JdbcAgentDealStore implements AgentDealStore {

    private static final String COLUMNS = """
            id, tenant_id, franchise_id, application_code, agent_user_id, deal_version, rate_bp, minimum_payout_amount, payout_fee_amount,
            payout_cycle, currency, effective_from, notice_days, announced_by, announced_at""";
    private static final RowMapper<AgentDeal> MAPPER = (rs, i) -> new AgentDeal(rs.getString("id"), rs.getString("tenant_id"),
            rs.getString("franchise_id"), rs.getString("application_code"), rs.getString("agent_user_id"), rs.getInt("deal_version"),
            rs.getInt("rate_bp"), rs.getBigDecimal("minimum_payout_amount"), rs.getBigDecimal("payout_fee_amount"),
            PayoutCycle.valueOf(rs.getString("payout_cycle")), rs.getString("currency"), rs.getDate("effective_from").toLocalDate(),
            rs.getInt("notice_days"), rs.getString("announced_by"), rs.getTimestamp("announced_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    JdbcAgentDealStore(NamedParameterJdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public void lock(String tenantId, String franchiseId) {
        jdbc.query("select id from franchise where tenant_id = :t and id = :f for update", tenant(tenantId).addValue("f", franchiseId),
                (rs, i) -> rs.getString(1));
    }

    @Override
    public List<AgentDeal> history(String tenantId, String franchiseId, String applicationCode, String agentUserId) {
        return jdbc.query("select " + COLUMNS + """
                 from agent_deal where tenant_id = :t and franchise_id = :f and application_code = :a and agent_user_id = :u
                order by effective_from, deal_version""", key(tenantId, franchiseId, applicationCode, agentUserId), MAPPER);
    }

    @Override
    public List<AgentDeal> forAgent(String tenantId, String agentUserId) {
        return jdbc.query("select " + COLUMNS + " from agent_deal where tenant_id = :t and agent_user_id = :u"
                + " order by franchise_id, application_code, effective_from, deal_version", tenant(tenantId).addValue("u", agentUserId), MAPPER);
    }

    @Override
    public List<AgentDeal> deletePending(String tenantId, String franchiseId, String applicationCode, String agentUserId, LocalDate today) {
        MapSqlParameterSource p = key(tenantId, franchiseId, applicationCode, agentUserId).addValue("today", Date.valueOf(today));
        return jdbc.query("""
                delete from agent_deal where tenant_id = :t and franchise_id = :f and application_code = :a and agent_user_id = :u
                    and effective_from > :today returning """ + " " + COLUMNS, p, MAPPER);
    }

    @Override
    public AgentDeal insert(AgentDeal d) {
        MapSqlParameterSource p = key(d.tenantId(), d.franchiseId(), d.applicationCode(), d.agentUserId()).addValue("id", d.id())
                .addValue("rate", d.rateBp()).addValue("min", d.minimumPayoutAmount()).addValue("fee", d.payoutFeeAmount())
                .addValue("cycle", d.payoutCycle().name()).addValue("currency", d.currency()).addValue("from", Date.valueOf(d.effectiveFrom()))
                .addValue("notice", d.noticeDays()).addValue("by", d.announcedBy()).addValue("at", now(clock));
        return jdbc.queryForObject("""
                insert into agent_deal (id, tenant_id, franchise_id, application_code, agent_user_id, deal_version, rate_bp, minimum_payout_amount,
                    payout_fee_amount, payout_cycle, currency, effective_from, notice_days, announced_by, announced_at)
                values (:id, :t, :f, :a, :u, (select coalesce(max(deal_version), 0) + 1 from agent_deal
                    where tenant_id = :t and franchise_id = :f and application_code = :a and agent_user_id = :u),
                    :rate, :min, :fee, :cycle, :currency, :from, :notice, :by, :at)
                returning """ + " " + COLUMNS, p, MAPPER);
    }

    private static MapSqlParameterSource key(String tenantId, String franchiseId, String applicationCode, String agentUserId) {
        return tenant(tenantId).addValue("f", franchiseId).addValue("a", applicationCode).addValue("u", agentUserId);
    }
}
