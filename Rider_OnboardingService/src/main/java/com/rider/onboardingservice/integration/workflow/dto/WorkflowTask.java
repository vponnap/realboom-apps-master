package com.rider.onboardingservice.integration.workflow.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/** One entry of GET {workflow.service.url}/workflow/tasks. */
@Data
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class WorkflowTask {
    private String taskId;
    private String processInstanceId;
    private String processKey;
    /** The step's name, e.g. "Verify documents". */
    private String taskName;
    private String createdAt;
    private Map<String, Object> variables;
}
