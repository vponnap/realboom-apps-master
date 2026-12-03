package com.rider.workflowservice.notification;

import com.rider.workflowservice.common.CommonConstants;
import com.rider.workflowservice.service.TaskAudit;
import com.rider.workflowservice.service.TaskCandidates;
import com.rider.workflowservice.service.UamUserDirectory;
import lombok.extern.slf4j.Slf4j;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.FlowElement;
import org.flowable.bpmn.model.UserTask;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.TaskService;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.identitylink.api.IdentityLinkInfo;
import org.flowable.identitylink.api.IdentityLinkType;
import org.flowable.task.api.Task;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;

/**
 * Tells people about their tasks, through the channels each step names ({@code rider:notifyChannels}):
 * when a step opens for them, when a task is handed to them, and when a step passes its SLA deadline (then also
 * the step's {@code rider:escalateTo} people). Everything is best effort and off the request thread: a
 * notification failing never changes what happens to the task.
 */
@Slf4j
@Component
public class TaskNotifier {

    private static final int MAX_RECIPIENTS = 50;
    private static final int OVERDUE_BATCH = 200;
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm");

    private final TaskService taskService;
    private final RepositoryService repositoryService;
    private final UamUserDirectory userDirectory;
    private final TaskCandidates taskCandidates;
    private final NmsNotificationClient nms;
    private final Executor executor;
    private final boolean enabled;
    private final WorkflowSettings settings;
    private final String webBaseUrl;
    private final ZoneId zone;
    private final TaskAudit audit;
    private final com.rider.workflowservice.service.SchedulerLock lock;
    private final Long defaultRemindBefore;
    private final Long defaultRepeatEvery;
    private final int maxRepeats;

    public TaskNotifier(TaskService taskService, RepositoryService repositoryService, UamUserDirectory userDirectory,
                        NmsNotificationClient nms, @org.springframework.beans.factory.annotation.Qualifier("notificationExecutor") Executor executor,
                        @Value("${workflow.notifications.enabled:true}") boolean enabled,
                        WorkflowSettings settings,
                        @Value("${workflow.notifications.web-base-url:}") String webBaseUrl,
                        @Value("${workflow.notifications.zone:Asia/Kolkata}") String zone,
                        TaskAudit audit,
                        com.rider.workflowservice.service.SchedulerLock lock,
                        @Value("${workflow.notifications.default-remind-before:}") String defaultRemindBefore,
                        @Value("${workflow.notifications.default-repeat-every:}") String defaultRepeatEvery,
                        @Value("${workflow.notifications.max-repeats:10}") int maxRepeats,
                        TaskCandidates taskCandidates) {
        this.taskCandidates = taskCandidates;
        this.audit = audit;
        this.lock = lock;
        this.defaultRemindBefore = StepNotificationSettings.isoMillis(defaultRemindBefore);
        this.defaultRepeatEvery = StepNotificationSettings.isoMillis(defaultRepeatEvery);
        this.maxRepeats = Math.max(maxRepeats, 1);
        this.taskService = taskService;
        this.repositoryService = repositoryService;
        this.userDirectory = userDirectory;
        this.nms = nms;
        this.executor = executor;
        this.enabled = enabled;
        this.settings = settings;
        this.webBaseUrl = webBaseUrl == null ? "" : webBaseUrl.trim().replaceAll("/+$", "");
        this.zone = ZoneId.of(zone);
    }

    /** A step opened: tell whoever it is assigned or offered to. Runs after the engine commits, in the background. */
    public void taskCreated(String taskId) {
        afterCommit(() -> notifyTask(taskId, NotificationEvents.TASK_ASSIGNED, null, false));
    }

    /** A task was handed to {@code newAssigneeId}: tell them, naming who handed it over. */
    public void taskReassigned(String taskId, String newAssigneeId, String byUserId) {
        afterCommit(() -> {
            Task task = loadTask(taskId);
            if (task == null) {
                return;
            }
            StepNotificationSettings settings = settingsOf(task);
            Map<String, String> variables = variablesOf(task);
            variables.put("reassignedBy", byUserId == null ? "" : userDirectory.contactOf(byUserId).map(UamUserDirectory.Contact::name).orElse(""));
            sendTo(Set.of(newAssigneeId), settings.channels(), NotificationEvents.TASK_REASSIGNED, variables);
        });
    }

    /**
     * The periodic check on deadlines: sends "due soon" reminders, announces tasks that went overdue (once, then
     * again every {@code rider:repeatEvery} up to a cap), and hands a task to {@code rider:reassignOnOverdue} the
     * first time it is found overdue. Marks are kept on the task, so a restart never repeats a notice.
     */
    @Scheduled(fixedDelayString = "${workflow.notifications.overdue-scan-ms:300000}",
            initialDelayString = "${workflow.notifications.overdue-scan-initial-ms:60000}")
    public void scanOverdue() {
        // With several instances running, only one does each round; the others skip it (see SchedulerLock).
        if (!lock.tryAcquire(OVERDUE_SCAN_LOCK, OVERDUE_SCAN_LEASE_MILLIS)) {
            return;
        }
        try {
            scanDueSoon();
            scanOverdueTasks();
        } catch (Exception e) {
            log.warn("workflow.notification.overdue-scan-failed reason={}", e.getMessage());
        } finally {
            lock.release(OVERDUE_SCAN_LOCK);
        }
    }

