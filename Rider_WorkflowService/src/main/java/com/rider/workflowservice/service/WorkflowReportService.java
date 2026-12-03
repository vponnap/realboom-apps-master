package com.rider.workflowservice.service;

import com.rider.workflowservice.common.CommonConstants;
import com.rider.workflowservice.dto.WorkflowReport;
import com.rider.workflowservice.security.AuthPrincipal;
import com.rider.workflowservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.flowable.task.api.history.HistoricTaskInstanceQuery;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the workflow report from what Flowable keeps (historic tasks and instances, open tasks). The person and
 * the decision behind each finished task are the task-local variables {@code decidedBy} / {@code decidedAction}
 * that {@link WorkflowService#completeTask} writes; an older task falls back to its assignee.
 */
@Service
@RequiredArgsConstructor
public class WorkflowReportService {

    /** Most finished tasks / open tasks one report reads, so a huge period cannot exhaust memory. */
    static final int MAX_TASKS = 20_000;
    private static final int PAGE = 1_000;
    public static final String VAR_DECIDED_BY = "decidedBy";
    public static final String VAR_DECIDED_ACTION = "decidedAction";

    private static final ZoneId DAY_ZONE = ZoneId.of("Asia/Kolkata");

    private final HistoryService historyService;
    private final TaskService taskService;
    private final RepositoryService repositoryService;

    public WorkflowReport report(Date from, Date to, String processKey) {
        return report(from, to, processKey, null);
    }

    /** As above, over the requests the caller's organization may reach (its own plus those with no organization). */
    public WorkflowReport report(Date from, Date to, String processKey, AuthPrincipal caller) {
        TenantAccess.Scope scope = TenantAccess.scopeOf(caller);
        Date now = new Date();
        Date end = to == null ? now : to;
        Date start = from == null ? new Date(end.getTime() - 30L * 24 * 60 * 60 * 1000) : from;

        Map<String, String> keysByDefinitionId = new LinkedHashMap<>();
        java.util.function.Function<String, String> keyOf = id ->
                keysByDefinitionId.computeIfAbsent(id, d -> repositoryService.getProcessDefinition(d).getKey());

        // ---- finished tasks in the period ------------------------------------------------------
        List<HistoricTaskInstance> finished = new ArrayList<>();
        boolean truncated = false;
        for (int offset = 0; ; offset += PAGE) {
            HistoricTaskInstanceQuery query = historyService.createHistoricTaskInstanceQuery().finished()
                    .taskCompletedAfter(start).taskCompletedBefore(end).includeTaskLocalVariables()
                    .orderByHistoricTaskInstanceEndTime().desc();
            if (processKey != null && !processKey.isBlank()) {
                query.processDefinitionKey(processKey);
            }
            TenantQueryScope.apply(query, scope);
            List<HistoricTaskInstance> page = query.listPage(offset, PAGE);
            for (HistoricTaskInstance task : page) {
                // A step cut short (the request was returned) was not completed by anyone.
                if (task.getDeleteReason() == null || "completed".equals(task.getDeleteReason())) {
                    finished.add(task);
                }
            }
            if (page.size() < PAGE) {
                break;
            }
            if (offset + PAGE >= MAX_TASKS) {
                truncated = true;
                break;
            }
        }

        Map<String, StepAcc> steps = new LinkedHashMap<>();
        Map<String, ReviewerAcc> reviewers = new LinkedHashMap<>();
        for (HistoricTaskInstance task : finished) {
            long duration = task.getDurationInMillis() == null ? 0 : task.getDurationInMillis();
            boolean hasSla = task.getDueDate() != null;
            boolean breached = hasSla && task.getEndTime() != null && task.getEndTime().after(task.getDueDate());
            String key = keyOf.apply(task.getProcessDefinitionId());

            steps.computeIfAbsent(key + "/" + task.getTaskDefinitionKey(),
                    k -> new StepAcc(key, task.getTaskDefinitionKey(), task.getName())).add(duration, hasSla, breached);

            Map<String, Object> local = task.getTaskLocalVariables();
            String person = local != null && local.get(VAR_DECIDED_BY) instanceof String s && !s.isBlank() ? s : task.getAssignee();
            String action = local != null && local.get(VAR_DECIDED_ACTION) instanceof String a ? a : "";
            reviewers.computeIfAbsent(person == null ? "" : person, k -> new ReviewerAcc(person)).add(duration, action, breached);
        }

        // ---- requests started / finished in the period -------------------------------------------
        long started = instances(processKey, scope).startedAfter(start).startedBefore(end).count();
        long finishedCount = instances(processKey, scope).finished().finishedAfter(start).finishedBefore(end).count();
        long approved = instances(processKey, scope).finished().finishedAfter(start).finishedBefore(end)
                .variableValueEquals(CommonConstants.VAR_DECISION, TaskAudit.APPROVED).count();
        long rejected = instances(processKey, scope).finished().finishedAfter(start).finishedBefore(end)
                .variableValueEquals(CommonConstants.VAR_DECISION, TaskAudit.REJECTED).count();
        long returned = instances(processKey, scope).finished().finishedAfter(start).finishedBefore(end).deleted().count();

        // ---- what is open right now ----------------------------------------------------------------
        List<Task> open = new ArrayList<>();
        for (int offset = 0; offset < MAX_TASKS; offset += PAGE) {
            var query = taskService.createTaskQuery();
            if (processKey != null && !processKey.isBlank()) {
                query.processDefinitionKey(processKey);
            }
            TenantQueryScope.apply(query, scope);
            List<Task> page = query.listPage(offset, PAGE);
            open.addAll(page);
            if (page.size() < PAGE) {
                break;
            }
        }
        Map<String, OpenAcc> openSteps = new LinkedHashMap<>();
        long overdueNow = 0;
        for (Task task : open) {
            String key = keyOf.apply(task.getProcessDefinitionId());
            boolean overdue = task.getDueDate() != null && task.getDueDate().before(now);
            if (overdue) {
                overdueNow++;
            }
            openSteps.computeIfAbsent(key + "/" + task.getTaskDefinitionKey(),
                    k -> new OpenAcc(key, task.getTaskDefinitionKey(), task.getName()))
                    .add(overdue, now.getTime() - task.getCreateTime().getTime());
        }

        return new WorkflowReport(start, end, truncated,
                new WorkflowReport.Totals(started, finishedCount, approved, rejected, returned, open.size(), overdueNow),
                steps.values().stream().map(StepAcc::toStats)
                        .sorted(Comparator.comparingLong(WorkflowReport.StepStats::completed).reversed()).toList(),
                reviewers.values().stream().map(ReviewerAcc::toStats)
                        .sorted(Comparator.comparingLong(WorkflowReport.ReviewerStats::completed).reversed()).toList(),
                openSteps.values().stream().map(OpenAcc::toStats)
                        .sorted(Comparator.comparingLong(WorkflowReport.OpenStepStats::open).reversed()).toList());
    }

    private org.flowable.engine.history.HistoricProcessInstanceQuery instances(String processKey, TenantAccess.Scope scope) {
        var query = historyService.createHistoricProcessInstanceQuery();
        if (processKey != null && !processKey.isBlank()) {
            query.processDefinitionKey(processKey);
        }
        TenantQueryScope.apply(query, scope);
        return query;
    }

    /** A date ({@code 2026-10-01}, whole day in India time) or a full ISO date-time; null for blank. {@code endOfDay} makes a date mean its last moment. */
    public static Date parse(String value, boolean endOfDay) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String v = value.trim();
        try {
            LocalDate day = LocalDate.parse(v);
            return Date.from((endOfDay ? day.plusDays(1) : day).atStartOfDay(DAY_ZONE).toInstant());
        } catch (DateTimeParseException notADate) {
            try {
                return Date.from(OffsetDateTime.parse(v).toInstant());
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("'" + value + "' is not a date (use 2026-10-01) or an ISO date-time.");
            }
        }
    }

    // ---- accumulators ------------------------------------------------------------------------------

    private static final class StepAcc {
        final String processKey;
        final String taskKey;
        final String taskName;
        long completed;
        long totalMillis;
        long maxMillis;
        long withSla;
        long breached;

        StepAcc(String processKey, String taskKey, String taskName) {
            this.processKey = processKey;
            this.taskKey = taskKey;
            this.taskName = taskName;
        }

        void add(long duration, boolean hasSla, boolean wasBreached) {
            completed++;
            totalMillis += duration;
            maxMillis = Math.max(maxMillis, duration);
            if (hasSla) withSla++;
            if (wasBreached) breached++;
        }

        WorkflowReport.StepStats toStats() {
            return new WorkflowReport.StepStats(processKey, taskKey, taskName, completed,
                    completed == 0 ? 0 : totalMillis / completed, maxMillis, withSla, breached);
        }
    }

    private static final class ReviewerAcc {
        final String userId;
        long completed;
        long approved;
        long rejected;
        long totalMillis;
        long breached;

        ReviewerAcc(String userId) {
            this.userId = userId;
        }

        void add(long duration, String action, boolean wasBreached) {
            completed++;
            totalMillis += duration;
            if (TaskAudit.APPROVED.equals(action)) approved++;
            if (TaskAudit.REJECTED.equals(action)) rejected++;
            if (wasBreached) breached++;
        }

        WorkflowReport.ReviewerStats toStats() {
            return new WorkflowReport.ReviewerStats(userId, completed, approved, rejected,
                    completed == 0 ? 0 : totalMillis / completed, breached);
        }
    }

    private static final class OpenAcc {
        final String processKey;
        final String taskKey;
        final String taskName;
        long open;
        long overdue;
        long oldest;

        OpenAcc(String processKey, String taskKey, String taskName) {
            this.processKey = processKey;
            this.taskKey = taskKey;
            this.taskName = taskName;
        }

        void add(boolean isOverdue, long ageMillis) {
            open++;
            if (isOverdue) overdue++;
            oldest = Math.max(oldest, ageMillis);
        }

        WorkflowReport.OpenStepStats toStats() {
            return new WorkflowReport.OpenStepStats(processKey, taskKey, taskName, open, overdue, oldest);
        }
    }
}
