package com.rider.workflowservice.dto;

import java.util.Map;

public record ProcessInstanceResponse(
        String instanceId,
        boolean active,
        Map<String, Object> variables
) {
}
