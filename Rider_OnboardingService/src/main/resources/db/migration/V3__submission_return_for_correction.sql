-- A reviewer can send a submission back to the applicant for correction (status NEEDS_CORRECTION).
-- return_reason is what the applicant has to fix; previous_workflow_instance_ids keeps the workflow instances of
-- earlier review rounds (comma separated, oldest first) so their history stays reachable after a re-submit.
ALTER TABLE onboarding_submissions ADD COLUMN return_reason VARCHAR(2000);
ALTER TABLE onboarding_submissions ADD COLUMN previous_workflow_instance_ids TEXT;
