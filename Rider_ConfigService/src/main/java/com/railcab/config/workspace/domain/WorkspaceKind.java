package com.railcab.config.workspace.domain;

/** What a workspace item is. */
public enum WorkspaceKind {
    /** A personal note: private to its owner. */
    NOTE,
    /** A personal to-do with an optional due date and reminder: private to its owner. */
    TODO,
    /** A team task: shared, optionally assigned to a colleague, with priority and due date. */
    TASK,
    /** A comment on a record (a profile, an agent, a report ...): shared, found by the record's type and id. */
    RECORD_NOTE,
    /** A shift-handover note: shared, newest first. */
    HANDOVER;

    /** True for the kinds only their owner sees. */
    public boolean isPrivate() {
        return this == NOTE || this == TODO;
    }

    /** True for the kinds that can be ticked off. */
    public boolean hasStatus() {
        return this == TODO || this == TASK;
    }
}
