package com.rider.workflowservice.service;

import com.rider.workflowservice.common.CommonConstants;
import com.rider.workflowservice.dto.InstanceTimeline;
import com.rider.workflowservice.dto.TimelineEntry;
import com.rider.workflowservice.exception.NotFoundException;
import com.rider.workflowservice.security.AuthPrincipal;
import com.rider.workflowservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.flowable.engine.HistoryService;
import org.flowable.engine.TaskService;
import org.flowable.engine.history.HistoricProcessInstance;
import org.flowable.engine.task.Comment;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Builds the end-to-end history of a process instance from what Flowable keeps (historic instance, historic
 * tasks, and the comments {@link TaskAudit} writes): when it started, each step's creation / claim /
 * completion with who decided and the deadline, every note, and the final outcome. Works for running and
 * ended instances alike.
 */
@Service
@RequiredArgsConstructor
public class InstanceTimelineService {

    private final HistoryService historyService;
    private final TaskService taskService;
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    public InstanceTimeline timeline(String instanceId) {
        return timeline(instanceId, null);
    }

    /** As above; a 404 when the request belongs to an organization the caller cannot reach. */
    public InstanceTimeline timeline(String instanceId, AuthPrincipal caller) {
        HistoricProcessInstance instance = historyService.createHistoricProcessInstanceQuery()
                .processInstanceId(instanceId).includeProcessVariables().singleResult();
        if (instance == null || !TenantAccess.canSee(caller, WorkflowService.organizationOf(instance.getProcessVariables()))) {
            throw new NotFoundException("Process instance not found: " + instanceId);
        }
        List<HistoricTaskInstance> tasks = historyService.createHistoricTaskInstanceQuery()
                .processInstanceId(instanceId).orderByHistoricTaskInstanceStartTime().asc().list();
        List<Comment> comments = taskService.getProcessInstanceComments(instanceId);

        // The action (APPROVED / REJECTED / COMPLETED) a task was completed with, and by whom.
        Map<String, Comment> completions = new HashMap<>();
        for (Comment c : comments) {
            if (TaskAudit.TYPE_ACTION.equals(c.getType()) && c.getTaskId() != null && isCompletion(c.getFullMessage())) {
                completions.put(c.getTaskId(), c);
            }
        }

        Date now = new Date();
        List<TimelineEntry> entries = new ArrayList<>();
        Map<String, Object> variables = instance.getProcessVariables();
        entries.add(new TimelineEntry(instance.getStartTime(), "STARTED", null, null, instance.getStartUserId(),
                null, null, null, null, null));

        Map<String, String> taskNames = new HashMap<>();
        for (HistoricTaskInstance task : tasks) {
            taskNames.put(task.getId(), task.getName());
            boolean open = task.getEndTime() == null;
            Date end = open ? now : task.getEndTime();
            boolean breached = task.getDueDate() != null && end.after(task.getDueDate());
            entries.add(new TimelineEntry(task.getCreateTime(), "TASK_CREATED", task.getId(), task.getName(),
                    task.getAssignee(), null, null, task.getDueDate(), open ? breached : null, null));
            Comment completion = completions.get(task.getId());
            // A step that was cut short (the request was returned) was not completed by anyone.
            boolean cancelled = !open && task.getDeleteReason() != null && !"completed".equals(task.getDeleteReason());
            if (!open && !cancelled) {
                boolean decided = completion != null && !TaskAudit.COMPLETED.equals(completion.getFullMessage());
                entries.add(new TimelineEntry(task.getEndTime(), "COMPLETED", task.getId(), task.getName(),
                        completion != null ? completion.getUserId() : task.getAssignee(),
                        decided ? completion.getFullMessage() : null,
                        null, task.getDueDate(), breached, task.getDurationInMillis()));
            }
        }

        for (Comment c : comments) {
            if (TaskAudit.TYPE_COMMENT.equals(c.getType())) {
                entries.add(new TimelineEntry(c.getTime(), "COMMENT", c.getTaskId(), taskNames.get(c.getTaskId()),
                        c.getUserId(), null, c.getFullMessage(), null, null, null));
            } else if (TaskAudit.TYPE_ATTACHMENT.equals(c.getType())) {
                try {
                    Map<?, ?> json = objectMapper.readValue(c.getFullMessage(), Map.class);
                    entries.add(new TimelineEntry(c.getTime(), "ATTACHMENT", c.getTaskId(), taskNames.get(c.getTaskId()),
                            c.getUserId(), null, String.valueOf(json.get("fileName")), null, null, null,
                            String.valueOf(json.get("documentId"))));
                } catch (Exception ignored) {
                    // an unreadable record is left out of the history rather than breaking it
                }
            } else if (TaskAudit.TYPE_ACTION.equals(c.getType()) && TaskAudit.CLAIMED.equals(c.getFullMessage())) {
                entries.add(new TimelineEntry(c.getTime(), "CLAIMED", c.getTaskId(), taskNames.get(c.getTaskId()),
                        c.getUserId(), null, null, null, null, null));
            } else if (TaskAudit.TYPE_ACTION.equals(c.getType()) && TaskAudit.RETURNED.equals(c.getFullMessage())) {
                entries.add(new TimelineEntry(c.getTime(), "RETURNED", c.getTaskId(), taskNames.get(c.getTaskId()),
                        c.getUserId(), null, null, null, null, null));
            } else if (TaskAudit.TYPE_ACTION.equals(c.getType()) && TaskAudit.WITHDRAWN.equals(c.getFullMessage())) {
                entries.add(new TimelineEntry(c.getTime(), "WITHDRAWN", c.getTaskId(), taskNames.get(c.getTaskId()),
                        c.getUserId(), null, null, null, null, null));
            } else if (TaskAudit.TYPE_ACTION.equals(c.getType()) && TaskAudit.RELEASED.equals(c.getFullMessage())) {
                entries.add(new TimelineEntry(c.getTime(), "RELEASED", c.getTaskId(), taskNames.get(c.getTaskId()),
                        c.getUserId(), null, null, null, null, null));
            } else if (TaskAudit.TYPE_ACTION.equals(c.getType()) && c.getFullMessage() != null
                    && c.getFullMessage().startsWith(TaskAudit.ALLOCATED + ":")) {
                // handed over by the allocation rule, not by a person: no actor, text is who received it
                entries.add(new TimelineEntry(c.getTime(), "ALLOCATED", c.getTaskId(), taskNames.get(c.getTaskId()),
                        null, null, c.getFullMessage().substring(TaskAudit.ALLOCATED.length() + 1),
                        null, null, null));
            } else if (TaskAudit.TYPE_ACTION.equals(c.getType()) && c.getFullMessage() != null
                    && c.getFullMessage().startsWith(TaskAudit.REASSIGNED + ":")) {
                // text carries the new assignee's user id, shown by name in the UI
                entries.add(new TimelineEntry(c.getTime(), "REASSIGNED", c.getTaskId(), taskNames.get(c.getTaskId()),
                        c.getUserId(), null, c.getFullMessage().substring(TaskAudit.REASSIGNED.length() + 1),
                        null, null, null));
            }
        }

        String outcome = null;
        if (instance.getEndTime() != null) {
            Object decision = variables == null ? null : variables.get(CommonConstants.VAR_DECISION);
            outcome = TaskAudit.RETURNED.equals(instance.getDeleteReason()) ? TaskAudit.RETURNED
                    : TaskAudit.WITHDRAWN.equals(instance.getDeleteReason()) ? TaskAudit.WITHDRAWN
                    : decision == null ? null : decision.toString();
            Object reason = variables == null ? null : variables.get(CommonConstants.VAR_REASON);
            entries.add(new TimelineEntry(instance.getEndTime(), "ENDED", null, null, null, outcome,
                    reason instanceof String text && !text.isBlank() ? text : null, null, null, null));
        }

        List<TimelineEntry> ordered = entries.stream()
                .filter(e -> e.at() != null)
                .sorted(Comparator.comparing(TimelineEntry::at))
                .toList();
        Object subjectType = variables == null ? null : variables.get(CommonConstants.VAR_SUBJECT_TYPE);
        Object subjectId = variables == null ? null : variables.get(CommonConstants.VAR_SUBJECT_ID);
        Object reference = variables == null ? null : variables.get(CommonConstants.VAR_REFERENCE);
        return new InstanceTimeline(instanceId, instance.getProcessDefinitionKey(), instance.getProcessDefinitionName(),
                instance.getEndTime() == null, instance.getStartTime(), instance.getEndTime(),
                Objects.toString(subjectType, null), Objects.toString(subjectId, null), Objects.toString(reference, null),
                outcome, ordered);
    }

    private static boolean isCompletion(String message) {
        return TaskAudit.APPROVED.equals(message) || TaskAudit.REJECTED.equals(message) || TaskAudit.COMPLETED.equals(message);
    }
}
