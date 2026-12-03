package com.railcab.ims.audit;

import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §4.1 {@code AuditEvent} — "Append-only record of who changed what, when, and why."
 * FR-SEC-005/006: written for every state change; never updated or deleted by any application
 * role (enforced simply by there being no update/delete method on {@link AuditEventRepository}).
 *
 * <p>Scope note: this is the audit *trail* (what happened). The full SEC module — RBAC, scopes,
 * segregation-of-duties, electronic signatures (§5.14, §12.3) — is a later phase; this only
 * captures the seven ALCOA-ish attributes FR-SEC-006 names.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditEvent {
    private String id;
    private Instant occurredAt;
    private String actorId;
    /** e.g. "Item", "Location", "MovementSet". */
    private String subjectType;
    private String subjectId;
    /** e.g. "SUBMIT", "APPROVE", "POST", "BLOCK". */
    private String action;
    private String beforeValue;
    private String afterValue;
    private String reason;
    private String correlationId;
}
