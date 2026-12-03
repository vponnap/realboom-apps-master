package com.railcab.config.workspace.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.config.common.PageResult;
import com.railcab.config.workspace.domain.WorkspaceAccessDeniedException;
import com.railcab.config.workspace.domain.WorkspaceCaller;
import com.railcab.config.workspace.domain.WorkspaceConstants;
import com.railcab.config.workspace.domain.WorkspaceDraft;
import com.railcab.config.workspace.domain.WorkspaceItem;
import com.railcab.config.workspace.domain.WorkspaceItemRepository;
import com.railcab.config.workspace.domain.WorkspaceKind;
import com.railcab.config.workspace.domain.WorkspaceNotFoundException;
import com.railcab.config.workspace.domain.WorkspacePriority;
import com.railcab.config.workspace.domain.WorkspaceQuery;
import com.railcab.config.workspace.domain.WorkspaceRules;
import com.railcab.config.workspace.domain.WorkspaceStatus;
import com.railcab.config.workspace.domain.WorkspaceValidationException;

/**
 * Use cases of the operations workspace: notes, to-dos, tasks, record notes and handover notes. Every call is limited
 * to the organization and user of the caller (taken from the token by the controller): an item of another
 * organization does not exist for the caller, and a private item of another user does not either.
 */
@Service
public class WorkspaceService {

    private final WorkspaceItemRepository items;
    private final Clock clock;

    public WorkspaceService(WorkspaceItemRepository items, Clock clock) {
        this.items = items;
        this.clock = clock;
    }

    /** Creates an item owned by the caller. */
    public WorkspaceItem create(WorkspaceCaller caller, WorkspaceDraft draft) {
        if (draft.kind() == null) {
            throw new WorkspaceValidationException(List.of("kind: is required"));
        }
        WorkspaceDraft clean = WorkspaceRules.normalize(draft.kind(), draft);
        Instant now = clock.instant();
        WorkspaceItem item = new WorkspaceItem(UUID.randomUUID().toString(), caller.tenantId(), clean.kind(), clean.title(),
                clean.body(), caller.userId(), clean.assigneeId(), WorkspaceRules.visibilityOf(clean.kind()),
                WorkspaceStatus.OPEN, clean.priority(), clean.dueAt(), clean.remindAt(), clean.refType(), clean.refId(),
                now, now, null);
        return items.save(item);
    }

    /** @throws WorkspaceNotFoundException when the caller cannot see an item with this id */
    public WorkspaceItem get(WorkspaceCaller caller, String id) {
        return items.findById(caller.tenantId(), id)
                .filter(item -> WorkspaceRules.canView(item, caller.userId()))
                .orElseThrow(() -> new WorkspaceNotFoundException(id));
    }

    /**
     * Changes the content of an item (never its kind).
     *
     * @throws WorkspaceAccessDeniedException when the caller is not the owner
     */
    public WorkspaceItem update(WorkspaceCaller caller, String id, WorkspaceDraft draft) {
        WorkspaceItem item = get(caller, id);
        if (!WorkspaceRules.canEdit(item, caller.userId())) {
            throw new WorkspaceAccessDeniedException("Only the owner can edit this item");
        }
        return items.save(item.withContent(WorkspaceRules.normalize(item.kind(), draft), clock.instant()));
    }

    /**
     * Ticks off or re-opens a to-do or task.
     *
     * @throws WorkspaceAccessDeniedException when the caller is neither the owner nor the assignee
     * @throws WorkspaceValidationException   when the item is of a kind that has no status
     */
    public WorkspaceItem changeStatus(WorkspaceCaller caller, String id, WorkspaceStatus status) {
        if (status == null) {
            throw new WorkspaceValidationException(List.of("status: is required"));
        }
        WorkspaceItem item = get(caller, id);
        if (!item.kind().hasStatus()) {
            throw new WorkspaceValidationException(List.of("status: a " + item.kind() + " has no status"));
        }
        if (!WorkspaceRules.canChangeStatus(item, caller.userId())) {
            throw new WorkspaceAccessDeniedException("Only the owner or the assignee can change the status");
        }
        return items.save(item.withStatus(status, clock.instant()));
    }

    /**
     * Deletes an item.
     *
     * @throws WorkspaceAccessDeniedException when the caller is not the owner
     */
    public void delete(WorkspaceCaller caller, String id) {
        WorkspaceItem item = get(caller, id);
        if (!WorkspaceRules.canDelete(item, caller.userId())) {
            throw new WorkspaceAccessDeniedException("Only the owner can delete this item");
        }
        items.delete(caller.tenantId(), id);
    }

    /** One page of the items the caller may see that match the filter, newest first; the size is capped. */
    public PageResult<WorkspaceItem> list(WorkspaceCaller caller, WorkspaceFilter filter, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), WorkspaceConstants.MAX_PAGE_SIZE);
        WorkspaceQuery query = query(caller, filter.kinds(), filter.status(), filter.priority(),
                filter.scope() == null ? WorkspaceQuery.Scope.VISIBLE : filter.scope(), filter.refType(), filter.refId(), null, null);
        List<WorkspaceItem> content = items.search(query, safePage, safeSize);
        long total = items.count(query);
        int totalPages = (int) Math.ceil(total / (double) safeSize);
        return new PageResult<>(content, total, totalPages, safeSize, safePage, content.size(), safePage == 0,
                safePage >= totalPages - 1, content.isEmpty());
    }

    /** The counters of the Today page for the caller. */
    public WorkspaceSummary summary(WorkspaceCaller caller) {
        Instant now = clock.instant();
        Set<WorkspaceKind> scheduled = Set.of(WorkspaceKind.TODO, WorkspaceKind.TASK);
        long openTodos = items.count(query(caller, Set.of(WorkspaceKind.TODO), WorkspaceStatus.OPEN, null, WorkspaceQuery.Scope.MINE,
                null, null, null, null));
        long openAssigned = items.count(query(caller, Set.of(WorkspaceKind.TASK), WorkspaceStatus.OPEN, null,
                WorkspaceQuery.Scope.ASSIGNED, null, null, null, null));
        long overdue = items.count(query(caller, scheduled, WorkspaceStatus.OPEN, null, WorkspaceQuery.Scope.INVOLVED, null, null,
                now, null));
        long reminders = items.count(query(caller, Set.of(WorkspaceKind.NOTE, WorkspaceKind.TODO, WorkspaceKind.TASK),
                WorkspaceStatus.OPEN, null, WorkspaceQuery.Scope.INVOLVED, null, null, null, now));
        return new WorkspaceSummary(openTodos, openAssigned, overdue, reminders);
    }

    private static WorkspaceQuery query(WorkspaceCaller caller, Set<WorkspaceKind> kinds, WorkspaceStatus status,
                                        WorkspacePriority priority, WorkspaceQuery.Scope scope, String refType, String refId, Instant dueBefore,
                                        Instant remindBefore) {
        return new WorkspaceQuery(caller.tenantId(), caller.userId(), kinds == null ? Set.of() : kinds, status, priority, scope,
                refType, refId, dueBefore, remindBefore);
    }
}
