package com.railcab.ims.audit;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * §12.1 SOX-03 / §12.3 CFR-09: read access to the immutable audit trail — "Complete, immutable
 * audit trail of every inventory transaction with actor and reason" and "Copies of records can be
 * produced in human-readable and electronic form for inspection." This was a documented gap in
 * earlier phases (the trail was written from day one but never exposed for query) — closing it
 * here also partially serves GDPR-05 ("privileged reads of personal data raise audit events" —
 * this endpoint is itself the kind of privileged read that would need its own audit entry in a
 * later phase; reading the trail is not yet self-auditing).
 *
 * <p>Scope note: no RBAC scope check gates this endpoint yet (SEC's permission engine exists but
 * isn't retrofitted onto existing controllers — see {@code security.rbac.RbacService}'s class
 * comment); any authenticated caller can read the full trail today.
 */
@RestController
public class AuditEventController {

    private final AuditEventRepository repository;

    public AuditEventController(AuditEventRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/v1/audit-events")
    public List<AuditEvent> findBySubject(@RequestParam String subjectType, @RequestParam String subjectId) {
        return repository.findBySubject(subjectType, subjectId);
    }
}
