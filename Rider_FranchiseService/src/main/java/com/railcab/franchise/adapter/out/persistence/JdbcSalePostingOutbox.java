package com.railcab.franchise.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.commission.SaleOutboxStatus;
import com.railcab.franchise.domain.commission.SalePostingOutbox;
import com.railcab.franchise.domain.commission.WalletPosting;

/**
 * {@link SalePostingOutbox} on {@code sale_posting_outbox} (V28). Claims take a lease token with {@code for update skip locked}, the
 * same way the agent wallet allocations do, so several instances never deliver the same sale at once and a crashed instance's
 * claim runs out. Every statement that names one row filters on the organization.
 */
@Repository
class JdbcSalePostingOutbox implements SalePostingOutbox {

    /** Longest error text kept on a row (the column's size). */
    private static final int MAX_ERROR_LENGTH = 500;

    private static final RowMapper<QueuedSale> ROW = (rs, n) -> new QueuedSale(rs.getString("id"), rs.getString("tenant_id"),
            rs.getString("event_id"), rs.getString("app_code"), rs.getString("request_type"),
            WalletPosting.SaleSource.valueOf(rs.getString("source")), rs.getString("payer_user_id"), rs.getInt("attempts"),
            rs.getString("channel"));

    private final NamedParameterJdbcTemplate jdbc;

    JdbcSalePostingOutbox(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void enqueue(QueuedSale sale, Instant now) {
        jdbc.update("""
                insert into sale_posting_outbox (id, tenant_id, event_id, app_code, request_type, source, payer_user_id, channel, status,
                                                 attempts, next_attempt_at, created_at)
                values (:id, :t, :event, :app, :type, :source, :payer, :channel, :pending, 0, :now, :now)
                on conflict (tenant_id, event_id) do nothing""",
                new MapSqlParameterSource("id", sale.id()).addValue("t", sale.tenantId()).addValue("event", sale.eventId())
                        .addValue("app", sale.appCode()).addValue("type", sale.requestType()).addValue("source", sale.source().name())
                        .addValue("payer", sale.payerUserId()).addValue("channel", sale.channel()).addValue("pending", SaleOutboxStatus.PENDING.name())
                        .addValue("now", Timestamp.from(now)));
    }

    @Override
    public List<QueuedSale> claimDue(int max, Instant now, Duration lease) {
        String token = UUID.randomUUID().toString();
        jdbc.update("""
                update sale_posting_outbox set locked_until = :until, lock_token = :token
                where id in (select id from sale_posting_outbox
                             where status = :pending and next_attempt_at <= :now and (locked_until is null or locked_until < :now)
                             order by next_attempt_at, id limit :max for update skip locked)""",
                new MapSqlParameterSource("until", Timestamp.from(now.plus(lease))).addValue("token", token)
                        .addValue("pending", SaleOutboxStatus.PENDING.name()).addValue("now", Timestamp.from(now)).addValue("max", max));
        return jdbc.query("select * from sale_posting_outbox where lock_token = :token order by next_attempt_at, id",
                new MapSqlParameterSource("token", token), ROW);
    }

    @Override
    public void close(String tenantId, String eventId, SaleOutboxStatus status, Instant now, String reason) {
        jdbc.update("""
                update sale_posting_outbox set status = :status, delivered_at = :now, locked_until = null, lock_token = null,
                                               last_error = :reason
                where tenant_id = :t and event_id = :event and status = :pending""",
                new MapSqlParameterSource("status", status.name()).addValue("now", Timestamp.from(now)).addValue("reason", cut(reason))
                        .addValue("t", tenantId).addValue("event", eventId).addValue("pending", SaleOutboxStatus.PENDING.name()));
    }

    @Override
    public void retryLater(String tenantId, String id, int attempts, Instant nextAttemptAt, String error) {
        jdbc.update("""
                update sale_posting_outbox set attempts = :attempts, next_attempt_at = :next, last_error = :error,
                                               locked_until = null, lock_token = null
                where id = :id and tenant_id = :t""",
                new MapSqlParameterSource("attempts", attempts).addValue("next", Timestamp.from(nextAttemptAt))
                        .addValue("error", cut(error)).addValue("id", id).addValue("t", tenantId));
    }

    @Override
    public long pendingCount() {
        Long count = jdbc.queryForObject("select count(*) from sale_posting_outbox where status = :pending",
                new MapSqlParameterSource("pending", SaleOutboxStatus.PENDING.name()), Long.class);
        return count == null ? 0 : count;
    }

    private static String cut(String text) {
        return text != null && text.length() > MAX_ERROR_LENGTH ? text.substring(0, MAX_ERROR_LENGTH) : text;
    }
}
