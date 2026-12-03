package com.rider.workflowservice.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

/**
 * Generic starter payload for any deployed process, not just generic-review — subjectType/
 * subjectId/callbackUrl are merged into the process variables under those exact names, so any
 * BPMN process this engine ever hosts can rely on their presence.
 */
public record StartProcessInstanceRequest(
        @NotBlank String subjectType,
        @NotBlank String subjectId,
        @NotBlank String callbackUrl,
        Map<String, Object> variables
) {
}
