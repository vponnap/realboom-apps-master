package com.rider.workflowservice.notification;

import java.util.List;
import java.util.Set;

/**
 * The NMS event keys Workflow sends, and the channels a step may use. Each event needs templates in NMS
 * (Rider_NMS seeds defaults for these three), one per channel it should reach.
 */
public final class NotificationEvents {

    /** A step opened for someone. Variables: recipientName, taskName, processName, subject, dueDate, taskLink. */
    public static final String TASK_ASSIGNED = "WORKFLOW_TASK_ASSIGNED";
    /** A task was handed to this person. Same variables, plus reassignedBy. */
    public static final String TASK_REASSIGNED = "WORKFLOW_TASK_REASSIGNED";
    /** A step's deadline is close (it set {@code rider:remindBefore}). Same variables as TASK_ASSIGNED. */
    public static final String TASK_DUE_SOON = "WORKFLOW_TASK_DUE_SOON";
    /** A step passed its SLA deadline. Same variables as TASK_ASSIGNED. */
    public static final String TASK_OVERDUE = "WORKFLOW_TASK_OVERDUE";

    /** The NMS channel names (Rider_NMS NotificationChannel), in the order the editor lists them. */
    public static final List<String> CHANNELS = List.of("IN_APP", "FCM_PUSH", "EMAIL", "WHATSAPP", "SMS");
    public static final Set<String> CHANNEL_SET = Set.copyOf(CHANNELS);

    /** Written in {@code rider:notifyChannels} to switch a step's notifications off. */
    public static final String NONE = "NONE";

    /** The namespace of the attributes Workflow adds to a userTask: {@code rider:notifyChannels}, {@code rider:escalateTo}. */
    public static final String EXTENSION_NAMESPACE = "http://rider.com/workflow/extensions";
    public static final String ATTR_CHANNELS = "notifyChannels";
    public static final String ATTR_ESCALATE_TO = "escalateTo";
    /** On an end event: how the request ended (APPROVED or REJECTED), for flows where steps run side by side and no single step decides. */
    public static final String ATTR_OUTCOME = "outcome";
    /** ISO duration before the deadline at which the "due soon" reminder goes out, e.g. PT2H. */
    public static final String ATTR_REMIND_BEFORE = "remindBefore";
    /** ISO duration between repeated overdue notices, e.g. PT4H; absent = the overdue notice goes out once. */
    public static final String ATTR_REPEAT_EVERY = "repeatEvery";
    /** On a userTask: when "true", the owner is told through its callback who the step was allocated to. */
    public static final String ATTR_REPORT_ALLOCATION = "reportAllocation";
    /** UAM user id the task is handed to automatically when it first goes overdue. */
    public static final String ATTR_REASSIGN_ON_OVERDUE = "reassignOnOverdue";

    /** Marks a task whose overdue notice has been sent, so it is sent once. */
    public static final String VAR_OVERDUE_SENT = "slaNotified";
    /** Marks a task whose "due soon" reminder has been sent. */
    public static final String VAR_REMINDER_SENT = "slaReminderSent";
    /** When (epoch milliseconds) the last overdue notice went out, and how many have gone out. */
    public static final String VAR_LAST_NOTICE = "slaLastNoticeAt";
    public static final String VAR_NOTICE_COUNT = "slaNoticeCount";

    private NotificationEvents() {
    }
}
