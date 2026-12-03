package com.rider.workflowservice.service;

import com.rider.workflowservice.notification.NotificationEvents;
import com.rider.workflowservice.notification.StepNotificationSettings;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.EndEvent;
import org.flowable.bpmn.model.ExclusiveGateway;
import org.flowable.bpmn.model.FlowElement;
import org.flowable.bpmn.model.FlowableListener;
import org.flowable.bpmn.model.ImplementationType;
import org.flowable.bpmn.model.InclusiveGateway;
import org.flowable.bpmn.model.ParallelGateway;
import org.flowable.bpmn.model.Process;
import org.flowable.bpmn.model.SequenceFlow;
import org.flowable.bpmn.model.StartEvent;
import org.flowable.bpmn.model.UserTask;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * What a process definition deployed through the admin UI may contain.
 *
 * <p>A BPMN file is executable: script tasks, service tasks, listeners and expressions can run
 * arbitrary code or call any Spring bean. A file edited in a browser must not be able to do that, so
 * this is an allowlist rather than a blocklist -- anything not listed is rejected:
 * <ul>
 *   <li>elements: start / end events, user tasks, exclusive / parallel / inclusive gateways and
 *       sequence flows only (no script, service, call-activity, timer, boundary elements...);</li>
 *   <li>listeners: only the bundled callback, {@code ${workflowCallbackListener}};</li>
 *   <li>flow conditions: plain variable comparisons such as {@code ${decision == 'APPROVED'}} -- no
 *       method calls and no property access, which are the ways an expression reaches beans;</li>
 *   <li>user-task fields (assignee, candidates, ...): literals or a single variable reference.</li>
 * </ul>
 * Files that ship with the service are trusted and are not checked by this class.
 */
final class ProcessDefinitionRules {

    /** The only listener bean a UI-deployed process may reference. */
    static final String ALLOWED_LISTENER = "${workflowCallbackListener}";

    private static final Set<Class<? extends FlowElement>> ALLOWED_ELEMENTS = Set.of(
            StartEvent.class, EndEvent.class, UserTask.class,
            ExclusiveGateway.class, ParallelGateway.class, InclusiveGateway.class, SequenceFlow.class);

