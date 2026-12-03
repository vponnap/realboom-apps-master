package com.railcab.config.setting;

import java.time.Instant;

import com.railcab.config.setting.model.ChangeAction;
import com.railcab.config.setting.model.ScopeType;

/** Small value types shared by the change services. */
public final class ChangeModels {

    private ChangeModels() {
    }

    /** The admin making a change: the UAM user id and the bearer token to forward to the Workflow service. */
    public record Actor(String userId, String bearerToken) {
    }

    /** Result of asking for a change. */
    public record ChangeOutcome(Status status, Long version, String changeRequestId, Instant effectiveFrom) {

        /** How the change ended. */
        public enum Status {
            /** Applied and in force (version is set). */
            APPLIED,
            /** Stored for later; nothing in force yet. */
            SCHEDULED,
            /** Sent to maker-checker; nothing changed yet (changeRequestId is set). */
            PENDING_APPROVAL
        }
    }

    /**
     * Everything needed to apply one change in one transaction.
     *
     * @param expectedBeforeHash when not null, the current state must hash to this value (maker-checker apply)
     * @param changeRequestId    when not null, makes the apply idempotent
     * @param effectiveFrom      a future instant schedules the change, otherwise it applies now
     * @param tenantId           the organization whose value changes; null changes the shared value
     */
    public record ApplyCommand(String key, ScopeType scope, String scopeId, ChangeAction action, String newValue,
                               String reason, String maker, String checker, String changeRequestId,
                               Instant effectiveFrom, String expectedBeforeHash, String tenantId) {

        /** A change of the shared value. */
        public ApplyCommand(String key, ScopeType scope, String scopeId, ChangeAction action, String newValue,
                            String reason, String maker, String checker, String changeRequestId,
                            Instant effectiveFrom, String expectedBeforeHash) {
            this(key, scope, scopeId, action, newValue, reason, maker, checker, changeRequestId, effectiveFrom,
                    expectedBeforeHash, null);
        }
    }
}
