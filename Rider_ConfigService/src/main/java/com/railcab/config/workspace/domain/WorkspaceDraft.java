package com.railcab.config.workspace.domain;

import java.time.Instant;

/**
 * What a caller sends to create or edit an item. Blank text counts as absent; {@link WorkspaceRules#normalize} checks and
 * cleans it for the kind.
 *
 * @param kind       what the item is (ignored when editing: the kind of an item never changes)
 * @param title      short text
 * @param body       longer text
 * @param assigneeId user a task is assigned to
 * @param priority   urgency; NORMAL when absent
 * @param dueAt      when it is due
 * @param remindAt   when to remind
 * @param refType    type of the record a record note is about
 * @param refId      id of that record
 */
public record WorkspaceDraft(
        WorkspaceKind kind,
        String title,
        String body,
        String assigneeId,
        WorkspacePriority priority,
        Instant dueAt,
        Instant remindAt,
        String refType,
        String refId) {
}
