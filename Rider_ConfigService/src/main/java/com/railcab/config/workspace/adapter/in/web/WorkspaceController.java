package com.railcab.config.workspace.adapter.in.web;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.config.common.CommonResponseObject;
import com.railcab.config.common.PageResult;
import com.railcab.config.security.CurrentUser;
import com.railcab.config.security.TenantAccess;
import com.railcab.config.workspace.adapter.in.web.WorkspaceDtos.ItemRequest;
import com.railcab.config.workspace.adapter.in.web.WorkspaceDtos.ItemResponse;
import com.railcab.config.workspace.adapter.in.web.WorkspaceDtos.StatusRequest;
import com.railcab.config.workspace.adapter.in.web.WorkspaceDtos.SummaryResponse;
import com.railcab.config.workspace.application.WorkspaceFilter;
import com.railcab.config.workspace.application.WorkspaceService;
import com.railcab.config.workspace.domain.WorkspaceCaller;
import com.railcab.config.workspace.domain.WorkspaceConstants;
import com.railcab.config.workspace.domain.WorkspaceKind;
import com.railcab.config.workspace.domain.WorkspacePriority;
import com.railcab.config.workspace.domain.WorkspaceQuery;
import com.railcab.config.workspace.domain.WorkspaceStatus;
import com.railcab.config.workspace.domain.WorkspaceTenantRequiredException;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * The operations workspace: personal notes and to-dos, team tasks, notes on records and shift-handover notes. The
 * organization and the user come from the token, never from the request. Access to each endpoint is decided by the
 * gateway from the WORKSPACE_* privileges; what the caller may do to a given item is decided by the workspace rules.
 */
@RestController
@RequestMapping("/api/v1/config/workspace")
@Tag(name = "Operations workspace", description = "Notes, to-dos, tasks, record notes and handover notes.")
public class WorkspaceController {

    private final WorkspaceService workspace;

    public WorkspaceController(WorkspaceService workspace) {
        this.workspace = workspace;
    }

    @Operation(summary = "Create an item", description = "kind is NOTE, TODO, TASK, RECORD_NOTE or HANDOVER; the owner is the caller.")
    @PostMapping("/items")
    public ResponseEntity<CommonResponseObject> create(@RequestBody ItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(CommonResponseObject.success(ItemResponse.of(workspace.create(caller(), request.toDraft()))));
    }

    @Operation(summary = "List items", description = "Newest first; only what the caller may see. size is capped at 50.")
    @GetMapping("/items")
    public ResponseEntity<CommonResponseObject> list(
            @RequestParam(name = "kind", required = false) List<WorkspaceKind> kinds,
            @RequestParam(required = false) WorkspaceStatus status,
            @RequestParam(required = false) WorkspacePriority priority,
            @RequestParam(required = false) WorkspaceQuery.Scope scope,
            @RequestParam(required = false) String refType,
            @RequestParam(required = false) String refId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(required = false) Integer size) {
        Set<WorkspaceKind> wanted = kinds == null || kinds.isEmpty() ? Set.of() : EnumSet.copyOf(kinds);
        WorkspaceFilter filter = new WorkspaceFilter(wanted, status, priority, scope, blankToNull(refType), blankToNull(refId));
        PageResult<ItemResponse> body = map(workspace.list(caller(), filter, page,
                size == null ? WorkspaceConstants.DEFAULT_PAGE_SIZE : size));
        return ResponseEntity.ok(CommonResponseObject.success(body));
    }

    @Operation(summary = "Get one item")
    @GetMapping("/items/{id}")
    public ResponseEntity<CommonResponseObject> get(@PathVariable String id) {
        return ResponseEntity.ok(CommonResponseObject.success(ItemResponse.of(workspace.get(caller(), id))));
    }

    @Operation(summary = "Edit an item", description = "Only the owner; the kind of an item never changes.")
    @PutMapping("/items/{id}")
    public ResponseEntity<CommonResponseObject> update(@PathVariable String id, @RequestBody ItemRequest request) {
        return ResponseEntity.ok(CommonResponseObject.success(ItemResponse.of(workspace.update(caller(), id, request.toDraft()))));
    }

    @Operation(summary = "Tick off or re-open a to-do or task", description = "The owner or the assignee.")
    @PutMapping("/items/{id}/status")
    public ResponseEntity<CommonResponseObject> changeStatus(@PathVariable String id, @RequestBody StatusRequest request) {
        return ResponseEntity.ok(CommonResponseObject.success(
                ItemResponse.of(workspace.changeStatus(caller(), id, request.status()))));
    }

    @Operation(summary = "Delete an item", description = "Only the owner.")
    @DeleteMapping("/items/{id}")
    public ResponseEntity<CommonResponseObject> delete(@PathVariable String id) {
        workspace.delete(caller(), id);
        return ResponseEntity.ok(CommonResponseObject.success(null));
    }

    @Operation(summary = "Counters for the Today page", description = "Open to-dos, tasks assigned to the caller, overdue items and reminders that are due.")
    @GetMapping("/summary")
    public ResponseEntity<CommonResponseObject> summary() {
        return ResponseEntity.ok(CommonResponseObject.success(SummaryResponse.of(workspace.summary(caller()))));
    }

    /** The organization of the session and the user, both from the token. */
    private static WorkspaceCaller caller() {
        String userId = CurrentUser.requireId();
        String tenantId = TenantAccess.scope().tenantId();
        if (!StringUtils.hasText(tenantId)) {
            throw new WorkspaceTenantRequiredException();
        }
        return new WorkspaceCaller(tenantId, userId);
    }

    private static PageResult<ItemResponse> map(PageResult<com.railcab.config.workspace.domain.WorkspaceItem> page) {
        List<ItemResponse> content = page.content().stream().map(ItemResponse::of).toList();
        return new PageResult<>(content, page.totalElements(), page.totalPages(), page.size(), page.number(),
                page.numberOfElements(), page.first(), page.last(), page.empty());
    }

    private static String blankToNull(String text) {
        return StringUtils.hasText(text) ? text.trim() : null;
    }
}
