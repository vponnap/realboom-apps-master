package com.rider.workflowservice.service;

import com.rider.workflowservice.common.CommonConstants;
import com.rider.workflowservice.dto.CompleteTaskRequest;
import com.rider.workflowservice.dto.ProcessInstanceResponse;
import com.rider.workflowservice.dto.StartProcessInstanceRequest;
import com.rider.workflowservice.dto.TaskCommentResponse;
import com.rider.workflowservice.dto.StartProcessInstanceResponse;
import com.rider.workflowservice.dto.TaskResponse;
import com.rider.workflowservice.exception.ForbiddenException;
import com.rider.workflowservice.exception.NotFoundException;
import com.rider.workflowservice.exception.WorkflowException;
import com.rider.workflowservice.notification.TaskNotifier;
import com.rider.workflowservice.security.AuthPrincipal;
import com.rider.workflowservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.flowable.common.engine.impl.identity.Authentication;
import org.flowable.identitylink.api.IdentityLinkInfo;
import org.flowable.identitylink.api.IdentityLinkType;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.history.HistoricProcessInstance;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskQuery;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Thin wrapper around Flowable's own engine service APIs (RuntimeService/TaskService/
 * HistoryService/RepositoryService) — this service owns no JPA entities/repositories of its
 * own (see the flowable package), so there is no persistence layer here beyond what Flowable
 * itself manages.
 */
@Service
@RequiredArgsConstructor
public class WorkflowService {

    private final RuntimeService runtimeService;
    private final TaskService taskService;
    private final HistoryService historyService;
    private final RepositoryService repositoryService;
    private final TaskAudit audit;
    private final UamUserDirectory userDirectory;
    private final TaskNotifier notifier;

    public StartProcessInstanceResponse startProcessInstance(String processKey, StartProcessInstanceRequest request) {
        return startProcessInstance(processKey, request, null);
    }

    /**
     * Starts an instance on behalf of {@code starterId} (recorded as the instance's starter, so the timeline names
     * them); a null starter behaves as {@link #startProcessInstance(String, StartProcessInstanceRequest)}.
     */
    public StartProcessInstanceResponse startProcessInstance(String processKey, StartProcessInstanceRequest request,
                                                             String starterId) {
        return startProcessInstance(processKey, request, starterId, null);
    }

    /**
     * As above, for a request that belongs to an organization: the organization is kept on the instance
     * ({@code organizationId}), which is what a step offered to a department resolves the department in. A person's own
     * organization always wins over a value supplied in the request; a service (which has none) may supply it.
     */
    public StartProcessInstanceResponse startProcessInstance(String processKey, StartProcessInstanceRequest request,
                                                             String starterId, String organizationId) {
        Map<String, Object> variables = new HashMap<>();
        if (request.variables() != null) {
            variables.putAll(request.variables());
        }
        // The organization is decided by the caller (see TenantAccess.resolve), never by a variable in the request.
        variables.remove(TaskCandidates.ORGANIZATION_VARIABLE);
        if (organizationId != null && !organizationId.isBlank()) {
            variables.put(TaskCandidates.ORGANIZATION_VARIABLE, organizationId.trim());
        }
        // subjectType/subjectId/callbackUrl always win over caller-supplied variables of the
        // same name — these three are the contract every caller of this generic engine relies
        // on being present verbatim on the instance.
        variables.put(CommonConstants.VAR_SUBJECT_TYPE, request.subjectType());
        variables.put(CommonConstants.VAR_SUBJECT_ID, request.subjectId());
        variables.put("callbackUrl", request.callbackUrl());

        // Throws FlowableObjectNotFoundException if processKey has no deployed process
        // definition — mapped to a 404 by GlobalExceptionHandler.
        String previousUser = Authentication.getAuthenticatedUserId();
        try {
            if (starterId != null && !starterId.isBlank()) {
                Authentication.setAuthenticatedUserId(starterId);
            }
            ProcessInstance instance = runtimeService.startProcessInstanceByKey(processKey, variables);
            return new StartProcessInstanceResponse(instance.getId());
        } finally {
            Authentication.setAuthenticatedUserId(previousUser);
        }
    }

