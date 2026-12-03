package com.rider.workflowservice.dto;

import jakarta.validation.constraints.NotBlank;

/** Hands a task to another person, by UAM user id. */
public record ReassignRequest(@NotBlank String userId) {
}
