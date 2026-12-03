package com.rider.onboardingservice.dto;

import lombok.Data;

/** Body of POST /api/v1/onboarding/admin/onboarding-reviews/{submissionId}/return. */
@Data
public class ReturnRequest {
    /** What the applicant must fix; required. */
    private String reason;
}
