-- A short, quotable reference for every submission (the applicant and support quote this, not the long id),
-- e.g. DRV-2026-000042: type prefix, year of submission, then a running number from one sequence.
CREATE SEQUENCE onboarding_reference_seq START 1;

ALTER TABLE onboarding_submissions ADD COLUMN reference VARCHAR(40);

-- Existing submissions get one too, in the order they were created.
WITH numbered AS (
    SELECT id, type_code, EXTRACT(YEAR FROM created_at)::int AS yr, nextval('onboarding_reference_seq') AS n
    FROM (SELECT id, type_code, created_at FROM onboarding_submissions ORDER BY created_at, id) ordered
)
UPDATE onboarding_submissions s
SET reference = CASE s.type_code WHEN 'DRIVER' THEN 'DRV' WHEN 'CUSTOMER' THEN 'CUS' ELSE UPPER(LEFT(s.type_code, 3)) END
                || '-' || numbered.yr || '-' || LPAD(numbered.n::text, 6, '0')
FROM numbered
WHERE s.id = numbered.id;

CREATE UNIQUE INDEX uq_onboarding_submissions_reference ON onboarding_submissions(reference);