    /** The open tasks of one instance (none once it has ended), with their variables and who they are offered to. */
    public List<TaskResponse> findOpenTasksOfInstance(String instanceId) {
        List<Task> open = taskService.createTaskQuery().processInstanceId(instanceId)
                .includeProcessVariables().includeIdentityLinks().orderByTaskCreateTime().asc().list();
        Map<String, String> keysByDefinitionId = new HashMap<>();
        Date now = new Date();
        return open.stream().map(task -> new TaskResponse(task.getId(), task.getProcessInstanceId(),
                keysByDefinitionId.computeIfAbsent(task.getProcessDefinitionId(),
                        id -> repositoryService.getProcessDefinition(id).getKey()),
                task.getName(), task.getTaskDefinitionKey(), task.getCreateTime(), task.getProcessVariables(),
                task.getAssignee(), candidateUsersOf(task), candidateGroupsOf(task), task.getDueDate(),
                task.getDueDate() != null && task.getDueDate().before(now))).toList();
    }

    /**
     * Ends a running instance on behalf of its own starter (for example a maker withdrawing a request): records
     * {@link TaskAudit#WITHDRAWN} on its open step(s) and deletes the instance, so no end event runs. The caller is
     * responsible for deciding that {@code actorId} may do this; no task-assignment rule applies.
     */
    @Transactional
    public void withdrawInstance(String instanceId, String actorId) {
        List<Task> open = taskService.createTaskQuery().processInstanceId(instanceId).list();
        for (Task task : open) {
            audit.action(task.getId(), instanceId, actorId, TaskAudit.WITHDRAWN);
        }
        runtimeService.deleteProcessInstance(instanceId, TaskAudit.WITHDRAWN);
    }

    /** Throws the four-eyes 403 when the caller is the maker of the task's four-eyes instance. */
    private void requireNotMaker(Task task, AuthPrincipal caller) {
        if (TaskAccess.isBarredByFourEyes(caller, taskService.getVariables(task.getId()))) {
            throw new ForbiddenException(FourEyesConstants.MAKER_MESSAGE);
        }
    }

    /** One page of the task list, and the total across all pages. */
    public record TaskPage(List<TaskResponse> tasks, long total) {
    }

    /** Every matching task. Kept for callers that do not page (Onboarding's review list). */
    public List<TaskResponse> findTasks(String processKey, String subjectType, TaskView view, AuthPrincipal caller) {
        return findTaskPage(processKey, subjectType, view, caller, null, null).tasks();
    }

    /**
     * Newest first. When {@code size} is given, only that page (0-based {@code page}) is returned; the total is
     * always the full count so a caller can show "page 2 of 7".
     */
    public TaskPage findTaskPage(String processKey, String subjectType, TaskView view, AuthPrincipal rawCaller,
                                 Integer page, Integer size) {
        return findTaskPage(processKey, subjectType, view, rawCaller, page, size, TaskFilter.NONE);
    }

    public TaskPage findTaskPage(String processKey, String subjectType, TaskView view, AuthPrincipal rawCaller,
                                 Integer page, Integer size, TaskFilter filter) {
        AuthPrincipal caller = withDepartments(rawCaller);
        TaskQuery query = taskService.createTaskQuery().includeProcessVariables().includeIdentityLinks();
        if (processKey != null && !processKey.isBlank()) {
            query.processDefinitionKey(processKey);
        }
        if (subjectType != null && !subjectType.isBlank()) {
            query.processVariableValueEquals(CommonConstants.VAR_SUBJECT_TYPE, subjectType);
        }
        (filter == null ? TaskFilter.NONE : filter).applyTo(query);
        TenantQueryScope.apply(query, TenantAccess.scopeOf(rawCaller));
        if (view == TaskView.OVERDUE) {
            query.taskDueBefore(new Date());
        } else if (view == TaskView.UNASSIGNED) {
            query.taskUnassigned();
        } else if (view == TaskView.MINE) {
            // A service has no tasks of its own; a person's are those assigned to them or offered to them.
            if (caller == null || caller.isService() || caller.userId() == null) {
                return new TaskPage(List.of(), 0);
            }
            List<String> roles = caller.allRoles();
            query.or().taskAssignee(caller.userId()).taskCandidateUser(caller.userId());
            if (!roles.isEmpty()) {
                query.taskCandidateGroupIn(roles);
            }
            query.endOr();
        }
        // The task id breaks ties between tasks created in the same instant, so paging never repeats or skips one.
        query.orderByTaskCreateTime().desc().orderByTaskId().desc();
        long total;
        List<Task> tasks;
        if (view == TaskView.ACTIONABLE) {
            // Who may act depends on assignee / offered-to people, roles and groups, so filter after the query.
            List<Task> allowed = query.list().stream()
                    .filter(t -> TaskAccess.canAct(caller, t.getAssignee(), candidateUsersOf(t), candidateGroupsOf(t)))
                    .filter(t -> !TaskAccess.isBarredByFourEyes(caller, t.getProcessVariables()))
                    .toList();
            total = allowed.size();
            if (size != null) {
                int from = Math.min(Math.max(page == null ? 0 : page, 0) * size, allowed.size());
                tasks = allowed.subList(from, Math.min(from + size, allowed.size()));
            } else {
                tasks = allowed;
            }
        } else {
            total = query.count();
            tasks = size != null
                    ? query.listPage(Math.max(page == null ? 0 : page, 0) * size, size)
                    : query.list();
        }
        Date now = new Date();

        // One process definition lookup per distinct definition id, not per task, to translate
        // Flowable's internal "key:version:deploymentId" processDefinitionId into the plain
        // processKey callers started the instance with.
        Map<String, String> keysByDefinitionId = new ConcurrentHashMap<>();
        List<TaskResponse> responses = tasks.stream()
                .map(task -> new TaskResponse(
                        task.getId(),
                        task.getProcessInstanceId(),
                        keysByDefinitionId.computeIfAbsent(task.getProcessDefinitionId(),
                                id -> repositoryService.getProcessDefinition(id).getKey()),
                        task.getName(),
                        task.getTaskDefinitionKey(),
                        task.getCreateTime(),
                        task.getProcessVariables(),
                        task.getAssignee(),
                        candidateUsersOf(task),
                        candidateGroupsOf(task),
                        task.getDueDate(),
                        task.getDueDate() != null && task.getDueDate().before(now)))
                .toList();
        return new TaskPage(responses, total);
    }

