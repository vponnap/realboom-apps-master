package com.rider.workflowservice.service;

import lombok.RequiredArgsConstructor;
import org.flowable.common.engine.impl.identity.Authentication;
import org.flowable.engine.TaskService;
import org.springframework.stereotype.Component;

/**
 * Writes the history of a task as Flowable comments, which Flowable keeps with the instance (including
 * after it ends). Two comment types: {@code action} (CLAIMED, APPROVED, REJECTED, COMPLETED) and
 * {@code comment} (free text). The author is whoever did it, taken from {@code actorId}.
 */
@Component
@RequiredArgsConstructor
public class TaskAudit {

    public static final String TYPE_ACTION = "action";
    public static final String TYPE_COMMENT = "comment";
    /** A file attached to a task: the message is JSON {documentId, fileName, contentType, sizeBytes}. */
    public static final String TYPE_ATTACHMENT = "attachment";

    public static final String CLAIMED = "CLAIMED";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";
    public static final String COMPLETED = "COMPLETED";
    public static final String RELEASED = "RELEASED";
    /** The request was sent back to the applicant for correction; ends the instance. */
    public static final String RETURNED = "RETURNED";
    /** The request was taken back by its maker before anyone decided; ends the instance. */
    public static final String WITHDRAWN = "WITHDRAWN";
    /** A step was handed to someone automatically when it opened; recorded as {@code ALLOCATED:<user id>}. */
    public static final String ALLOCATED = "ALLOCATED";
    /** Recorded as {@code REASSIGNED:<new assignee user id>}. */
    public static final String REASSIGNED = "REASSIGNED";

    private final TaskService taskService;

    public void action(String taskId, String instanceId, String actorId, String action) {
        add(TYPE_ACTION, taskId, instanceId, actorId, action);
    }

    public void comment(String taskId, String instanceId, String actorId, String text) {
        add(TYPE_COMMENT, taskId, instanceId, actorId, text);
    }

    public void attachment(String taskId, String instanceId, String actorId, String json) {
        add(TYPE_ATTACHMENT, taskId, instanceId, actorId, json);
    }

    /** The decision a completion represents: APPROVED / REJECTED when the variables say so, else COMPLETED. */
    public static String completionAction(Object decision) {
        if (decision != null) {
            String value = decision.toString().trim().toUpperCase();
            if (APPROVED.equals(value) || REJECTED.equals(value)) {
                return value;
            }
        }
        return COMPLETED;
    }

    private void add(String type, String taskId, String instanceId, String actorId, String message) {
        String previous = Authentication.getAuthenticatedUserId();
        try {
            Authentication.setAuthenticatedUserId(actorId);
            taskService.addComment(taskId, instanceId, type, message);
        } finally {
            Authentication.setAuthenticatedUserId(previous);
        }
    }
}
