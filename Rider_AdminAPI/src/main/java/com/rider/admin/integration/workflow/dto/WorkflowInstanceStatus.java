package com.rider.admin.integration.workflow.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/** Response of GET {workflow.service.url}/workflow/instances/{instanceId}. Copied verbatim from Rider_OnboardingService's proven client DTO. */
@Data
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class WorkflowInstanceStatus {
    private String instanceId;
    private boolean active;
    private Map<String, Object> variables;
}