    /** Takes an unassigned task for the caller, so it shows under Mine and nobody else can complete it. */
    public void claimTask(String taskId, AuthPrincipal rawCaller) {
        AuthPrincipal caller = withDepartments(rawCaller);
        Task task = loadTask(taskId, rawCaller);
        requireNotMaker(task, caller);
        if (!TaskAccess.canClaim(caller, task.getAssignee(), candidateUsersOf(task), candidateGroupsOf(task))) {
            throw new ForbiddenException(task.getAssignee() != null && !task.getAssignee().isBlank()
                    ? "This task is assigned to another user."
                    : "This task is not offered to you or to any of your roles.");
        }
        if (!caller.userId().equals(task.getAssignee())) {
            taskService.claim(taskId, caller.userId());
            audit.action(taskId, task.getProcessInstanceId(), caller.userId(), TaskAudit.CLAIMED);
        }
    }

    @Transactional
    public void completeTask(String taskId, CompleteTaskRequest request, AuthPrincipal rawCaller) {
        AuthPrincipal caller = withDepartments(rawCaller);
        Task task = loadTask(taskId, rawCaller);
        requireNotMaker(task, caller);
        boolean offered = !candidateUsersOf(task).isEmpty() || !candidateGroupsOf(task).isEmpty();
        if (!TaskAccess.canAct(caller, task.getAssignee(), candidateUsersOf(task), candidateGroupsOf(task))) {
            throw new ForbiddenException(task.getAssignee() != null && !task.getAssignee().isBlank()
                    ? "This task is assigned to another user."
                    : "This task is not offered to you or to any of your roles.");
        }
        // A person completing a task that was only offered to them takes it, so the record shows who decided.
        boolean unassigned = task.getAssignee() == null || task.getAssignee().isBlank();
        if (unassigned && offered && !caller.isService() && caller.userId() != null) {
            taskService.claim(taskId, caller.userId());
            audit.action(taskId, task.getProcessInstanceId(), caller.userId(), TaskAudit.CLAIMED);
        }
        Map<String, Object> variables = new java.util.HashMap<>(request.variables() != null ? request.variables() : Map.of());
        // Also keep the decision under this step's own name (decision_<stepId>): steps that run side by side each
        // overwrite "decision", so a join that needs all of them to agree reads decision_<stepId> instead.
        if (variables.get(CommonConstants.VAR_DECISION) != null) {
            variables.put(StepVariables.decisionName(task.getTaskDefinitionKey()), variables.get(CommonConstants.VAR_DECISION));
        }
        // Who decided: a signed-in person is always themselves; a backend service may name the person it acts for.
        String actor = caller.isService() ? blankToNull(request.actorId()) : caller.userId();
        // Kept on the instance too, so the end-of-flow callback can tell the owner who made the last decision.
        if (actor != null) {
            variables.put("decidedBy", actor);
        }
        String note = blankToNull(request.comment());
        if (note == null && variables.get(CommonConstants.VAR_REASON) instanceof String reason) {
            note = blankToNull(reason);
        }
        String action = TaskAudit.completionAction(variables.get(CommonConstants.VAR_DECISION));
        audit.action(taskId, task.getProcessInstanceId(), actor, action);
        // Kept on the task itself so the reports can read who decided what without opening every comment.
        if (actor != null) {
            taskService.setVariableLocal(taskId, WorkflowReportService.VAR_DECIDED_BY, actor);
        }
        taskService.setVariableLocal(taskId, WorkflowReportService.VAR_DECIDED_ACTION, action);
        if (note != null) {
            audit.comment(taskId, task.getProcessInstanceId(), actor, note);
        }
        // Throws FlowableObjectNotFoundException if taskId doesn't exist (never created, or
        // already completed and so no longer an active task) — mapped to a 404 by
        // GlobalExceptionHandler.
        taskService.complete(taskId, variables);
    }

