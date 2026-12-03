package com.rider.workflowservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Sends a request back to the applicant for correction. {@code reason} is what they must fix. {@code actorId} is the
 * reviewer, honoured only when the caller is a backend service acting for them (as with completing a task).
 */
public record ReturnInstanceRequest(@NotBlank @Size(max = 2000) String reason, String actorId) {
}
