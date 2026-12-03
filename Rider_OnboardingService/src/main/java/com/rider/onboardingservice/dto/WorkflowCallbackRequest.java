package com.rider.onboardingservice.dto;

import lombok.Data;

import java.util.Map;

/** Body posted by Rider_WorkflowService's ExecutionListener to POST /internal/workflow-callback. */
@Data
public class WorkflowCallbackRequest {
    private String instanceId;
    private String subjectType;
    private String subjectId;
    private String decision;
    private Map<String, Object> variables;
}