    /**
     * Gives a task the caller took from an offered pool back to that pool, so someone else can take it.
     * Only for a task that is offered to users or roles (there is nobody to give a directly assigned step back to:
     * reassign it instead). Allowed for its current assignee, or a SUPER_ADMIN.
     */
    @Transactional
    public void releaseTask(String taskId, AuthPrincipal caller) {
        Task task = loadTask(taskId, caller);
        boolean assigned = task.getAssignee() != null && !task.getAssignee().isBlank();
        if (!assigned) {
            throw new WorkflowException("This task is not assigned to anyone.");
        }
        if (candidateUsersOf(task).isEmpty() && candidateGroupsOf(task).isEmpty()) {
            throw new WorkflowException("This step is assigned directly, so there is no pool to release it to. Reassign it instead.");
        }
        if (caller.isService() || !(caller.isElevated() || task.getAssignee().equals(caller.userId()))) {
            throw new ForbiddenException("Only the person who has this task can release it.");
        }
        taskService.unclaim(taskId);
        audit.action(taskId, task.getProcessInstanceId(), caller.userId(), TaskAudit.RELEASED);
    }

    /** Hands the task to another UAM user. Allowed for its current assignee, or a SUPER_ADMIN. */
    @Transactional
    public void reassignTask(String taskId, String newAssigneeId, AuthPrincipal caller) {
        Task task = loadTask(taskId, caller);
        String assignee = task.getAssignee();
        boolean isAssignee = assignee != null && assignee.equals(caller.userId());
        if (caller.isService() || !(caller.isElevated() || isAssignee)) {
            throw new ForbiddenException("Only the person who has this task, or a super admin, can reassign it.");
        }
        String target = newAssigneeId.trim();
        Map<String, Object> instanceVariables = taskService.getVariables(taskId);
        if (TaskAccess.isFourEyes(instanceVariables) && target.equals(TaskAccess.makerOf(instanceVariables))) {
            throw new ForbiddenException(FourEyesConstants.MAKER_ASSIGN_MESSAGE);
        }
        if (target.equals(assignee)) {
            throw new WorkflowException("The task is already assigned to that user.");
        }
        UamUserDirectory.Lookup lookup = userDirectory.lookup(target);
        if (lookup == UamUserDirectory.Lookup.NOT_FOUND) {
            throw new WorkflowException("'" + target + "' is not a UAM user.");
        }
        if (lookup == UamUserDirectory.Lookup.UNAVAILABLE) {
            throw new com.railcab.resilient.DownstreamUnavailableException(CommonConstants.UAM_DOWNSTREAM,
                    com.railcab.resilient.DownstreamUnavailableException.Reason.FAILED, null);
        }
        taskService.setAssignee(taskId, target);
        audit.action(taskId, task.getProcessInstanceId(), caller.userId(), TaskAudit.REASSIGNED + ":" + target);
        notifier.taskReassigned(taskId, target, caller.userId());
    }

