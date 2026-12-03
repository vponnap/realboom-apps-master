package com.rider.workflowservice.changerequest;

import com.rider.workflowservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Optional;

/**
 * Plain JDBC over {@code workflow_change_requests} (see workflow-schema.sql). Every state change is one conditional
 * UPDATE (it names the status it expects), so two callers racing on the same request can never both win.
 */
@Repository
@RequiredArgsConstructor
public class ChangeRequestRepository {

    private static final String COLUMNS = "id, subject_type, subject_id, title, summary, before_json, after_json, before_hash, "
            + "status, maker, maker_comment, checker, checker_comment, instance_id, flow_key, callback_url, previous_request_id, "
            + "created_at, decided_at, applied_at, apply_attempts, next_apply_at, apply_error, tenant_id";

    private static final RowMapper<ChangeRequest> MAPPER = (rs, row) -> new ChangeRequest(
            rs.getString("id"), rs.getString("subject_type"), rs.getString("subject_id"), rs.getString("title"),
            rs.getString("summary"), rs.getString("before_json"), rs.getString("after_json"), rs.getString("before_hash"),
            ChangeRequestStatus.valueOf(rs.getString("status")), rs.getString("maker"), rs.getString("maker_comment"),
            rs.getString("checker"), rs.getString("checker_comment"), rs.getString("instance_id"), rs.getString("flow_key"),
            rs.getString("callback_url"), rs.getString("previous_request_id"), toDate(rs.getTimestamp("created_at")),
            toDate(rs.getTimestamp("decided_at")), toDate(rs.getTimestamp("applied_at")), rs.getInt("apply_attempts"),
            toDate(rs.getTimestamp("next_apply_at")), rs.getString("apply_error"), rs.getString("tenant_id"));

    private final JdbcTemplate jdbc;

    /** A page of requests and the total number matching, newest first. */
    public record Page(List<ChangeRequest> items, long total) {
    }

    /**
     * Which requests a search returns; every field is optional. {@code ids} limits to those request ids when given;
     * {@code scope} limits to the organizations the caller may reach (null = not limited).
     */
    public record Query(ChangeRequestStatus status, String subjectType, String subjectId, String maker,
                        Collection<String> ids, TenantAccess.Scope scope) {
    }

    private static Date toDate(Timestamp timestamp) {
        return timestamp == null ? null : new Date(timestamp.getTime());
    }

    private static Timestamp ts(Date date) {
        return date == null ? null : new Timestamp(date.getTime());
    }

    public void insert(ChangeRequest r) {
        jdbc.update("INSERT INTO workflow_change_requests (" + COLUMNS + ") VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                r.id(), r.subjectType(), r.subjectId(), r.title(), r.summary(), r.beforeJson(), r.afterJson(), r.beforeHash(),
                r.status().name(), r.maker(), r.makerComment(), r.checker(), r.checkerComment(), r.instanceId(), r.flowKey(),
                r.callbackUrl(), r.previousRequestId(), ts(r.createdAt()), ts(r.decidedAt()), ts(r.appliedAt()),
                r.applyAttempts(), ts(r.nextApplyAt()), r.applyError(), r.tenantId());
    }

    public Optional<ChangeRequest> find(String id) {
        return jdbc.query("SELECT " + COLUMNS + " FROM workflow_change_requests WHERE id = ?", MAPPER, id).stream().findFirst();
    }

    public void delete(String id) {
        jdbc.update("DELETE FROM workflow_change_requests WHERE id = ?", id);
    }

    public void setInstanceId(String id, String instanceId) {
        jdbc.update("UPDATE workflow_change_requests SET instance_id = ? WHERE id = ?", instanceId, id);
    }

