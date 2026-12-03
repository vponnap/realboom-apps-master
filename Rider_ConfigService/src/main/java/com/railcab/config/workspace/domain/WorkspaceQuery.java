package com.railcab.config.workspace.domain;

import java.time.Instant;
import java.util.Set;

/**
 * A search of the workspace. Always limited to one organization and to what the viewer may see (their own items,
 * items assigned to them, and shared items); the other fields narrow it further. A null field does not narrow.
 *
 * @param tenantId     organization to search in
 * @param viewerId     user searching: decides which private items are visible
 * @param kinds        kinds wanted (empty = all)
 * @param status       OPEN or DONE only
 * @param priority     only items of this priority
 * @param scope        which of the visible items
 * @param refType      record type a record note is about
 * @param refId        record id a record note is about
 * @param dueBefore    only items due at or before this time (items without a due date are left out)
 * @param remindBefore only items whose reminder is at or before this time (items without one are left out)
 */
public record WorkspaceQuery(
        String tenantId,
        String viewerId,
        Set<WorkspaceKind> kinds,
        WorkspaceStatus status,
        WorkspacePriority priority,
        Scope scope,
        String refType,
        String refId,
        Instant dueBefore,
        Instant remindBefore) {

    /** Which of the visible items. */
    public enum Scope {
        /** Everything the viewer may see. */
        VISIBLE,
        /** Items the viewer created. */
        MINE,
        /** Items assigned to the viewer. */
        ASSIGNED,
        /** Items the viewer created or that are assigned to the viewer. */
        INVOLVED,
        /** Items shared with the organization. */
        SHARED
    }
}