    /**
     * Sends a running request back to the applicant: records who returned it and why on its open step(s), then ends
     * the instance (no end event runs, so nothing is reported as approved or rejected). Allowed for whoever may act on
     * an open step, a SUPER_ADMIN, or a backend service. The applicant fixes the request and submits it again, which
     * starts a new instance.
     */
    @Transactional
    public void returnInstance(String instanceId, String reason, String actorId, AuthPrincipal rawCaller) {
        AuthPrincipal caller = withDepartments(rawCaller);
        requireInstanceVisible(instanceId, rawCaller);
        List<Task> open = taskService.createTaskQuery().processInstanceId(instanceId).includeIdentityLinks().list();
        if (open.isEmpty()) {
            throw new WorkflowException("This request is not waiting on any step, so it cannot be returned.");
        }
        boolean allowed = caller.isService() || caller.isElevated() || open.stream()
                .anyMatch(t -> TaskAccess.canAct(caller, t.getAssignee(), candidateUsersOf(t), candidateGroupsOf(t)));
        if (!allowed) {
            throw new ForbiddenException("You cannot return a request whose current step is not assigned or offered to you.");
        }
        String actor = caller.isService() ? blankToNull(actorId) : caller.userId();
        String note = reason.trim();
        for (Task task : open) {
            audit.action(task.getId(), instanceId, actor, TaskAudit.RETURNED);
            audit.comment(task.getId(), instanceId, actor, note);
        }
        runtimeService.deleteProcessInstance(instanceId, TaskAudit.RETURNED);
    }

    /**
     * The task, if the caller may act on it (the rule for commenting and attaching); otherwise a 403 with {@code denial}.
     */
    public Task requireActionableTask(String taskId, AuthPrincipal rawCaller, String denial) {
        AuthPrincipal caller = withDepartments(rawCaller);
        Task task = loadTask(taskId, rawCaller);
        if (!TaskAccess.canAct(caller, task.getAssignee(), candidateUsersOf(task), candidateGroupsOf(task))) {
            throw new ForbiddenException(denial);
        }
        return task;
    }

    /** Adds a note to an open task, by the caller, if they are allowed to act on it. */
    @Transactional
    public TaskCommentResponse addComment(String taskId, String text, AuthPrincipal rawCaller) {
        AuthPrincipal caller = withDepartments(rawCaller);
        Task task = loadTask(taskId, rawCaller);
        if (!TaskAccess.canAct(caller, task.getAssignee(), candidateUsersOf(task), candidateGroupsOf(task))) {
            throw new ForbiddenException("You cannot comment on a task that is not assigned or offered to you.");
        }
        String author = caller.isService() ? null : caller.userId();
        audit.comment(taskId, task.getProcessInstanceId(), author, text.trim());
        return commentsOf(taskId).stream().reduce((first, second) -> second).orElseThrow();
    }

    public List<TaskCommentResponse> commentsOf(String taskId) {
        return taskService.getTaskComments(taskId, TaskAudit.TYPE_COMMENT).stream()
                .sorted(java.util.Comparator.comparing(org.flowable.engine.task.Comment::getTime))
                .map(c -> new TaskCommentResponse(c.getId(), c.getTaskId(), c.getUserId(), c.getTime(), c.getFullMessage()))
                .toList();
    }

    /**
     * The caller, also holding a token for every department they belong to in their organization (see {@link AssignmentTokens}),
     * so the steps offered to their departments are theirs to see and take.
     */
    private AuthPrincipal withDepartments(AuthPrincipal caller) {
        if (caller == null || caller.isService() || caller.isElevated() || caller.tenantId() == null || caller.tenantId().isBlank()) {
            return caller;
        }
        List<String> tokens = userDirectory.departmentCodesOf(caller.tenantId(), caller.userId()).stream()
                .map(code -> AssignmentTokens.departmentToken(caller.tenantId(), code)).toList();
        return caller.withExtraRoles(tokens);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** The newest request started with this reference (a {@code reference} variable), running or finished. */
    public String findInstanceByReference(String reference) {
        return findInstanceByReference(reference, null);
    }

    /** As above, among the requests the caller's organization may reach. */
    public String findInstanceByReference(String reference, AuthPrincipal caller) {
        if (reference == null || reference.isBlank()) {
            throw new NotFoundException("No request has that reference.");
        }
        var query = historyService.createHistoricProcessInstanceQuery().variableValueEquals(CommonConstants.VAR_REFERENCE, reference.trim());
        TenantQueryScope.apply(query, TenantAccess.scopeOf(caller));
        HistoricProcessInstance found = query
                .orderByProcessInstanceStartTime().desc().listPage(0, 1).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("No request has the reference '" + reference.trim() + "'."));
        return found.getId();
    }

