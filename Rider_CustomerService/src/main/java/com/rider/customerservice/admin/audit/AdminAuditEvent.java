package com.rider.customerservice.admin.audit;

import java.time.Instant;
import java.util.Map;

/**
 * One staff business action with before/after state.
 *
 * @param action        stable action code, e.g. {@code CUSTOMER_BLOCK}
 * @param actorUserId   staff user id from the token
 * @param actorRole     role claim of the token
 * @param entityId      id of the customer acted on
 * @param httpMethod    HTTP method of the triggering call
 * @param pathTemplate  path template (never the concrete id)
 * @param occurredAt    when the change was made
 * @param correlationId correlation id of the request, may be null
 * @param details       non-secret attributes (reason, before/after status, suspendedUntil)
 * @param tenantId      organization of the customer acted on (or of the acting caller); null when there is none
 */
public record AdminAuditEvent(String action, String actorUserId, String actorRole, String entityId,
                              String httpMethod, String pathTemplate, Instant occurredAt, String correlationId,
                              Map<String, Object> details, String tenantId) {

    /** An event not tied to an organization. */
    public AdminAuditEvent(String action, String actorUserId, String actorRole, String entityId, String httpMethod,
                           String pathTemplate, Instant occurredAt, String correlationId, Map<String, Object> details) {
        this(action, actorUserId, actorRole, entityId, httpMethod, pathTemplate, occurredAt, correlationId, details, null);
    }
}
