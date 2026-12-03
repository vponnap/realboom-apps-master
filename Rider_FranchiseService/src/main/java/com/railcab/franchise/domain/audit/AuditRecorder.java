package com.railcab.franchise.domain.audit;

/** Port that records a business change in the central audit trail. Never throws: auditing must not fail the action it records. */
public interface AuditRecorder {

    /**
     * A change to audit.
     *
     * @param action      UPPER_SNAKE name of what happened, for example FEE_SCHEDULE_CREATED
     * @param subjectType kind of thing changed, for example FEE_SCHEDULE
     * @param subjectId   its id
     * @param before      what it was (a record or map), null for a creation
     * @param after       what it is now, null for a deletion
     */
    record Change(String tenantId, String actorUserId, String action, String subjectType, String subjectId, Object before, Object after) {
    }

    void record(Change change);
}
