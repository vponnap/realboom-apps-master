package com.rider.workflowservice.notification;

import org.flowable.bpmn.model.UserTask;

import java.util.Arrays;
import java.util.List;

/**
 * How one step notifies: the channels (a subset of {@link NotificationEvents#CHANNELS}; empty = nothing is sent)
 * and who is told, besides the assignee / offered-to people, when the step goes overdue.
 */
public record StepNotificationSettings(List<String> channels, List<String> escalateTo,
                                       Long remindBeforeMillis, Long repeatEveryMillis, String reassignOnOverdue) {

    public StepNotificationSettings(List<String> channels, List<String> escalateTo) {
        this(channels, escalateTo, null, null, null);
    }

    public static StepNotificationSettings none() {
        return new StepNotificationSettings(List.of(), List.of());
    }

    /**
     * Reads {@code rider:notifyChannels} / {@code rider:escalateTo} from the step. No attribute means
     * {@code defaultChannels}; {@code NONE} means no notifications for that step. Unknown channel names are ignored.
     */
    public static StepNotificationSettings of(UserTask task, List<String> defaultChannels) {
        return of(task, defaultChannels, null, null);
    }

    /** As above; a step that sets no {@code remindBefore} / {@code repeatEvery} uses the given defaults (null = none). */
    public static StepNotificationSettings of(UserTask task, List<String> defaultChannels, Long defaultRemindBefore, Long defaultRepeatEvery) {
        String raw = task == null ? null : task.getAttributeValue(NotificationEvents.EXTENSION_NAMESPACE, NotificationEvents.ATTR_CHANNELS);
        List<String> channels = raw == null || raw.isBlank() ? defaultChannels : parseChannels(raw);
        String escalate = task == null ? null : task.getAttributeValue(NotificationEvents.EXTENSION_NAMESPACE, NotificationEvents.ATTR_ESCALATE_TO);
        Long remind = task == null ? null : isoMillis(task.getAttributeValue(NotificationEvents.EXTENSION_NAMESPACE, NotificationEvents.ATTR_REMIND_BEFORE));
        Long repeat = task == null ? null : isoMillis(task.getAttributeValue(NotificationEvents.EXTENSION_NAMESPACE, NotificationEvents.ATTR_REPEAT_EVERY));
        String reassign = task == null ? null : task.getAttributeValue(NotificationEvents.EXTENSION_NAMESPACE, NotificationEvents.ATTR_REASSIGN_ON_OVERDUE);
        return new StepNotificationSettings(channels, split(escalate), remind != null ? remind : defaultRemindBefore,
                repeat != null ? repeat : defaultRepeatEvery, reassign == null || reassign.isBlank() ? null : reassign.trim());
    }

    /** An ISO-8601 duration such as {@code PT2H} or {@code P1D} in milliseconds; null when blank or not a duration. */
    public static Long isoMillis(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            long millis = javax.xml.datatype.DatatypeFactory.newInstance().newDuration(value.trim()).getTimeInMillis(new java.util.Date(0));
            return millis > 0 ? millis : null;
        } catch (IllegalArgumentException | javax.xml.datatype.DatatypeConfigurationException e) {
            return null;
        }
    }

    /** Channel names in the given text, upper-cased and valid, in the editor's order; NONE gives an empty list. */
    public static List<String> parseChannels(String raw) {
        List<String> requested = split(raw).stream().map(String::toUpperCase).toList();
        return NotificationEvents.CHANNELS.stream().filter(requested::contains).toList();
    }

    public static List<String> split(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split(",")).map(String::trim).filter(v -> !v.isEmpty()).distinct().toList();
    }
}
