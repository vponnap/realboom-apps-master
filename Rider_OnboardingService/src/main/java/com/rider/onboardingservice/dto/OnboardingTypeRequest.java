package com.rider.onboardingservice.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class OnboardingTypeRequest {
    @NotBlank
    private String code;
    @NotBlank
    private String displayName;
    private boolean requiresReview = true;
    /** Optional: the workflow process that reviews this type (default generic-review). */
    private String workflowProcessKey;
}