    /** The task, or a 404 when it does not exist or belongs to an organization the caller cannot reach. */
    private Task loadTask(String taskId, AuthPrincipal caller) {
        Task task = taskService.createTaskQuery().taskId(taskId).includeIdentityLinks().includeProcessVariables().singleResult();
        if (task == null || !TenantAccess.canSee(caller, organizationOf(task.getProcessVariables()))) {
            throw new NotFoundException("Task not found: " + taskId);
        }
        return task;
    }

    /** Throws a 404 when {@code taskId} belongs to an organization the caller cannot reach (for comment and attachment lists). */
    public void requireTaskVisible(String taskId, AuthPrincipal caller) {
        if (TenantAccess.scopeOf(caller).unrestricted()) {
            return;
        }
        Task task = taskService.createTaskQuery().taskId(taskId).includeProcessVariables().singleResult();
        if (task != null) {
            if (!TenantAccess.canSee(caller, organizationOf(task.getProcessVariables()))) {
                throw new NotFoundException("Task not found: " + taskId);
            }
            return;
        }
        org.flowable.task.api.history.HistoricTaskInstance done = historyService.createHistoricTaskInstanceQuery()
                .taskId(taskId).singleResult();
        if (done != null && done.getProcessInstanceId() != null) {
            requireInstanceVisible(done.getProcessInstanceId(), caller);
        }
    }

    /**
     * Throws a 404 when the instance belongs to an organization the caller cannot reach. An instance that does not
     * exist passes (the caller's own lookup reports that), so this never reveals whether another organization has it.
     */
    public void requireInstanceVisible(String instanceId, AuthPrincipal caller) {
        if (TenantAccess.scopeOf(caller).unrestricted()) {
            return;
        }
        org.flowable.variable.api.history.HistoricVariableInstance variable = historyService.createHistoricVariableInstanceQuery()
                .processInstanceId(instanceId).variableName(TaskCandidates.ORGANIZATION_VARIABLE).singleResult();
        Object value = variable == null ? null : variable.getValue();
        if (!TenantAccess.canSee(caller, value == null ? null : value.toString())) {
            throw new NotFoundException("Process instance not found: " + instanceId);
        }
    }

    /** The organization stored on an instance's variables, or null. */
    static String organizationOf(Map<String, Object> variables) {
        Object value = variables == null ? null : variables.get(TaskCandidates.ORGANIZATION_VARIABLE);
        return value == null || value.toString().isBlank() ? null : value.toString().trim();
    }

    private static List<String> candidateUsersOf(Task task) {
        return candidatesOf(task, IdentityLinkInfo::getUserId);
    }

    /** UAM role codes the task is offered to ({@code flowable:candidateGroups}). */
    private static List<String> candidateGroupsOf(Task task) {
        return candidatesOf(task, IdentityLinkInfo::getGroupId);
    }

    private static List<String> candidatesOf(Task task, Function<IdentityLinkInfo, String> target) {
        List<? extends IdentityLinkInfo> links = task.getIdentityLinks();
        if (links == null) {
            return List.of();
        }
        return links.stream()
                .filter(link -> IdentityLinkType.CANDIDATE.equals(link.getType()))
                .map(target)
                .filter(value -> value != null && !value.isBlank())
                .distinct()
                .toList();
    }

    public ProcessInstanceResponse getInstance(String instanceId) {
        return getInstance(instanceId, null);
    }

    /** As above; a 404 when the request belongs to an organization the caller cannot reach. */
    public ProcessInstanceResponse getInstance(String instanceId, AuthPrincipal caller) {
        requireInstanceVisible(instanceId, caller);
        ProcessInstance active = runtimeService.createProcessInstanceQuery()
                .processInstanceId(instanceId)
                .singleResult();
        if (active != null) {
            Map<String, Object> variables = runtimeService.getVariables(instanceId);
            return new ProcessInstanceResponse(instanceId, true, variables);
        }

        // Not active — check history so a caller polling this after approval/rejection still
        // gets a useful answer (the outcome + end variables) instead of a bare 404.
        HistoricProcessInstance historic = historyService.createHistoricProcessInstanceQuery()
                .processInstanceId(instanceId)
                .includeProcessVariables()
                .singleResult();
        if (historic != null) {
            return new ProcessInstanceResponse(instanceId, false, historic.getProcessVariables());
        }

        throw new NotFoundException("Process instance not found: " + instanceId);
    }
}
