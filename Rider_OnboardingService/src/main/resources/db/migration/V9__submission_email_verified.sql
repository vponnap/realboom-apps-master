-- The email address an applicant proved they control (public matrimony sign-up), set by the service when it spends the
-- verification token. A resubmit after a failed account step for the same address does not need a new code.
ALTER TABLE onboarding_submissions ADD COLUMN email_verified_for VARCHAR(254) NULL;
