package com.rider.onboardingservice.dto;

import jakarta.validation.constraints.Size;

/**
 * Body of the staff and franchise-owner "onboard a driver" calls. The organization is never in the body: it is the
 * caller's token organization.
 *
 * @param franchiseId the franchise the driver joins (optional for staff, required for an owner, who may name only their own)
 */
public record CreateDriverSubmissionRequest(@Size(max = 64) String franchiseId) {
}
