package com.rider.onboardingservice.integration.workflow.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/** Body for POST {workflow.service.url}/workflow/processes/{processKey}/instances. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StartInstanceRequest {
    private String subjectType;
    private String subjectId;
    private String callbackUrl;
    private Map<String, Object> variables;
}