    private static final Pattern PROCESS_KEY = Pattern.compile("[A-Za-z][A-Za-z0-9_.-]{0,63}");
    /** ${variable} -- nothing else. */
    private static final Pattern SINGLE_VARIABLE = Pattern.compile("\\$\\{\\s*[A-Za-z_][A-Za-z0-9_]*\\s*}");
    /** A comparison / boolean expression over variables and literals. */
    private static final Pattern CONDITION = Pattern.compile("\\$\\{[A-Za-z0-9_\\s'\"=!<>&|()+\\-*/%,]*}");
    /** identifier immediately followed by '(' is a method or function call. */
    private static final Pattern CALL = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*\\s*\\(");

    private ProcessDefinitionRules() {
    }

    /** Every reason this model may not be deployed; empty when it is acceptable. */
    static List<String> violations(BpmnModel model) {
        List<String> errors = new ArrayList<>();
        if (model.getProcesses().size() != 1) {
            errors.add("The file must contain exactly one process (found " + model.getProcesses().size() + ").");
            return errors;
        }
        Process process = model.getMainProcess();
        if (!PROCESS_KEY.matcher(String.valueOf(process.getId())).matches()) {
            errors.add("The process id must start with a letter and use only letters, digits, '_', '-' or '.' (max 64).");
        }
        if (!process.isExecutable()) {
            errors.add("The process must be executable (isExecutable=\"true\").");
        }
        if (!process.getEventListeners().isEmpty()) {
            errors.add("Process event listeners are not allowed.");
        }
        checkListeners("process", process.getExecutionListeners(), errors);

        for (FlowElement element : process.getFlowElements()) {
            if (!ALLOWED_ELEMENTS.contains(element.getClass())) {
                errors.add("'" + label(element) + "' is a " + element.getClass().getSimpleName()
                        + ", which is not allowed in a process deployed from the admin console.");
                continue;
            }
            checkListeners(label(element), element.getExecutionListeners(), errors);
            if (element instanceof EndEvent end) {
                String outcome = end.getAttributeValue(NotificationEvents.EXTENSION_NAMESPACE, NotificationEvents.ATTR_OUTCOME);
                if (outcome != null && !outcome.isBlank()
                        && !"APPROVED".equalsIgnoreCase(outcome.trim()) && !"REJECTED".equalsIgnoreCase(outcome.trim())) {
                    errors.add("End event '" + label(end) + "': outcome must be APPROVED or REJECTED.");
                }
            }
            if (element instanceof SequenceFlow flow) {
                checkCondition(flow, errors);
            } else if (element instanceof UserTask task) {
                checkUserTask(task, errors);
            }
        }
        return errors;
    }

    private static void checkListeners(String owner, List<FlowableListener> listeners, List<String> errors) {
        for (FlowableListener listener : listeners) {
            boolean allowed = ImplementationType.IMPLEMENTATION_TYPE_DELEGATEEXPRESSION.equals(listener.getImplementationType())
                    && ALLOWED_LISTENER.equals(listener.getImplementation());
            if (!allowed) {
                errors.add("'" + owner + "' has a listener other than " + ALLOWED_LISTENER + ", which is not allowed.");
            }
        }
    }

    private static void checkCondition(SequenceFlow flow, List<String> errors) {
        String expression = flow.getConditionExpression();
        if (expression != null && !expression.isBlank() && !isSafeCondition(expression)) {
            errors.add("The condition of flow '" + label(flow) + "' must only compare variables and literals, e.g. "
                    + "${decision == 'APPROVED'} (no method calls or property access).");
        }
        if (flow.getSkipExpression() != null && !flow.getSkipExpression().isBlank()) {
            errors.add("Skip expressions are not allowed (flow '" + label(flow) + "').");
        }
    }

    private static void checkUserTask(UserTask task, List<String> errors) {
        if (!task.getTaskListeners().isEmpty()) {
            errors.add("Task listeners are not allowed (task '" + label(task) + "').");
        }
        check(task, "assignee", task.getAssignee(), errors);
        check(task, "owner", task.getOwner(), errors);
        check(task, "formKey", task.getFormKey(), errors);
        check(task, "dueDate", task.getDueDate(), errors);
        String due = task.getDueDate();
        if (due != null && !due.isBlank() && !due.contains("${") && !due.contains("#{") && !isValidDueDate(due)) {
            errors.add("Task '" + label(task) + "': the SLA (dueDate) must be an ISO duration such as PT8H (8 hours), "
                    + "P1D (1 day) or P2DT12H between 1 minute and 365 days, or an ISO date-time.");
        }
        check(task, "category", task.getCategory(), errors);
        task.getCandidateUsers().forEach(v -> check(task, "candidateUsers", v, errors));
        task.getCandidateGroups().forEach(v -> check(task, "candidateGroups", v, errors));
        checkOneKindOfAssignment(task, errors);
        checkNotifyChannels(task, errors);
        checkReminderDurations(task, errors);
    }

    /**
     * A step is for ONE of: a person (assignee), several people (candidateUsers), roles or departments. Mixing them would
     * leave unclear who a step is really for, so it is rejected (this is also what the editor enforces). The retired
     * {@code group:<code>} form is refused too: UAM groups no longer exist, so offer the step to a department or a role.
     */
    private static void checkOneKindOfAssignment(UserTask task, List<String> errors) {
        boolean person = task.getAssignee() != null && !task.getAssignee().isBlank();
        boolean people = !task.getCandidateUsers().isEmpty();
        boolean retiredGroup = task.getCandidateGroups().stream().anyMatch(AssignmentTokens::isRetiredGroup);
        boolean departments = task.getCandidateGroups().stream().anyMatch(AssignmentTokens::isDepartment);
        boolean roles = task.getCandidateGroups().stream()
                .anyMatch(v -> !AssignmentTokens.isRetiredGroup(v) && !AssignmentTokens.isDepartment(v));
        if (retiredGroup) {
            errors.add("Task '" + label(task) + "': groups no longer exist, so a step cannot be offered to a 'group:' value. "
                    + "Offer it to a department or a role instead.");
        }
        int kinds = (person ? 1 : 0) + (people ? 1 : 0) + (roles ? 1 : 0) + (departments ? 1 : 0);
        if (kinds > 1) {
            errors.add("Task '" + label(task) + "': choose only one of assignee, offered-to users, offered-to roles or "
                    + "offered-to departments, not a mix.");
        }
    }

    /** {@code rider:notifyChannels} lists NMS channels, or NONE alone to switch the step's notifications off. */
    private static void checkNotifyChannels(UserTask task, List<String> errors) {
        String raw = task.getAttributeValue(NotificationEvents.EXTENSION_NAMESPACE, NotificationEvents.ATTR_CHANNELS);
        if (raw == null || raw.isBlank()) {
            return;
        }
        List<String> values = StepNotificationSettings.split(raw).stream().map(String::toUpperCase).toList();
        for (String value : values) {
            if (!NotificationEvents.NONE.equals(value) && !NotificationEvents.CHANNEL_SET.contains(value)) {
                errors.add("Task '" + label(task) + "': notification channel '" + value + "' is not one of "
                        + String.join(", ", NotificationEvents.CHANNELS) + " (or NONE).");
            }
        }
        if (values.contains(NotificationEvents.NONE) && values.size() > 1) {
            errors.add("Task '" + label(task) + "': NONE cannot be combined with other notification channels.");
        }
    }

    /** {@code rider:remindBefore} / {@code rider:repeatEvery} are ISO durations; a repeat is at least 15 minutes (it would otherwise spam). */
    private static void checkReminderDurations(UserTask task, List<String> errors) {
        for (String attribute : new String[]{NotificationEvents.ATTR_REMIND_BEFORE, NotificationEvents.ATTR_REPEAT_EVERY}) {
            String raw = task.getAttributeValue(NotificationEvents.EXTENSION_NAMESPACE, attribute);
            if (raw == null || raw.isBlank()) {
                continue;
            }
            Long millis = StepNotificationSettings.isoMillis(raw);
            if (millis == null || millis < MIN_SLA_MILLIS || millis > MAX_SLA_MILLIS) {
                errors.add("Task '" + label(task) + "': " + attribute + " must be an ISO duration such as PT2H or P1D between 1 minute and 365 days.");
            } else if (NotificationEvents.ATTR_REPEAT_EVERY.equals(attribute) && millis < 15 * 60_000L) {
                errors.add("Task '" + label(task) + "': repeatEvery must be at least 15 minutes (PT15M).");
            }
        }
    }

    private static void check(UserTask task, String field, String value, List<String> errors) {
        if (value != null && !isLiteralOrVariable(value)) {
            errors.add("Task '" + label(task) + "': " + field + " must be a plain value or a single ${variable}.");
        }
    }

    /** An ISO-8601 duration ("PT8H", "P2D") counted from when the task is created, or a fixed ISO date-time. */
    /** An SLA duration must be between one minute and 365 days (the Rider_Web editor offers the same range). */
    static final long MIN_SLA_MILLIS = 60_000L;
    static final long MAX_SLA_MILLIS = 365L * 24 * 60 * 60 * 1000;

    static boolean isValidDueDate(String value) {
        String v = value.trim();
        try {
            javax.xml.datatype.Duration duration = javax.xml.datatype.DatatypeFactory.newInstance().newDuration(v);
            if (!v.startsWith("P")) {
                return false;
            }
            long millis = duration.getTimeInMillis(new java.util.Date(0));
            return millis >= MIN_SLA_MILLIS && millis <= MAX_SLA_MILLIS;
        } catch (IllegalArgumentException | javax.xml.datatype.DatatypeConfigurationException e) {
            // not a duration: maybe a date-time
        }
        try {
            java.time.OffsetDateTime.parse(v);
            return true;
        } catch (java.time.format.DateTimeParseException e) {
            // fall through
        }
        try {
            java.time.LocalDateTime.parse(v);
            return true;
        } catch (java.time.format.DateTimeParseException e) {
            return false;
        }
    }

    /** A literal (no expression markers) or exactly one variable reference. */
    static boolean isLiteralOrVariable(String value) {
        if (!value.contains("${") && !value.contains("#{")) return true;
        return SINGLE_VARIABLE.matcher(value.trim()).matches();
    }

    static boolean isSafeCondition(String expression) {
        String e = expression.trim();
        return CONDITION.matcher(e).matches() && !CALL.matcher(e).find();
    }

    private static String label(FlowElement element) {
        String name = element.getName();
        return name != null && !name.isBlank() ? name : element.getId();
    }
}
