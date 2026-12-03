package com.rider.workflowservice.service;

import com.rider.workflowservice.common.CommonConstants;
import org.flowable.task.api.TaskQuery;

import java.util.Date;

/**
 * Optional narrowing of the task list: {@code q} matches the request's reference or its subject id (part of it,
 * any case), {@code step} part of the step's name, and the dates when the task was created.
 */
public record TaskFilter(String q, String step, Date createdAfter, Date createdBefore) {

    public static final TaskFilter NONE = new TaskFilter(null, null, null, null);

    void applyTo(TaskQuery query) {
        if (q != null && !q.isBlank()) {
            String like = "%" + q.trim() + "%";
            query.or().processVariableValueLikeIgnoreCase(CommonConstants.VAR_REFERENCE, like)
                    .processVariableValueLikeIgnoreCase(CommonConstants.VAR_SUBJECT_ID, like).endOr();
        }
        if (step != null && !step.isBlank()) {
            query.taskNameLikeIgnoreCase("%" + step.trim() + "%");
        }
        if (createdAfter != null) {
            query.taskCreatedAfter(createdAfter);
        }
        if (createdBefore != null) {
            query.taskCreatedBefore(createdBefore);
        }
    }
}
