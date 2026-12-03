package com.matrimonial.api.dto.engagement;

import jakarta.validation.constraints.NotBlank;

/** Asks the customer's agent to pursue another customer's profile. */
public record AgentRequestCreateRequest(@NotBlank String profileId) {
}
