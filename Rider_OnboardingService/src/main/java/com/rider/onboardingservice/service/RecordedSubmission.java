package com.rider.onboardingservice.service;

import com.rider.onboardingservice.dto.SubmissionResponse;

/**
 * Outcome of recording a completed signup.
 *
 * @param submission the stored submission
 * @param created    true when a new submission was created, false when an existing one was updated
 */
public record RecordedSubmission(SubmissionResponse submission, boolean created) {
}
