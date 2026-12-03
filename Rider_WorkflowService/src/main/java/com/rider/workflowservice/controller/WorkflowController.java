package com.rider.workflowservice.controller;

import com.rider.workflowservice.common.CommonConstants;
import com.rider.workflowservice.security.TenantAccessConstants;
import com.rider.workflowservice.dto.AddCommentRequest;
import com.rider.workflowservice.dto.CompleteTaskRequest;
import com.rider.workflowservice.dto.ReassignRequest;
import com.rider.workflowservice.dto.ReturnInstanceRequest;
import com.rider.workflowservice.dto.ProcessInstanceResponse;
import com.rider.workflowservice.dto.ResponseObject;
import com.rider.workflowservice.dto.StartProcessInstanceRequest;
import com.rider.workflowservice.dto.StartProcessInstanceResponse;
import com.rider.workflowservice.dto.TaskResponse;
import com.rider.workflowservice.security.AuthPrincipal;
import com.rider.workflowservice.security.TenantAccess;
import com.rider.workflowservice.service.TaskCandidates;
import com.rider.workflowservice.service.InstanceTimelineService;
import com.rider.workflowservice.service.TaskAttachmentService;
import com.rider.workflowservice.service.TaskFilter;
import com.rider.workflowservice.service.TaskView;
import com.rider.workflowservice.service.WorkflowReportService;
import com.rider.workflowservice.service.WorkflowService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Generic, domain-agnostic Flowable review/approval engine's REST surface. Every endpoint
 * operates purely in terms of Flowable primitives (processKey, instanceId, taskId, variables) —
 * this controller has no knowledge of what any particular caller's subjectType/subjectId mean.
 */
@RestController
@RequestMapping("/api/v1/workflow")
@RequiredArgsConstructor
public class WorkflowController {

    private final WorkflowService workflowService;
    private final InstanceTimelineService timelineService;
    private final WorkflowReportService reportService;
    private final com.rider.workflowservice.service.TaskAttachmentService attachmentService;

    @GetMapping("/health")
    public ResponseEntity<ResponseObject> health() {
        return ResponseEntity.ok(ResponseObject.builder()
                .status(true)
                .object(Map.of("service", "RealBoom-WorkflowService", "status", "UP"))
                .build());
    }

    @PostMapping("/processes/{processKey}/instances")
    public ResponseEntity<ResponseObject> startInstance(@PathVariable String processKey,
                                                          @RequestAttribute(value = TenantAccessConstants.PRINCIPAL_ATTRIBUTE, required = false) AuthPrincipal caller,
                                                          @Valid @RequestBody StartProcessInstanceRequest request) {
        // A person's request belongs to the organization they are signed in to; a service names it in the variables.
        // Only a backend service (or no caller) may name the organization; a person's comes from their session.
        Object requested = request.variables() == null ? null : request.variables().get(TaskCandidates.ORGANIZATION_VARIABLE);
        String organizationId = TenantAccess.resolve(caller, requested == null ? null : requested.toString());
        StartProcessInstanceResponse response = workflowService.startProcessInstance(processKey, request, null, organizationId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ResponseObject.builder()
                .status(true).object(response).build());
    }

    @GetMapping("/tasks")
    public ResponseEntity<ResponseObject> listTasks(@RequestParam(required = false) String processKey,
                                                      @RequestParam(required = false) String subjectType,
                                                      @RequestParam(required = false) String view,
                                                      @RequestParam(required = false) Integer page,
                                                      @RequestParam(required = false) Integer size,
                                                      @RequestParam(required = false) String q,
                                                      @RequestParam(required = false) String step,
                                                      @RequestParam(required = false) String createdFrom,
                                                      @RequestParam(required = false) String createdTo,
                                                      @RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        // size is optional so existing callers (Onboarding) keep getting every task; capped so one call stays bounded.
        Integer pageSize = size == null ? null : Math.min(Math.max(size, 1), 200);
        WorkflowService.TaskPage result = workflowService.findTaskPage(
                processKey, subjectType, TaskView.parse(view), caller, page, pageSize,
                new TaskFilter(q, step, WorkflowReportService.parse(createdFrom, false), WorkflowReportService.parse(createdTo, true)));
        return ResponseEntity.ok()
                .header(CommonConstants.TOTAL_COUNT_HEADER, String.valueOf(result.total()))
                .body(ResponseObject.builder().status(true).object(result.tasks()).build());
    }

    @PostMapping("/tasks/{taskId}/claim")
    public ResponseEntity<ResponseObject> claimTask(@PathVariable String taskId,
                                                      @RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        workflowService.claimTask(taskId, caller);
        return ResponseEntity.ok(ResponseObject.builder().status(true).build());
    }

    @PostMapping("/tasks/{taskId}/release")
    public ResponseEntity<ResponseObject> releaseTask(@PathVariable String taskId,
                                                        @RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        workflowService.releaseTask(taskId, caller);
        return ResponseEntity.ok(ResponseObject.builder().status(true).build());
    }

