package com.rider.admin.integration.workflow.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/** One entry of GET {workflow.service.url}/workflow/tasks. Copied verbatim from Rider_OnboardingService's proven client DTO. */
@Data
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class WorkflowTask {
    private String taskId;
    private String processInstanceId;
    private String processKey;
    private String createdAt;
    private Map<String, Object> variables;
}
