package com.railcab.ims.audit;

import java.util.List;

/**
 * Store-agnostic, append-only port. Deliberately has no update/delete method — matches FR-SEC-005
 * ("audit records cannot be modified or deleted by any application role, including administrators").
 */
public interface AuditEventRepository {
    AuditEvent append(AuditEvent event);

    List<AuditEvent> findBySubject(String subjectType, String subjectId);
}
