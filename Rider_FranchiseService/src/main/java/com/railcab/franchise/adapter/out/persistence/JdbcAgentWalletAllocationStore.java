package com.railcab.franchise.adapter.out.persistence;

import com.railcab.franchise.domain.wallet.AgentWalletAllocationStore;
import com.railcab.franchise.domain.wallet.AgentWalletConstants;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * {@link AgentWalletAllocationStore} on {@code agent_wallet_allocation}. {@link #record} joins the caller's transaction, so the
 * allocation is stored together with the membership it belongs to. Claims use a lease token, the same way the audit outbox
 * does, so two instances never deliver the same allocation at once. Every statement filters on the organization where it
 * names one row.
 */
@Repository
class JdbcAgentWalletAllocationStore implements AgentWalletAllocationStore {

    private static final RowMapper<Allocation> ROW = (rs, n) -> new Allocation(rs.getString("id"), rs.getString("tenant_id"),
            rs.getString("franchise_id"), rs.getString("member_id"), rs.getString("agent_user_id"), rs.getString("application_code"),
            rs.getBigDecimal("amount"), rs.getString("currency"), rs.getInt("attempts"));

    private final NamedParameterJdbcTemplate jdbc;

    JdbcAgentWalletAllocationStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void record(Allocation a, Instant now) {
        jdbc.update("""
                insert into agent_wallet_allocation (id, tenant_id, franchise_id, member_id, agent_user_id, application_code, amount, currency,
                                                     status, attempts, next_attempt_at, created_at)
                values (:id, :t, :franchise, :member, :user, :app, :amount, :currency, :pending, 0, :now, :now)
                on conflict (tenant_id, member_id) do nothing""",
                new MapSqlParameterSource("id", a.id()).addValue("t", a.tenantId()).addValue("franchise", a.franchiseId())
                        .addValue("member", a.memberId()).addValue("user", a.agentUserId()).addValue("app", a.applicationCode())
                        .addValue("amount", a.amount()).addValue("currency", a.currency())
                        .addValue("pending", AgentWalletConstants.STATUS_PENDING).addValue("now", Timestamp.from(now)));
    }

    @Override
    public List<Allocation> claimDue(int max, Instant now, Duration lease) {
        Timestamp nowTs = Timestamp.from(now);
        String token = UUID.randomUUID().toString();
        jdbc.update("""
                update agent_wallet_allocation set locked_until = :until, lock_token = :token
                where id in (select id from agent_wallet_allocation
                             where status = :pending and next_attempt_at <= :now and (locked_until is null or locked_until < :now)
                             order by next_attempt_at, id limit :max for update skip locked)""",
                new MapSqlParameterSource("until", Timestamp.from(now.plus(lease))).addValue("token", token)
                        .addValue("pending", AgentWalletConstants.STATUS_PENDING).addValue("now", nowTs).addValue("max", max));
        return jdbc.query("select * from agent_wallet_allocation where lock_token = :token order by next_attempt_at, id",
                new MapSqlParameterSource("token", token), ROW);
    }

    @Override
    public void markCredited(String tenantId, String id, Instant now) {
        jdbc.update("""
                update agent_wallet_allocation set status = :credited, credited_at = :now, locked_until = null, lock_token = null,
                                                   last_error = null
                where id = :id and tenant_id = :t""",
                new MapSqlParameterSource("credited", AgentWalletConstants.STATUS_CREDITED).addValue("now", Timestamp.from(now))
                        .addValue("id", id).addValue("t", tenantId));
    }

    @Override
    public void retryLater(String tenantId, String id, int attempts, Instant nextAttemptAt, String error) {
        String reason = error != null && error.length() > AgentWalletConstants.MAX_ERROR_LENGTH
                ? error.substring(0, AgentWalletConstants.MAX_ERROR_LENGTH) : error;
        jdbc.update("""
                update agent_wallet_allocation set attempts = :attempts, next_attempt_at = :next, last_error = :error,
                                                   locked_until = null, lock_token = null
                where id = :id and tenant_id = :t""",
                new MapSqlParameterSource("attempts", attempts).addValue("next", Timestamp.from(nextAttemptAt))
                        .addValue("error", reason).addValue("id", id).addValue("t", tenantId));
    }
}
