package com.rider.workflowservice.dto;

import java.util.Map;

/** Body POSTed to a process instance's callbackUrl when it completes. See
 * com.rider.workflowservice.flowable.WorkflowCallbackListener. */
public record CallbackPayload(
        String instanceId,
        Object subjectType,
        Object subjectId,
        Object decision,
        Map<String, Object> variables
) {
}
