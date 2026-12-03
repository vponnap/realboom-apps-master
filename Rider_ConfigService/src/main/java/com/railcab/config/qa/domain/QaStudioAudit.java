package com.railcab.config.qa.domain;

/** Port for the domain audit events of the Test Case Studio. Best effort: a failure here never fails the change itself. */
public interface QaStudioAudit {

    /** What happened to a studio case. */
    enum Action {
        CREATED, UPDATED, ENABLED, DISABLED, DELETED
    }

    /**
     * Records one change with the case as it was and as it is.
     *
     * @param action what happened
     * @param userId who did it (from the token)
     * @param before the case before the change, null for a creation
     * @param after  the case after the change, null for a deletion
     */
    void record(Action action, String userId, QaStudioCase before, QaStudioCase after);
}