    /** Newest first; {@code page} is 0-based. */
    public Page search(Query query, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (query.status() != null) {
            where.append(" AND status = ?");
            args.add(query.status().name());
        }
        if (notBlank(query.subjectType())) {
            where.append(" AND subject_type = ?");
            args.add(query.subjectType().trim());
        }
        if (notBlank(query.subjectId())) {
            where.append(" AND subject_id = ?");
            args.add(query.subjectId().trim());
        }
        if (notBlank(query.maker())) {
            where.append(" AND maker = ?");
            args.add(query.maker().trim());
        }
        if (query.scope() != null && !query.scope().unrestricted()) {
            if (query.scope().hasTenant()) {
                where.append(" AND (tenant_id IS NULL OR tenant_id = ?)");
                args.add(query.scope().tenantId());
            } else {
                where.append(" AND tenant_id IS NULL");
            }
        }
        if (query.ids() != null) {
            if (query.ids().isEmpty()) {
                return new Page(List.of(), 0);
            }
            where.append(" AND id IN (").append(String.join(",", java.util.Collections.nCopies(query.ids().size(), "?"))).append(")");
            args.addAll(query.ids());
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM workflow_change_requests" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add((long) page * size);
        List<ChangeRequest> items = jdbc.query("SELECT " + COLUMNS + " FROM workflow_change_requests" + where
                + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?", MAPPER, pageArgs.toArray());
        return new Page(items, total == null ? 0 : total);
    }

    /** The flow keys that currently have a request waiting for a checker. */
    public List<String> pendingFlowKeys() {
        return jdbc.queryForList("SELECT DISTINCT flow_key FROM workflow_change_requests WHERE status = 'PENDING'", String.class);
    }

    /** Requests still waiting for a checker that have an instance, oldest first (to notice decisions made elsewhere). */
    public List<ChangeRequest> pending(int limit) {
        return jdbc.query("SELECT " + COLUMNS + " FROM workflow_change_requests WHERE status = 'PENDING' AND instance_id IS NOT NULL "
                + "ORDER BY created_at ASC LIMIT ?", MAPPER, limit);
    }

    /**
     * Records the decision, only while the request is still PENDING. False when it was not (someone decided or
     * withdrew first), so two checkers can never both decide.
     */
    public boolean decide(String id, ChangeRequestStatus status, String checker, String checkerComment, Date decidedAt) {
        return jdbc.update("UPDATE workflow_change_requests SET status = ?, checker = ?, checker_comment = ?, decided_at = ? "
                + "WHERE id = ? AND status = 'PENDING'", status.name(), checker, checkerComment, ts(decidedAt), id) == 1;
    }

    /**
     * Takes the request for one apply attempt: only an APPROVED or APPLY_FAILED request that is due (never tried, or
     * its retry time has come) and has attempts left. It counts the attempt and keeps the row to this caller until
     * {@code leaseUntil}, so another worker (or instance) skips it while the call is in flight. False = not taken.
     */
    public boolean claimForApply(String id, Date now, Date leaseUntil, int maxAttempts) {
        return jdbc.update("UPDATE workflow_change_requests SET apply_attempts = apply_attempts + 1, next_apply_at = ? "
                        + "WHERE id = ? AND status IN ('APPROVED', 'APPLY_FAILED') AND apply_attempts < ? "
                        + "AND (next_apply_at IS NULL OR next_apply_at <= ?)",
                ts(leaseUntil), id, maxAttempts, ts(now)) == 1;
    }

    /** The owner applied it. Only from APPROVED / APPLY_FAILED, so an APPLIED request is never touched again. */
    public boolean markApplied(String id, Date appliedAt) {
        return jdbc.update("UPDATE workflow_change_requests SET status = 'APPLIED', applied_at = ?, apply_error = NULL, next_apply_at = NULL "
                + "WHERE id = ? AND status IN ('APPROVED', 'APPLY_FAILED')", ts(appliedAt), id) == 1;
    }

    /** The owner says its current value no longer matches; nothing was applied and nothing will be retried. */
    public boolean markStale(String id, String reason) {
        return jdbc.update("UPDATE workflow_change_requests SET status = 'STALE', apply_error = ?, next_apply_at = NULL "
                + "WHERE id = ? AND status IN ('APPROVED', 'APPLY_FAILED')", reason, id) == 1;
    }

    /** The attempt failed: keeps the reason and the time of the next try (null = no more tries). */
    public boolean markApplyFailed(String id, String reason, Date nextAttemptAt) {
        return jdbc.update("UPDATE workflow_change_requests SET status = 'APPLY_FAILED', apply_error = ?, next_apply_at = ? "
                + "WHERE id = ? AND status IN ('APPROVED', 'APPLY_FAILED')", reason, ts(nextAttemptAt), id) == 1;
    }

    /** Ids of requests due for an apply attempt, oldest first. */
    public List<String> dueForApply(Date now, int maxAttempts, int limit) {
        return jdbc.queryForList("SELECT id FROM workflow_change_requests WHERE status IN ('APPROVED', 'APPLY_FAILED') "
                + "AND apply_attempts < ? AND (next_apply_at IS NULL OR next_apply_at <= ?) ORDER BY created_at ASC LIMIT ?",
                String.class, maxAttempts, ts(now), limit);
    }

    /** One recorded event of a request (an apply attempt's result). */
    public record Event(Date at, String type, String actor, String detail) {
    }

    /** Appends an event to a request's history. */
    public void addEvent(String requestId, String type, String actor, String detail) {
        jdbc.update("INSERT INTO workflow_change_request_events (id, request_id, event_at, type, actor, detail) VALUES (?,?,?,?,?,?)",
                java.util.UUID.randomUUID().toString(), requestId, new Timestamp(System.currentTimeMillis()), type, actor, detail);
    }

    /** The events of a request, oldest first. */
    public List<Event> events(String requestId) {
        return jdbc.query("SELECT event_at, type, actor, detail FROM workflow_change_request_events WHERE request_id = ? "
                        + "ORDER BY event_at ASC, id ASC",
                (rs, row) -> new Event(toDate(rs.getTimestamp("event_at")), rs.getString("type"), rs.getString("actor"),
                        rs.getString("detail")), requestId);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
