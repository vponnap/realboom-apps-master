package com.railcab.config.workspace.adapter.out.jpa;

import java.time.Instant;

import com.railcab.config.workspace.domain.WorkspaceKind;
import com.railcab.config.workspace.domain.WorkspacePriority;
import com.railcab.config.workspace.domain.WorkspaceStatus;
import com.railcab.config.workspace.domain.WorkspaceVisibility;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** A stored workspace item (table {@code config_workspace_item}); organization data, so the tenant is never null. */
@Entity
@Table(name = "config_workspace_item")
@Getter
@Setter
public class WorkspaceItemEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "tenant_id", length = 64, nullable = false)
    private String tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", length = 16, nullable = false)
    private WorkspaceKind kind;

    @Column(name = "title", length = 200)
    private String title;

    @Column(name = "body", length = 4000)
    private String body;

    @Column(name = "owner_id", length = 64, nullable = false)
    private String ownerId;

    @Column(name = "assignee_id", length = 64)
    private String assigneeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "visibility", length = 16, nullable = false)
    private WorkspaceVisibility visibility;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 8, nullable = false)
    private WorkspaceStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", length = 8, nullable = false)
    private WorkspacePriority priority;

    @Column(name = "due_at")
    private Instant dueAt;

    @Column(name = "remind_at")
    private Instant remindAt;

    @Column(name = "ref_type", length = 40)
    private String refType;

    @Column(name = "ref_id", length = 100)
    private String refId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;
}
