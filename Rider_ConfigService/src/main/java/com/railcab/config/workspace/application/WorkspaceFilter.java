package com.railcab.config.workspace.application;

import java.util.Set;

import com.railcab.config.workspace.domain.WorkspaceKind;
import com.railcab.config.workspace.domain.WorkspacePriority;
import com.railcab.config.workspace.domain.WorkspaceQuery;
import com.railcab.config.workspace.domain.WorkspaceStatus;

/**
 * What a list request narrows by; every field is optional.
 *
 * @param kinds   kinds wanted (empty or null = all)
 * @param status  OPEN or DONE
 * @param priority LOW, NORMAL or HIGH
 * @param scope   which of the visible items (VISIBLE when null)
 * @param refType record type of a record note
 * @param refId   record id of a record note
 */
public record WorkspaceFilter(
        Set<WorkspaceKind> kinds,
        WorkspaceStatus status,
        WorkspacePriority priority,
        WorkspaceQuery.Scope scope,
        String refType,
        String refId) {
}
