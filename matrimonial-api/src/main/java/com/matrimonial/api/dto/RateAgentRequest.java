package com.matrimonial.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** A customer's rating of their own agent: 1 to 5, an optional comment, and optionally the ended proposal it is about. */
public record RateAgentRequest(@Min(1) @Max(5) int score, @Size(max = 1000) String comment, @Size(max = 255) String proposalId) {
}
