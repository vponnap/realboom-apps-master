package com.railcab.config.workspace.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * The rules of the workspace, free of any framework: what a request must look like for each kind of item, and who may
 * see, change, tick off or delete an item. Pure and stateless.
 */
public final class WorkspaceRules {

    private WorkspaceRules() {
    }

    /**
     * Checks a draft for the kind and returns it cleaned: text trimmed (blank becomes null), fields the kind does not
     * use cleared, priority defaulted.
     *
     * @throws WorkspaceValidationException listing every problem found
     */
    public static WorkspaceDraft normalize(WorkspaceKind kind, WorkspaceDraft draft) {
        List<String> problems = new ArrayList<>();
        String title = clean(draft.title());
        String body = clean(draft.body());
        boolean titled = kind == WorkspaceKind.NOTE || kind == WorkspaceKind.TODO || kind == WorkspaceKind.TASK;
        if (titled && title == null) {
            problems.add("title: is required");
        }
        if (title != null && title.length() > WorkspaceConstants.MAX_TITLE_LENGTH) {
            problems.add("title: longer than " + WorkspaceConstants.MAX_TITLE_LENGTH + " characters");
        }
        if ((kind == WorkspaceKind.RECORD_NOTE || kind == WorkspaceKind.HANDOVER) && body == null) {
            problems.add("body: is required");
        }
        if (body != null && body.length() > WorkspaceConstants.MAX_BODY_LENGTH) {
            problems.add("body: longer than " + WorkspaceConstants.MAX_BODY_LENGTH + " characters");
        }

        String refType = null;
        String refId = null;
        if (kind == WorkspaceKind.RECORD_NOTE) {
            refType = clean(draft.refType());
            refId = clean(draft.refId());
            if (refType == null || !WorkspaceConstants.REF_TYPE_PATTERN.matcher(refType).matches()
                    || refType.length() > WorkspaceConstants.MAX_REF_TYPE_LENGTH) {
                problems.add("refType: is required (letters, digits, dot, dash or underscore, at most "
                        + WorkspaceConstants.MAX_REF_TYPE_LENGTH + " characters)");
            }
            if (refId == null || refId.length() > WorkspaceConstants.MAX_REF_ID_LENGTH) {
                problems.add("refId: is required (at most " + WorkspaceConstants.MAX_REF_ID_LENGTH + " characters)");
            }
        }
        if (!problems.isEmpty()) {
            throw new WorkspaceValidationException(problems);
        }

        boolean scheduled = kind.hasStatus();
        boolean reminded = scheduled || kind == WorkspaceKind.NOTE;
        return new WorkspaceDraft(
                kind,
                title,
                body,
                kind == WorkspaceKind.TASK ? clean(draft.assigneeId()) : null,
                scheduled && draft.priority() != null ? draft.priority() : WorkspacePriority.NORMAL,
                scheduled ? draft.dueAt() : null,
                reminded ? draft.remindAt() : null,
                refType,
                refId);
    }

    /** Who sees an item of this kind inside its organization. */
    public static WorkspaceVisibility visibilityOf(WorkspaceKind kind) {
        return kind.isPrivate() ? WorkspaceVisibility.PRIVATE : WorkspaceVisibility.SHARED;
    }

    /** The owner and the assignee always see an item; shared items are seen by the whole organization. */
    public static boolean canView(WorkspaceItem item, String userId) {
        return item.visibility() == WorkspaceVisibility.SHARED || isOwner(item, userId) || isAssignee(item, userId);
    }

    /** Only the owner edits the content of an item. */
    public static boolean canEdit(WorkspaceItem item, String userId) {
        return isOwner(item, userId);
    }

    /** Only the owner deletes an item. */
    public static boolean canDelete(WorkspaceItem item, String userId) {
        return isOwner(item, userId);
    }

    /** The owner or the assignee ticks off or re-opens a to-do or task. */
    public static boolean canChangeStatus(WorkspaceItem item, String userId) {
        return item.kind().hasStatus() && (isOwner(item, userId) || isAssignee(item, userId));
    }

    private static boolean isOwner(WorkspaceItem item, String userId) {
        return userId != null && userId.equals(item.ownerId());
    }

    private static boolean isAssignee(WorkspaceItem item, String userId) {
        return userId != null && userId.equals(item.assigneeId());
    }

    private static String clean(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