    @PostMapping("/tasks/{taskId}/reassign")
    public ResponseEntity<ResponseObject> reassignTask(@PathVariable String taskId,
                                                         @Valid @RequestBody ReassignRequest request,
                                                         @RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        workflowService.reassignTask(taskId, request.userId(), caller);
        return ResponseEntity.ok(ResponseObject.builder().status(true).build());
    }

    @PostMapping("/tasks/{taskId}/complete")
    public ResponseEntity<ResponseObject> completeTask(@PathVariable String taskId,
                                                         @RequestBody CompleteTaskRequest request,
                                                         @RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        workflowService.completeTask(taskId, request, caller);
        return ResponseEntity.ok(ResponseObject.builder().status(true).build());
    }

    /** Attaches a file (up to 10 MB) to a task, by someone who may act on it. */
    @PostMapping(value = "/tasks/{taskId}/attachments", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResponseObject> addAttachment(@PathVariable String taskId,
                                                          @RequestParam("file") org.springframework.web.multipart.MultipartFile file,
                                                          @RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) throws java.io.IOException {
        return ResponseEntity.status(HttpStatus.CREATED).body(ResponseObject.builder().status(true)
                .object(attachmentService.add(taskId, file.getBytes(), file.getOriginalFilename(), file.getContentType(), caller)).build());
    }

    @GetMapping("/tasks/{taskId}/attachments")
    public ResponseEntity<ResponseObject> listAttachments(@PathVariable String taskId,
                                                            @RequestAttribute(value = TenantAccessConstants.PRINCIPAL_ATTRIBUTE, required = false) AuthPrincipal caller) {
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(attachmentService.list(taskId, caller)).build());
    }

    /** The file itself (staff only, and only files attached to tasks). */
    @GetMapping("/attachments/{documentId}")
    public ResponseEntity<byte[]> downloadAttachment(@PathVariable String documentId,
                                                       @RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        TaskAttachmentService.Download file = attachmentService.download(documentId, caller);
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(file.contentType()))
                .header("Content-Disposition", org.springframework.http.ContentDisposition.attachment().filename(file.fileName(),
                        java.nio.charset.StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.bytes());
    }

    @GetMapping("/tasks/{taskId}/comments")
    public ResponseEntity<ResponseObject> listComments(@PathVariable String taskId,
                                                         @RequestAttribute(value = TenantAccessConstants.PRINCIPAL_ATTRIBUTE, required = false) AuthPrincipal caller) {
        workflowService.requireTaskVisible(taskId, caller);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(workflowService.commentsOf(taskId)).build());
    }

    @PostMapping("/tasks/{taskId}/comments")
    public ResponseEntity<ResponseObject> addComment(@PathVariable String taskId,
                                                       @Valid @RequestBody AddCommentRequest request,
                                                       @RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ResponseObject.builder()
                .status(true).object(workflowService.addComment(taskId, request.text(), caller)).build());
    }

    @PostMapping("/instances/{instanceId}/return")
    public ResponseEntity<ResponseObject> returnInstance(@PathVariable String instanceId,
                                                           @Valid @RequestBody ReturnInstanceRequest request,
                                                           @RequestAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        workflowService.returnInstance(instanceId, request.reason(), request.actorId(), caller);
        return ResponseEntity.ok(ResponseObject.builder().status(true).build());
    }

    /** Volumes, step durations, SLA misses and reviewer workload over a period (default: the last 30 days). */
    @GetMapping("/reports/summary")
    public ResponseEntity<ResponseObject> reportSummary(@RequestParam(required = false) String from,
                                                          @RequestParam(required = false) String to,
                                                          @RequestParam(required = false) String processKey,
                                                          @RequestAttribute(value = TenantAccessConstants.PRINCIPAL_ATTRIBUTE, required = false) AuthPrincipal caller) {
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(
                reportService.report(WorkflowReportService.parse(from, false), WorkflowReportService.parse(to, true), processKey, caller)).build());
    }

    /** Finds a request by its short reference (e.g. DRV-2026-000042); the newest if it was started more than once. */
    @GetMapping("/instances/by-reference/{reference}")
    public ResponseEntity<ResponseObject> instanceByReference(@PathVariable String reference,
                                                                @RequestAttribute(value = TenantAccessConstants.PRINCIPAL_ATTRIBUTE, required = false) AuthPrincipal caller) {
        return ResponseEntity.ok(ResponseObject.builder().status(true)
                .object(Map.of("instanceId", workflowService.findInstanceByReference(reference, caller))).build());
    }

    @GetMapping("/instances/{instanceId}/timeline")
    public ResponseEntity<ResponseObject> timeline(@PathVariable String instanceId,
                                                     @RequestAttribute(value = TenantAccessConstants.PRINCIPAL_ATTRIBUTE, required = false) AuthPrincipal caller) {
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(timelineService.timeline(instanceId, caller)).build());
    }

    @GetMapping("/instances/{instanceId}")
    public ResponseEntity<ResponseObject> getInstance(@PathVariable String instanceId,
                                                        @RequestAttribute(value = TenantAccessConstants.PRINCIPAL_ATTRIBUTE, required = false) AuthPrincipal caller) {
        ProcessInstanceResponse response = workflowService.getInstance(instanceId, caller);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(response).build());
    }
}
