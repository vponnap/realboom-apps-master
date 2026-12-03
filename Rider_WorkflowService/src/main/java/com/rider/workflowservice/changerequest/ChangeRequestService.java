package com.rider.workflowservice.changerequest;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.workflowservice.dto.CompleteTaskRequest;
import com.rider.workflowservice.dto.InstanceTimeline;
import com.rider.workflowservice.dto.StartProcessInstanceRequest;
import com.rider.workflowservice.dto.TaskResponse;
import com.rider.workflowservice.dto.TimelineEntry;
import com.rider.workflowservice.exception.ConflictException;
import com.rider.workflowservice.exception.ForbiddenException;
import com.rider.workflowservice.exception.NotFoundException;
import com.rider.workflowservice.exception.WorkflowException;
import com.rider.workflowservice.security.AuthPrincipal;
import com.rider.workflowservice.security.TenantAccess;
import com.rider.workflowservice.service.FourEyesConstants;
import com.rider.workflowservice.service.InstanceTimelineService;
import com.rider.workflowservice.service.SchedulerLock;
import com.rider.workflowservice.service.TaskAudit;
import com.rider.workflowservice.service.TaskView;
import com.rider.workflowservice.service.WorkflowService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Maker-checker for any record owned by another service. A maker submits the previous and the proposed value; a
 * checker reviews them side by side and approves or rejects with a comment; only after approval is the owner of the
 * data told (an HTTP call to its callback URL) to apply the change. This class never interprets the snapshots.
 *
 * <p>The review itself is an instance of a process (default {@code change-approval}) run through
 * {@link WorkflowService}, so assignment, claiming, SLAs, notifications and the four-eyes rule are the engine's
 * ordinary ones and this package holds no engine types. The request's own table is the source of truth for its
 * status; when a step is decided somewhere else (the task inbox) the request catches up in {@link #reconcile}.
 *
 * <p>No method here holds a database transaction open: every state change is one conditional UPDATE, and the call to
 * the owner is made between two of them.
 */
@Slf4j
@Service
public class ChangeRequestService {

    private final ChangeRequestRepository repository;
    private final WorkflowService workflow;
    private final InstanceTimelineService timelines;
    private final TaskAudit audit;
    private final ChangeRequestApplyClient applyClient;
    private final CallbackUrlPolicy callbackPolicy;
    private final SchedulerLock lock;
    private final ObjectMapper objectMapper;
    private final int maxAttempts;
    private final long intervalMillis;

    public ChangeRequestService(ChangeRequestRepository repository, WorkflowService workflow, InstanceTimelineService timelines,
                                TaskAudit audit, ChangeRequestApplyClient applyClient, CallbackUrlPolicy callbackPolicy,
                                SchedulerLock lock, ObjectMapper objectMapper,
                                @Value("${workflow.change-requests.apply-max-attempts:6}") int maxAttempts,
                                @Value("${workflow.change-requests.apply-interval-ms:60000}") long intervalMillis) {
        this.repository = repository;
        this.workflow = workflow;
        this.timelines = timelines;
        this.audit = audit;
        this.applyClient = applyClient;
        this.callbackPolicy = callbackPolicy;
        this.lock = lock;
        this.objectMapper = objectMapper;
        this.maxAttempts = Math.max(maxAttempts, 1);
        this.intervalMillis = Math.max(intervalMillis, 1);
    }

    // ---- submit / read -------------------------------------------------------------------------------------------

    /**
     * Records a proposed change and starts its review. The caller is the maker.
     *
     * @param request what to change
     * @param caller  the maker (a signed-in person)
     * @return the new PENDING request with its difference
     * @throws WorkflowException  (400) when a field is missing or invalid
     * @throws ForbiddenException (403) when the caller is not a signed-in person
     */
    public ChangeRequestDetail submit(SubmitChangeRequest request, AuthPrincipal caller) {
        String maker = requirePerson(caller, "Changes must be submitted by a signed-in user.");
        JsonNode before = requireObject(request.before(), "before");
        JsonNode after = requireObject(request.after(), "after");
        if (JsonDiff.diff(before, after).entries().isEmpty()) {
            throw new WorkflowException("before and after are the same, so there is nothing to change.");
        }
        callbackPolicy.validate(request.callbackUrl());
        String flowKey = blankToNull(request.flowKey()) == null ? ChangeRequestConstants.DEFAULT_FLOW_KEY : request.flowKey().trim();
        String summary = limited(request.summary(), "summary");
        String comment = limited(request.comment(), "comment");
        String previousId = blankToNull(request.previousRequestId());
        if (previousId != null) {
            ChangeRequest previous = repository.find(previousId)
                    .filter(found -> TenantAccess.canSee(caller, found.tenantId()))
                    .orElseThrow(() -> new WorkflowException("previousRequestId does not match any change request."));
            if (!previous.subjectType().equals(request.subjectType().trim()) || !previous.subjectId().equals(request.subjectId().trim())) {
                throw new WorkflowException("previousRequestId is a request for a different record.");
            }
        }

        String id = UUID.randomUUID().toString();
        // Stamped from the maker's session; the review instance carries it too, so its steps reach only that organization.
        String organization = TenantAccess.stamp(caller);
        ChangeRequest row = new ChangeRequest(id, request.subjectType().trim(), request.subjectId().trim(), request.title().trim(),
                summary, write(before), write(after), CanonicalJson.sha256(before), ChangeRequestStatus.PENDING, maker, comment,
                null, null, null, flowKey, request.callbackUrl().trim(), previousId, new Date(), null, null, 0, null, null, organization);
        repository.insert(row);

        Map<String, Object> variables = new HashMap<>();
        variables.put(ChangeRequestConstants.VAR_CHANGE_REQUEST_ID, id);
        variables.put(FourEyesConstants.VAR_MAKER_ID, maker);
        variables.put(FourEyesConstants.VAR_FOUR_EYES, true);
        variables.put(ChangeRequestConstants.VAR_REFERENCE, id);
        variables.put("title", row.title());
        String instanceId;
        try {
            // The owner's address stays in this table; the instance gets none, so no end-of-flow callback can go to it.
            instanceId = workflow.startProcessInstance(flowKey,
                    new StartProcessInstanceRequest(row.subjectType(), row.subjectId(), "", variables), maker, organization).instanceId();
        } catch (RuntimeException e) {
            repository.delete(id);
            throw e;
        }
        repository.setInstanceId(id, instanceId);
        if (comment != null) {
            workflow.findOpenTasksOfInstance(instanceId).stream().findFirst()
                    .ifPresent(task -> audit.comment(task.taskId(), instanceId, maker, comment));
        }
        log.info("workflow.changerequest.submitted id={} subject={}/{} maker={} flow={}", id, row.subjectType(), row.subjectId(), maker, flowKey);
        return detail(load(id));
    }

    /**
     * One page of requests, newest first.
     *
     * @param status      only this status (any case), or blank
     * @param subjectType only this kind of record, or blank
     * @param subjectId   only this record, or blank
     * @param mine        only requests the caller made
     * @param pendingForMe only PENDING requests the caller may review (the four-eyes rule and assignment applied)
     * @param page        0-based page
     * @param size        page size, 1 to {@value ChangeRequestConstants#MAX_PAGE_SIZE}
     * @param caller      who is asking
     * @return the page
     */
    public ChangeRequestPage list(String status, String subjectType, String subjectId, boolean mine, boolean pendingForMe,
                                  Integer page, Integer size, AuthPrincipal caller) {
        ChangeRequestStatus wanted = null;
        if (status != null && !status.isBlank()) {
            wanted = ChangeRequestStatus.parse(status)
                    .orElseThrow(() -> new WorkflowException("status must be one of " + java.util.Arrays.toString(ChangeRequestStatus.values()) + "."));
        }
        int pageNo = page == null ? 0 : Math.max(page, 0);
        int pageSize = size == null ? ChangeRequestConstants.DEFAULT_PAGE_SIZE : Math.min(Math.max(size, 1), ChangeRequestConstants.MAX_PAGE_SIZE);
        String maker = null;
        Set<String> ids = null;
        if (mine) {
            maker = caller == null ? null : caller.userId();
            if (maker == null || maker.isBlank()) {
                return new ChangeRequestPage(List.of(), pageNo, pageSize, 0);
            }
        }
        if (pendingForMe) {
            if (wanted != null && wanted != ChangeRequestStatus.PENDING) {
                return new ChangeRequestPage(List.of(), pageNo, pageSize, 0);
            }
            wanted = ChangeRequestStatus.PENDING;
            ids = reviewableBy(caller);
        }
        ChangeRequestRepository.Page found = repository.search(
                new ChangeRequestRepository.Query(wanted, subjectType, subjectId, maker, ids, TenantAccess.scopeOf(caller)), pageNo, pageSize);
        return new ChangeRequestPage(found.items().stream().map(ChangeRequestView::of).toList(), pageNo, pageSize, found.total());
    }

    /**
     * One request with both snapshots and the difference. Catches the request up first when its review was decided
     * outside this API.
     *
     * @param id the request id
     * @return the detail
     * @throws NotFoundException (404) when there is no such request
     */
    public ChangeRequestDetail get(String id) {
        return detail(reconcile(load(id)));
    }

    /**
     * As {@link #get(String)}, for a caller: a request of another organization is reported as not found.
     *
     * @param id     the request id
     * @param caller who is asking
     * @return the detail
     * @throws NotFoundException (404) when there is no such request, or it belongs to another organization
     */
    public ChangeRequestDetail get(String id, AuthPrincipal caller) {
        return detail(reconcile(loadVisible(id, caller)));
    }

    /**
     * The history of the underlying review instance (submit, claims, decision with comment, apply result).
     *
     * @param id the request id
     * @return the timeline
     */
    public InstanceTimeline timeline(String id) {
        return timeline(id, null);
    }

    /** As {@link #timeline(String)}; a request of another organization is reported as not found. */
    public InstanceTimeline timeline(String id, AuthPrincipal caller) {
        ChangeRequest request = loadVisible(id, caller);
        if (request.instanceId() == null) {
            throw new NotFoundException("This change request has no review instance.");
        }
        InstanceTimeline review = timelines.timeline(request.instanceId());
        List<TimelineEntry> entries = new java.util.ArrayList<>(review.entries());
        for (ChangeRequestRepository.Event event : repository.events(id)) {
            entries.add(new TimelineEntry(event.at(), event.type(), null, null, event.actor(), null, event.detail(), null, null, null));
        }
        entries.sort(java.util.Comparator.comparing(TimelineEntry::at));
        return new InstanceTimeline(review.instanceId(), review.processKey(), review.processName(), review.active(),
                review.startedAt(), review.endedAt(), review.subjectType(), review.subjectId(), review.reference(),
                review.outcome(), List.copyOf(entries));
    }

    // ---- decisions -----------------------------------------------------------------------------------------------

    /**
     * Approves the change. The engine decides whether the caller may (assignment, and never the maker); on approval the
     * owner is told to apply it straight away, and a failure there is retried by {@link #processDue}.
     *
     * @param id      the request id
     * @param comment optional note
     * @param caller  the checker
     * @return the request after the decision (and the first apply attempt)
     * @throws ForbiddenException (403) when the caller may not review it, including the maker
     * @throws ConflictException  (409) when it is no longer pending
     */
    public ChangeRequestDetail approve(String id, String comment, AuthPrincipal caller) {
        return decide(id, ChangeRequestConstants.DECISION_APPROVED, limited(comment, "comment"), caller);
    }

    /**
     * Rejects the change; nothing is applied.
     *
     * @param id      the request id
     * @param comment why (required)
     * @param caller  the checker
     * @return the request after the decision
     * @throws WorkflowException (400) when the comment is missing
     */
    public ChangeRequestDetail reject(String id, String comment, AuthPrincipal caller) {
        String why = limited(comment, "comment");
        if (why == null) {
            throw new WorkflowException("Say why the change is rejected (a comment is required).");
        }
        return decide(id, ChangeRequestConstants.DECISION_REJECTED, why, caller);
    }

    /**
     * The maker takes the request back, while it is still waiting for a checker.
     *
     * @param id     the request id
     * @param caller the maker
     * @return the withdrawn request
     * @throws ForbiddenException (403) when the caller is not the maker
     * @throws ConflictException  (409) when it is no longer pending
     */
    public ChangeRequestDetail withdraw(String id, AuthPrincipal caller) {
        String who = requirePerson(caller, "Only the person who made a request can withdraw it.");
        ChangeRequest request = reconcile(loadVisible(id, caller));
        if (!request.maker().equals(who)) {
            throw new ForbiddenException("Only the person who made this request can withdraw it.");
        }
        requirePending(request);
        if (!repository.decide(id, ChangeRequestStatus.WITHDRAWN, null, null, new Date())) {
            throw new ConflictException("This request was decided by someone else just now.");
        }
        try {
            workflow.withdrawInstance(request.instanceId(), who);
        } catch (RuntimeException e) {
            // The request is withdrawn for good; a review step that is already gone is not a problem.
            log.warn("workflow.changerequest.withdraw-instance-failed id={} reason={}", id, e.getClass().getSimpleName());
        }
        log.info("workflow.changerequest.withdrawn id={} by={}", id, who);
        return detail(load(id));
    }

    private ChangeRequestDetail decide(String id, String decision, String comment, AuthPrincipal caller) {
        requirePerson(caller, "Decisions must be made by a signed-in user.");
        ChangeRequest request = reconcile(loadVisible(id, caller));
        requirePending(request);
        List<TaskResponse> open = workflow.findOpenTasksOfInstance(request.instanceId());
        if (open.isEmpty()) {
            throw new ConflictException("This request has no open review step.");
        }
        Map<String, Object> variables = new HashMap<>();
        variables.put(ChangeRequestConstants.VAR_DECISION, decision);
        if (comment != null) {
            variables.put(ChangeRequestConstants.VAR_REASON, comment);
        }
        ForbiddenException denied = null;
        boolean completed = false;
        for (TaskResponse task : open) {
            try {
                workflow.completeTask(task.taskId(), new CompleteTaskRequest(variables, null, comment), caller);
                completed = true;
                break;
            } catch (ForbiddenException e) {
                denied = denied == null ? e : denied;
            } catch (RuntimeException e) {
                // Most likely the step was just completed by someone else: then this is a conflict, not a failure.
                ChangeRequest now = reconcile(load(id));
                if (now.status() != ChangeRequestStatus.PENDING) {
                    throw new ConflictException("This request was decided by someone else just now (" + now.status() + ").");
                }
                throw e;
            }
        }
        if (!completed) {
            throw denied;
        }
        ChangeRequest after = reconcile(load(id));
        if (after.status() == ChangeRequestStatus.APPROVED) {
            applyNow(id);
        }
        log.info("workflow.changerequest.decided id={} decision={} by={}", id, decision, caller.userId());
        return detail(load(id));
    }

    // ---- catching up with the engine -----------------------------------------------------------------------------

    /**
     * If the review instance of a PENDING request has ended, records the outcome on the request: APPROVED or REJECTED
     * from the decision (who decided and their comment come from the instance's history), WITHDRAWN or REJECTED when
     * the instance was ended another way. This is how a decision taken in the task inbox, or one whose own update was
     * lost, still reaches the request. Safe to call any time: the update only applies while the request is PENDING.
     *
     * @param request the request as last read
     * @return the request as it is now
     */
    ChangeRequest reconcile(ChangeRequest request) {
        if (request.status() != ChangeRequestStatus.PENDING || request.instanceId() == null) {
            return request;
        }
        InstanceTimeline timeline;
        try {
            timeline = timelines.timeline(request.instanceId());
        } catch (NotFoundException e) {
            return request;
        }
        if (timeline.active()) {
            return request;
        }
        String outcome = timeline.outcome();
        TimelineEntry decided = timeline.entries().stream()
                .filter(e -> "COMPLETED".equals(e.type()) && e.decision() != null).reduce((a, b) -> b).orElse(null);
        TimelineEntry ended = timeline.entries().stream().filter(e -> "ENDED".equals(e.type())).findFirst().orElse(null);
        String checker = decided == null ? null : decided.actor();
        ChangeRequestStatus status;
        if (ChangeRequestConstants.DECISION_APPROVED.equals(outcome)) {
            status = ChangeRequestStatus.APPROVED;
        } else if (TaskAudit.WITHDRAWN.equals(outcome)) {
            status = ChangeRequestStatus.WITHDRAWN;
            checker = null;
        } else {
            status = ChangeRequestStatus.REJECTED;
            if (TaskAudit.RETURNED.equals(outcome)) {
                checker = timeline.entries().stream().filter(e -> "RETURNED".equals(e.type())).map(TimelineEntry::actor)
                        .filter(java.util.Objects::nonNull).findFirst().orElse(null);
            }
        }
        String comment = null;
        if (status != ChangeRequestStatus.WITHDRAWN) {
            String author = checker;
            comment = timeline.entries().stream()
                    .filter(e -> "COMMENT".equals(e.type()) && e.text() != null && java.util.Objects.equals(author, e.actor()))
                    .map(TimelineEntry::text).reduce((a, b) -> b)
                    .orElse(ended == null ? null : blankToNull(ended.text()));
            if (status == ChangeRequestStatus.REJECTED && comment == null) {
                comment = "The review ended without a comment.";
            }
        }
        Date when = ended != null && ended.at() != null ? ended.at() : new Date();
        if (repository.decide(request.id(), status, checker, comment, when)) {
            log.info("workflow.changerequest.reconciled id={} status={} checker={}", request.id(), status, checker);
        }
        return load(request.id());
    }

    // ---- applying ------------------------------------------------------------------------------------------------

    /**
     * Makes one attempt to tell the owner to apply an approved change. Does nothing unless the request is APPROVED or
     * APPLY_FAILED, is due, and has attempts left; the row is claimed first (see
     * {@link ChangeRequestRepository#claimForApply}), so a request is never in flight twice and an APPLIED one is never
     * sent again. The HTTP call runs outside any transaction.
     *
     * @param id the request id
     * @return the request as it is after the attempt (or unchanged when nothing was attempted)
     */
    public ChangeRequest applyNow(String id) {
        Date now = new Date();
        if (!repository.claimForApply(id, now, new Date(now.getTime() + ChangeRequestConstants.APPLY_CLAIM_MILLIS), maxAttempts)) {
            return load(id);
        }
        ChangeRequest request = load(id);
        ApplyPayload payload = new ApplyPayload(request.id(), request.subjectType(), request.subjectId(), read(request.beforeJson()),
                read(request.afterJson()), request.beforeHash(), request.checker(),
                request.decidedAt() == null ? null : request.decidedAt().toInstant().toString(), request.checkerComment());
        ApplyResult result;
        try {
            result = applyClient.apply(request.callbackUrl(), payload);
        } catch (RuntimeException e) {
            result = ApplyResult.failed("Apply call failed (" + e.getClass().getSimpleName() + ")");
        }
        switch (result.outcome()) {
            case APPLIED -> {
                if (repository.markApplied(id, new Date())) {
                    record(request, ChangeRequestConstants.EVENT_APPLIED, "Applied by the owner (attempt " + request.applyAttempts() + ")");
                    log.info("workflow.changerequest.applied id={} attempts={}", id, request.applyAttempts());
                }
            }
            case STALE -> {
                if (repository.markStale(id, "The owner's current value no longer matches 'before'; nothing was applied. Submit a new request.")) {
                    record(request, ChangeRequestConstants.EVENT_STALE, "The owner's current value no longer matches 'before'; nothing was applied");
                    log.info("workflow.changerequest.stale id={}", id);
                }
            }
            case FAILED -> {
                String reason = truncate(result.detail() == null ? "Apply failed" : result.detail());
                boolean last = request.applyAttempts() >= maxAttempts;
                Date next = last ? null : new Date(now.getTime() + backoffMillis(request.applyAttempts()));
                if (repository.markApplyFailed(id, reason, next)) {
                    record(request, ChangeRequestConstants.EVENT_APPLY_FAILED, reason + " (attempt " + request.applyAttempts()
                            + " of " + maxAttempts + (last ? ", giving up" : "") + ")");
                    log.warn("workflow.changerequest.apply-failed id={} attempt={}/{} reason={}", id, request.applyAttempts(), maxAttempts, reason);
                }
            }
        }
        return load(id);
    }

    /**
     * One run of the background job: catches up PENDING requests whose review ended elsewhere, then makes an apply
     * attempt for every approved request that is due. Only one instance of the service runs it at a time.
     *
     * @return how many apply attempts were made (0 also when another instance holds the lease)
     */
    public int processDue() {
        if (!lock.tryAcquire(ChangeRequestConstants.APPLY_LOCK, ChangeRequestConstants.APPLY_LOCK_LEASE_MILLIS)) {
            return 0;
        }
        try {
            for (ChangeRequest pending : repository.pending(500)) {
                try {
                    reconcile(pending);
                } catch (RuntimeException e) {
                    log.warn("workflow.changerequest.reconcile-failed id={} reason={}", pending.id(), e.getClass().getSimpleName());
                }
            }
            int attempted = 0;
            for (String id : repository.dueForApply(new Date(), maxAttempts, ChangeRequestConstants.JOB_BATCH)) {
                try {
                    applyNow(id);
                    attempted++;
                } catch (RuntimeException e) {
                    log.warn("workflow.changerequest.apply-error id={} reason={}", id, e.getClass().getSimpleName());
                }
            }
            return attempted;
        } finally {
            lock.release(ChangeRequestConstants.APPLY_LOCK);
        }
    }

    /** Wait before the next try after attempt number {@code attempt} failed: the interval, doubled each time, at most a day. */
    long backoffMillis(int attempt) {
        long factor = 1L << Math.min(Math.max(attempt - 1, 0), 20);
        return Math.min(intervalMillis * factor, 24L * 60 * 60 * 1000);
    }

    // ---- helpers -------------------------------------------------------------------------------------------------

    /** Request ids of the PENDING requests whose open review step the caller may act on. */
    private Set<String> reviewableBy(AuthPrincipal caller) {
        Set<String> ids = new LinkedHashSet<>();
        for (String flowKey : repository.pendingFlowKeys()) {
            for (TaskResponse task : workflow.findTaskPage(flowKey, null, TaskView.ACTIONABLE, caller, null, null).tasks()) {
                Object id = task.variables() == null ? null : task.variables().get(ChangeRequestConstants.VAR_CHANGE_REQUEST_ID);
                if (id != null) {
                    ids.add(id.toString());
                }
            }
        }
        return ids;
    }

    /**
     * Keeps the result of an apply attempt in the request's history. It cannot go into the engine's own history: the
     * review instance has ended by then, and the engine accepts no more comments on an ended instance.
     */
    private void record(ChangeRequest request, String type, String detail) {
        try {
            repository.addEvent(request.id(), type, null, detail);
        } catch (RuntimeException e) {
            log.warn("workflow.changerequest.event-failed id={} reason={}", request.id(), e.getClass().getSimpleName());
        }
    }

    /** The request, or a 404 when it does not exist or belongs to an organization the caller cannot reach. */
    private ChangeRequest loadVisible(String id, AuthPrincipal caller) {
        ChangeRequest request = load(id);
        if (!TenantAccess.canSee(caller, request.tenantId())) {
            throw new NotFoundException("Change request not found: " + id);
        }
        return request;
    }

    private ChangeRequest load(String id) {
        return repository.find(id).orElseThrow(() -> new NotFoundException("Change request not found: " + id));
    }

    private static void requirePending(ChangeRequest request) {
        if (request.status() != ChangeRequestStatus.PENDING) {
            throw new ConflictException("This request is already " + request.status() + ".");
        }
    }

    private static String requirePerson(AuthPrincipal caller, String denial) {
        if (caller == null || caller.isService() || caller.userId() == null || caller.userId().isBlank()) {
            throw new ForbiddenException(denial);
        }
        return caller.userId();
    }

    private JsonNode requireObject(JsonNode node, String name) {
        if (node == null || !node.isObject()) {
            throw new WorkflowException(name + " must be a JSON object.");
        }
        if (write(node).getBytes(StandardCharsets.UTF_8).length > ChangeRequestConstants.MAX_SNAPSHOT_BYTES) {
            throw new WorkflowException(name + " is larger than " + ChangeRequestConstants.MAX_SNAPSHOT_BYTES / 1024 + " KB.");
        }
        return node;
    }

    private ChangeRequestDetail detail(ChangeRequest request) {
        JsonNode before = read(request.beforeJson());
        JsonNode after = read(request.afterJson());
        return new ChangeRequestDetail(ChangeRequestView.of(request), before, after, JsonDiff.diff(before, after));
    }

    private String write(JsonNode node) {
        try {
            return objectMapper.writeValueAsString(node);
        } catch (JsonProcessingException e) {
            throw new WorkflowException("The value could not be read as JSON.");
        }
    }

    private JsonNode read(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("A stored snapshot is not valid JSON", e);
        }
    }

    private static String limited(String text, String name) {
        String value = blankToNull(text);
        if (value != null && value.length() > ChangeRequestConstants.MAX_TEXT) {
            throw new WorkflowException(name + " is longer than " + ChangeRequestConstants.MAX_TEXT + " characters.");
        }
        return value;
    }

    private static String truncate(String text) {
        return text.length() <= ChangeRequestConstants.MAX_ERROR ? text : text.substring(0, ChangeRequestConstants.MAX_ERROR);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
