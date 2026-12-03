package com.rider.onboardingservice.integration.workflow.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Body for POST {workflow.service.url}/workflow/tasks/{taskId}/complete. {@code actorId} is the admin who
 * pressed Approve / Reject: this service calls Workflow with its own service identity, so the workflow
 * history would otherwise not know who decided. {@code comment} is the note that goes with the decision.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CompleteTaskRequest {
    private Map<String, Object> variables;
    private String actorId;
    private String comment;

    public CompleteTaskRequest(Map<String, Object> variables) {
        this(variables, null, null);
    }
}
