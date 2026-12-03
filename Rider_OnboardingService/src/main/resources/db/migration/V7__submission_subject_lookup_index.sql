-- Recording a signup completed elsewhere (POST /api/v1/internal/submissions/record, e.g. a customer an agent added in the
-- matrimony ops app) looks up the existing submission of a type for an account in an organization, so a repeat updates it
-- instead of creating a second one.
CREATE INDEX IF NOT EXISTS idx_onboarding_submissions_type_subject
    ON onboarding_submissions(type_code, subject_id, tenant_id);
