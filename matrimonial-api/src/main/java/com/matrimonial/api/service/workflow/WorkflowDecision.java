package com.matrimonial.api.service.workflow;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.Map;

/** What Rider_WorkflowService posts back when a flow ends. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record WorkflowDecision(String instanceId, String subjectType, String subjectId, String decision,
                               Map<String, Object> variables) {

    public Map<String, Object> variables() {
        return variables == null ? Map.of() : variables;
    }
}
