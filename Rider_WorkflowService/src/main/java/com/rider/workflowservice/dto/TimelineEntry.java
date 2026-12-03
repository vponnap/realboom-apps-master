package com.rider.workflowservice.dto;

import java.util.Date;

/**
 * One line of a request's history. {@code type} is STARTED, TASK_CREATED, CLAIMED, RELEASED, RETURNED, WITHDRAWN, ATTACHMENT, ALLOCATED (handed over by the allocation rule; its {@code text} is the receiver's user id), REASSIGNED (its
 * {@code text} is the new assignee's user id), COMMENT, COMPLETED or ENDED; the other fields are filled where they apply to that type.
 */
public record TimelineEntry(
        Date at,
        String type,
        String taskId,
        /** The step's name, e.g. "Verify documents". */
        String taskName,
        /** UAM user id of who did it (or, for TASK_CREATED, who the step is assigned to); null if unknown. */
        String actor,
        /** APPROVED / REJECTED (COMPLETED and ENDED entries). */
        String decision,
        /** The comment or reason. */
        String text,
        /** The step's SLA deadline (TASK_CREATED and COMPLETED entries). */
        Date dueDate,
        /** Whether the step missed its deadline (COMPLETED entries; for an open step, TASK_CREATED). */
        Boolean slaBreached,
        /** How long the step was open (COMPLETED entries). */
        Long durationMillis,
        /** The document id of an ATTACHMENT entry (its {@code text} is the file name). */
        String attachmentId
) {

    public TimelineEntry(Date at, String type, String taskId, String taskName, String actor, String decision, String text,
                         Date dueDate, Boolean slaBreached, Long durationMillis) {
        this(at, type, taskId, taskName, actor, decision, text, dueDate, slaBreached, durationMillis, null);
    }
}
