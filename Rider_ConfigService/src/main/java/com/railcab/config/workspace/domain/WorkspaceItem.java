package com.railcab.config.workspace.domain;

import java.time.Instant;

/**
 * One note, to-do, task, record note or handover note of an organization. Immutable: a change makes a new item.
 *
 * @param id          item id
 * @param tenantId    organization that owns the item; every read and write is limited to it
 * @param kind        what the item is
 * @param title       short text (required for notes, to-dos and tasks)
 * @param body        longer text
 * @param ownerId     user who created it
 * @param assigneeId  user a task is assigned to, or null
 * @param visibility  who sees it
 * @param status      OPEN or DONE (always OPEN for kinds that cannot be ticked off)
 * @param priority    urgency
 * @param dueAt       when it is due, or null
 * @param remindAt    when to remind, or null
 * @param refType     type of the record a record note is about, or null
 * @param refId       id of that record, or null
 * @param createdAt   creation time
 * @param updatedAt   last change
 * @param completedAt when it was ticked off, or null while open
 */
public record WorkspaceItem(
        String id,
        String tenantId,
        WorkspaceKind kind,
        String title,
        String body,
        String ownerId,
        String assigneeId,
        WorkspaceVisibility visibility,
        WorkspaceStatus status,
        WorkspacePriority priority,
        Instant dueAt,
        Instant remindAt,
        String refType,
        String refId,
        Instant createdAt,
        Instant updatedAt,
        Instant completedAt) {

    /** The item with another status; ticking off stamps the time, re-opening clears it. */
    public WorkspaceItem withStatus(WorkspaceStatus newStatus, Instant now) {
        return new WorkspaceItem(id, tenantId, kind, title, body, ownerId, assigneeId, visibility, newStatus, priority,
                dueAt, remindAt, refType, refId, createdAt, now, newStatus == WorkspaceStatus.DONE ? now : null);
    }

    /** The item with the content of an edit (kind, owner, organization and creation time never change). */
    public WorkspaceItem withContent(WorkspaceDraft draft, Instant now) {
        return new WorkspaceItem(id, tenantId, kind, draft.title(), draft.body(), ownerId, draft.assigneeId(), visibility,
                status, draft.priority(), draft.dueAt(), draft.remindAt(), draft.refType(), draft.refId(), createdAt, now,
                completedAt);
    }
}