    static final String OVERDUE_SCAN_LOCK = "overdue-scan";
    /** Longer than any one scan should take; if the holder dies, another instance takes over after this. */
    private static final long OVERDUE_SCAN_LEASE_MILLIS = 4 * 60_000L;

    /** How far ahead the scan looks for deadlines that are near. */
    private static final long DUE_SOON_LOOKAHEAD_MILLIS = 7L * 24 * 60 * 60 * 1000;

    private void scanDueSoon() {
        if (!enabled) {
            return;
        }
        Date now = new Date();
        List<Task> upcoming = taskService.createTaskQuery().taskDueAfter(now)
                .taskDueBefore(new Date(now.getTime() + DUE_SOON_LOOKAHEAD_MILLIS))
                .includeTaskLocalVariables().orderByTaskDueDate().asc().listPage(0, OVERDUE_BATCH);
        for (Task task : upcoming) {
            if (task.getTaskLocalVariables() != null && task.getTaskLocalVariables().containsKey(NotificationEvents.VAR_REMINDER_SENT)) {
                continue;
            }
            Long before = settingsOf(task).remindBeforeMillis();
            if (before == null || task.getDueDate().getTime() - before > now.getTime()) {
                continue;
            }
            taskService.setVariableLocal(task.getId(), NotificationEvents.VAR_REMINDER_SENT, now.getTime());
            notifyTask(task.getId(), NotificationEvents.TASK_DUE_SOON, null, false);
        }
    }

    private void scanOverdueTasks() {
        Date now = new Date();
        List<Task> overdue = taskService.createTaskQuery().taskDueBefore(now)
                .includeTaskLocalVariables().includeIdentityLinks().orderByTaskDueDate().asc()
                .listPage(0, OVERDUE_BATCH);
        for (Task task : overdue) {
            Map<String, Object> local = task.getTaskLocalVariables() == null ? Map.of() : task.getTaskLocalVariables();
            StepNotificationSettings settings = settingsOf(task);
            if (!local.containsKey(NotificationEvents.VAR_OVERDUE_SENT)) {
                // Mark first: a crash after this loses one notice, never repeats it every scan.
                taskService.setVariableLocal(task.getId(), NotificationEvents.VAR_OVERDUE_SENT, now.toString());
                taskService.setVariableLocal(task.getId(), NotificationEvents.VAR_LAST_NOTICE, now.getTime());
                taskService.setVariableLocal(task.getId(), NotificationEvents.VAR_NOTICE_COUNT, 1);
                if (settings.reassignOnOverdue() != null && !settings.reassignOnOverdue().equals(task.getAssignee())) {
                    reassignAutomatically(task, settings.reassignOnOverdue());
                }
                if (enabled) {
                    notifyTask(task.getId(), NotificationEvents.TASK_OVERDUE, null, true);
                }
            } else if (enabled && settings.repeatEveryMillis() != null) {
                long last = local.get(NotificationEvents.VAR_LAST_NOTICE) instanceof Number n ? n.longValue() : 0L;
                int count = local.get(NotificationEvents.VAR_NOTICE_COUNT) instanceof Number n ? n.intValue() : 1;
                if (count < maxRepeats && now.getTime() - last >= settings.repeatEveryMillis()) {
                    taskService.setVariableLocal(task.getId(), NotificationEvents.VAR_LAST_NOTICE, now.getTime());
                    taskService.setVariableLocal(task.getId(), NotificationEvents.VAR_NOTICE_COUNT, count + 1);
                    notifyTask(task.getId(), NotificationEvents.TASK_OVERDUE, null, true);
                }
            }
        }
    }

    /** Hands an overdue task to the step's escalation person and records it, with nobody as the actor, in the history. */
    private void reassignAutomatically(Task task, String newAssigneeId) {
        taskService.setAssignee(task.getId(), newAssigneeId);
        audit.action(task.getId(), task.getProcessInstanceId(), null, TaskAudit.REASSIGNED + ":" + newAssigneeId);
        if (enabled) {
            Map<String, String> variables = variablesOf(task);
            variables.put("reassignedBy", "Automatic escalation (overdue)");
            sendTo(Set.of(newAssigneeId), settingsOf(task).channels(), NotificationEvents.TASK_REASSIGNED, variables);
        }
        log.info("workflow.task.auto-reassigned taskId={} to={}", task.getId(), newAssigneeId);
    }

    // ---- internals ---------------------------------------------------------------------------

