package com.rider.onboardingservice.dto;

import lombok.Data;

@Data
public class CreateSubmissionRequest {
    /** Accepted for old clients but ignored: an anonymous applicant cannot prove an identity. */
    private String userId;

    /**
     * Optional: the public code of the organization the applicant chose from UAM's self-signup list. Resolved by
     * Rider_UAM to an id; a tenant id is never accepted from this body.
     */
    private String organizationCode;

    /**
     * Optional, driver types only: the franchise (from the franchise options of the chosen organization) the driver joins.
     * Accepted only together with an organization and only when Rider_FranchiseService confirms it; absent = company-run.
     */
    private String franchiseId;
}
