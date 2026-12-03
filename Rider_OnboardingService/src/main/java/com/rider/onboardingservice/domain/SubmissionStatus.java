package com.rider.onboardingservice.domain;

public enum SubmissionStatus {
    IN_PROGRESS,
    SUBMITTED,
    UNDER_REVIEW,
    APPROVED,
    REJECTED,
    // Required-field validation (or human review) passed, but creating the actual Rider_UAM
    // account (and/or the downstream Customer/Driver profile row) failed afterward -- distinct
    // from REJECTED (an applicant-fixable content problem) so an admin can see this is an
    // infrastructure failure to retry, not something to send back to the applicant.
    ACCOUNT_CREATION_FAILED,
    // A reviewer sent the submission back to the applicant: they fix what return_reason says and submit again,
    // which starts a new review. Distinct from REJECTED (a final no) and IN_PROGRESS (never submitted).
    NEEDS_CORRECTION
}