    private void notifyTask(String taskId, String event, String ignored, boolean includeEscalation) {
        Task task = loadTask(taskId);
        if (task == null) {
            return;
        }
        StepNotificationSettings settings = settingsOf(task);
        if (settings.channels().isEmpty()) {
            return;
        }
        Set<String> recipients;
        try {
            recipients = new LinkedHashSet<>(recipientsOf(task));
        } catch (com.railcab.resilient.DownstreamUnavailableException e) {
            // UAM could not say who holds the role this step is offered to. That is not "nobody": say so,
            // so the missed notice can be traced (the task itself is already created and assigned in the engine).
            log.warn("workflow.notification.recipients-unresolved event={} taskId={} reason={}", event, taskId, e.getMessage());
            return;
        }
        if (includeEscalation) {
            recipients.addAll(settings.escalateTo());
        }
        sendTo(recipients, settings.channels(), event, variablesOf(task));
    }

    private void sendTo(Set<String> userIds, List<String> channels, String event, Map<String, String> variables) {
        if (!enabled || channels.isEmpty()) {
            return;
        }
        int sent = 0;
        for (String userId : userIds) {
            if (sent++ >= MAX_RECIPIENTS) {
                log.warn("workflow.notification.recipient-cap event={} cap={}", event, MAX_RECIPIENTS);
                break;
            }
            UamUserDirectory.Contact contact = userDirectory.contactOf(userId).orElse(null);
            // Only the channels this person can actually be reached on.
            List<String> usable = new ArrayList<>();
            for (String channel : channels) {
                boolean ok = switch (channel) {
                    case "EMAIL" -> contact != null && contact.email() != null;
                    case "SMS", "WHATSAPP" -> contact != null && contact.phone() != null;
                    default -> true;
                };
                if (ok) {
                    usable.add(channel);
                }
            }
            if (usable.isEmpty()) {
                continue;
            }
            Map<String, String> perPerson = new LinkedHashMap<>(variables);
            perPerson.put("recipientName", contact != null && contact.name() != null ? contact.name() : "");
            nms.send(new NmsMessage(event, perPerson, List.of(userId),
                    contact != null && contact.email() != null ? List.of(contact.email()) : null,
                    contact != null ? contact.phone() : null, usable));
        }
    }

    /** The people a task is for: its assignee, else the users and role holders it is offered to. */
    private Set<String> recipientsOf(Task task) {
        return taskCandidates.of(task);
    }

    private StepNotificationSettings settingsOf(Task task) {
        try {
            BpmnModel model = repositoryService.getBpmnModel(task.getProcessDefinitionId());
            FlowElement element = model == null ? null : model.getFlowElement(task.getTaskDefinitionKey());
            return StepNotificationSettings.of(element instanceof UserTask userTask ? userTask : null,
                    settings.notificationDefaultChannels(), defaultRemindBefore, defaultRepeatEvery);
        } catch (Exception e) {
            return new StepNotificationSettings(settings.notificationDefaultChannels(), List.of());
        }
    }

    private Map<String, String> variablesOf(Task task) {
        Map<String, Object> processVariables = taskService.getVariables(task.getId());
        ProcessDefinition definition = repositoryService.getProcessDefinition(task.getProcessDefinitionId());
        Map<String, String> v = new LinkedHashMap<>();
        v.put("taskName", task.getName() == null ? "" : task.getName());
        v.put("processName", definition.getName() != null ? definition.getName() : definition.getKey());
        Object type = processVariables.get(CommonConstants.VAR_SUBJECT_TYPE);
        Object id = processVariables.get(CommonConstants.VAR_SUBJECT_ID);
        Object reference = processVariables.get(CommonConstants.VAR_REFERENCE);
        // The short reference when the starter gave one, else the subject type and id.
        v.put("subject", reference != null && !reference.toString().isBlank() ? reference.toString()
                : (type == null ? "" : type + " ") + (id == null ? "" : id));
        v.put("dueDate", task.getDueDate() == null ? "" : WHEN.format(task.getDueDate().toInstant().atZone(zone)));
        v.put("taskLink", webBaseUrl.isEmpty() ? "" : webBaseUrl + "/workflow/tasks");
        return v;
    }

    private Task loadTask(String taskId) {
        try {
            return taskService.createTaskQuery().taskId(taskId).includeIdentityLinks().singleResult();
        } catch (Exception e) {
            log.warn("workflow.notification.task-lookup-failed taskId={} reason={}", taskId, e.getMessage());
            return null;
        }
    }

    /** Runs {@code work} on the notification thread once the surrounding transaction commits (or now, when there is none). */
    private void afterCommit(Runnable work) {
        if (!enabled) {
            return;
        }
        Runnable guarded = () -> {
            try {
                executor.execute(() -> {
                    try {
                        work.run();
                    } catch (Exception e) {
                        log.warn("workflow.notification.failed reason={}", e.getMessage());
                    }
                });
            } catch (Exception e) {
                log.warn("workflow.notification.rejected reason={}", e.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    guarded.run();
                }
            });
        } else {
            guarded.run();
        }
    }
}
