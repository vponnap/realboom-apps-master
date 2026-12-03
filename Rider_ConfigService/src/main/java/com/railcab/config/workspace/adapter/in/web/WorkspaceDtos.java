package com.railcab.config.workspace.adapter.in.web;

import java.time.Instant;

import com.railcab.config.workspace.application.WorkspaceSummary;
import com.railcab.config.workspace.domain.WorkspaceDraft;
import com.railcab.config.workspace.domain.WorkspaceItem;
import com.railcab.config.workspace.domain.WorkspaceKind;
import com.railcab.config.workspace.domain.WorkspacePriority;
import com.railcab.config.workspace.domain.WorkspaceStatus;
import com.railcab.config.workspace.domain.WorkspaceVisibility;

/** Request and response shapes of the workspace API. Ids of the caller are never taken from a request. */
public final class WorkspaceDtos {

    private WorkspaceDtos() {
    }

    /** Body of a create or an edit. {@code kind} is required on create and ignored on edit. */
    public record ItemRequest(WorkspaceKind kind, String title, String body, String assigneeId, WorkspacePriority priority,
                              Instant dueAt, Instant remindAt, String refType, String refId) {

        WorkspaceDraft toDraft() {
            return new WorkspaceDraft(kind, title, body, assigneeId, priority, dueAt, remindAt, refType, refId);
        }
    }

    /** Body of a status change. */
    public record StatusRequest(WorkspaceStatus status) {
    }

    /** One item as the API returns it. */
    public record ItemResponse(String id, WorkspaceKind kind, String title, String body, String ownerId, String assigneeId,
                               WorkspaceVisibility visibility, WorkspaceStatus status, WorkspacePriority priority,
                               Instant dueAt, Instant remindAt, String refType, String refId, Instant createdAt,
                               Instant updatedAt, Instant completedAt) {

        static ItemResponse of(WorkspaceItem i) {
            return new ItemResponse(i.id(), i.kind(), i.title(), i.body(), i.ownerId(), i.assigneeId(), i.visibility(),
                    i.status(), i.priority(), i.dueAt(), i.remindAt(), i.refType(), i.refId(), i.createdAt(), i.updatedAt(),
                    i.completedAt());
        }
    }

    /** The counters of the Today page. */
    public record SummaryResponse(long openTodos, long openAssigned, long overdue, long remindersDue) {

        static SummaryResponse of(WorkspaceSummary s) {
            return new SummaryResponse(s.openTodos(), s.openAssigned(), s.overdue(), s.remindersDue());
        }
    }
}
