package com.railcab.config.workspace.adapter.out.mongo;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.config.workspace.domain.WorkspaceKind;
import com.railcab.config.workspace.domain.WorkspacePriority;
import com.railcab.config.workspace.domain.WorkspaceStatus;
import com.railcab.config.workspace.domain.WorkspaceVisibility;

import lombok.Getter;
import lombok.Setter;

/** MongoDB form of a workspace item (collection {@code config_workspace_item}); organization data, so the tenant is never null. */
@Document(collection = "config_workspace_item")
@CompoundIndexes({
        @CompoundIndex(name = "ix_workspace_tenant_kind", def = "{'tenantId': 1, 'kind': 1, 'status': 1, 'createdAt': -1, '_id': 1}"),
        @CompoundIndex(name = "ix_workspace_tenant_owner", def = "{'tenantId': 1, 'ownerId': 1}"),
        @CompoundIndex(name = "ix_workspace_tenant_assignee", def = "{'tenantId': 1, 'assigneeId': 1}"),
        @CompoundIndex(name = "ix_workspace_tenant_ref", def = "{'tenantId': 1, 'refType': 1, 'refId': 1}"),
        @CompoundIndex(name = "ix_workspace_tenant_due", def = "{'tenantId': 1, 'dueAt': 1}"),
        @CompoundIndex(name = "ix_workspace_tenant_remind", def = "{'tenantId': 1, 'remindAt': 1}")
})
@Getter
@Setter
public class WorkspaceItemDocument {

    @Id
    private String id;
    private String tenantId;
    private WorkspaceKind kind;
    private String title;
    private String body;
    private String ownerId;
    private String assigneeId;
    private WorkspaceVisibility visibility;
    private WorkspaceStatus status;
    private WorkspacePriority priority;
    private Instant dueAt;
    private Instant remindAt;
    private String refType;
    private String refId;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant completedAt;
}
