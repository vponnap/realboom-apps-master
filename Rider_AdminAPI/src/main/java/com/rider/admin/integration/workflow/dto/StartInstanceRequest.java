package com.rider.admin.integration.workflow.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/** Body for POST {workflow.service.url}/workflow/processes/{processKey}/instances. Copied verbatim from Rider_OnboardingService's proven client DTO. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StartInstanceRequest {
    private String subjectType;
    private String subjectId;
    private String callbackUrl;
    private Map<String, Object> variables;
}
