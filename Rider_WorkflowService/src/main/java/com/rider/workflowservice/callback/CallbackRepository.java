package com.rider.workflowservice.callback;

import com.rider.workflowservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.Date;
import java.util.List;
import java.util.Optional;

/**
 * Plain JDBC over {@code workflow_callbacks} (see workflow-schema.sql). Every state change is one conditional UPDATE, so
 * two workers (or instances) racing on the same row can never both win. {@link #insert} joins the caller's transaction,
 * which is what ties the saved callback to the completion of the process instance.
 */
@Repository
@RequiredArgsConstructor
public class CallbackRepository {

    private static final String COLUMNS = "id, instance_id, idempotency_key, callback_url, payload_json, status, attempts, "
            + "next_attempt_at, last_error, created_at, delivered_at, tenant_id";

    private static final RowMapper<CallbackRecord> MAPPER = (rs, row) -> new CallbackRecord(
            rs.getString("id"), rs.getString("instance_id"), rs.getString("idempotency_key"), rs.getString("callback_url"),
            rs.getString("payload_json"), rs.getString("status"), rs.getInt("attempts"), toDate(rs.getTimestamp("next_attempt_at")),
            rs.getString("last_error"), toDate(rs.getTimestamp("created_at")), toDate(rs.getTimestamp("delivered_at")),
            rs.getString("tenant_id"));

    private final JdbcTemplate jdbc;

    private static Date toDate(Timestamp timestamp) {
        return timestamp == null ? null : new Date(timestamp.getTime());
    }

    private static Timestamp ts(Date date) {
        return date == null ? null : new Timestamp(date.getTime());
    }

    public void insert(CallbackRecord r) {
        jdbc.update("INSERT INTO workflow_callbacks (" + COLUMNS + ") VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
                r.id(), r.instanceId(), r.idempotencyKey(), r.callbackUrl(), r.payloadJson(), r.status(), r.attempts(),
                ts(r.nextAttemptAt()), r.lastError(), ts(r.createdAt()), ts(r.deliveredAt()), r.tenantId());
    }

    public Optional<CallbackRecord> find(String id) {
        return jdbc.query("SELECT " + COLUMNS + " FROM workflow_callbacks WHERE id = ?", MAPPER, id).stream().findFirst();
    }

    public List<CallbackRecord> findByStatus(String status, int limit) {
        return jdbc.query("SELECT " + COLUMNS + " FROM workflow_callbacks WHERE status = ? ORDER BY created_at DESC LIMIT ?",
                MAPPER, status, limit);
    }

    /** As {@link #findByStatus(String, int)}, limited to the organizations in {@code scope}. */
    public List<CallbackRecord> findByStatus(String status, int limit, TenantAccess.Scope scope) {
        if (scope == null || scope.unrestricted()) {
            return findByStatus(status, limit);
        }
        if (scope.hasTenant()) {
            return jdbc.query("SELECT " + COLUMNS + " FROM workflow_callbacks WHERE status = ? AND (tenant_id IS NULL OR tenant_id = ?) "
                    + "ORDER BY created_at DESC LIMIT ?", MAPPER, status, scope.tenantId(), limit);
        }
        return jdbc.query("SELECT " + COLUMNS + " FROM workflow_callbacks WHERE status = ? AND tenant_id IS NULL "
                + "ORDER BY created_at DESC LIMIT ?", MAPPER, status, limit);
    }

    public List<CallbackRecord> findByInstance(String instanceId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM workflow_callbacks WHERE instance_id = ? ORDER BY created_at ASC",
                MAPPER, instanceId);
    }

    /**
     * Takes the row for one delivery attempt: only a PENDING row that is due (never tried, or its retry time has come)
     * and has attempts left. Counts the attempt and keeps the row to this caller until {@code leaseUntil}.
     */
    public boolean claim(String id, Date now, Date leaseUntil, int maxAttempts) {
        return jdbc.update("UPDATE workflow_callbacks SET attempts = attempts + 1, next_attempt_at = ? "
                        + "WHERE id = ? AND status = 'PENDING' AND attempts < ? AND (next_attempt_at IS NULL OR next_attempt_at <= ?)",
                ts(leaseUntil), id, maxAttempts, ts(now)) == 1;
    }

    public boolean markDelivered(String id, Date at) {
        return jdbc.update("UPDATE workflow_callbacks SET status = 'DELIVERED', delivered_at = ?, last_error = NULL, next_attempt_at = NULL "
                + "WHERE id = ? AND status = 'PENDING'", ts(at), id) == 1;
    }

    /** The attempt failed and more are allowed: keeps the reason and when to try next. */
    public boolean markRetry(String id, String error, Date nextAttemptAt) {
        return jdbc.update("UPDATE workflow_callbacks SET last_error = ?, next_attempt_at = ? WHERE id = ? AND status = 'PENDING'",
                error, ts(nextAttemptAt), id) == 1;
    }

    /** Out of attempts: the callback is now FAILED and stays visible there until someone acts on it. */
    public boolean markFailed(String id, String error) {
        return jdbc.update("UPDATE workflow_callbacks SET status = 'FAILED', last_error = ?, next_attempt_at = NULL "
                + "WHERE id = ? AND status = 'PENDING'", error, id) == 1;
    }

    /** Ids of PENDING callbacks due for an attempt, oldest first. */
    public List<String> dueIds(Date now, int maxAttempts, int limit) {
        return jdbc.queryForList("SELECT id FROM workflow_callbacks WHERE status = 'PENDING' AND attempts < ? "
                + "AND (next_attempt_at IS NULL OR next_attempt_at <= ?) ORDER BY created_at ASC LIMIT ?",
                String.class, maxAttempts, ts(now), limit);
    }

    /**
     * PENDING callbacks that used their last attempt but never recorded its outcome (the worker died mid-call), once the
     * claim has run out: they become FAILED instead of sitting PENDING forever. Returns how many were moved.
     */
    public int failAbandoned(Date now, int maxAttempts) {
        return jdbc.update("UPDATE workflow_callbacks SET status = 'FAILED', "
                + "last_error = COALESCE(last_error, 'Delivery did not finish: the service stopped mid-attempt'), next_attempt_at = NULL "
                + "WHERE status = 'PENDING' AND attempts >= ? AND next_attempt_at IS NOT NULL AND next_attempt_at <= ?",
                maxAttempts, ts(now));
    }
}
