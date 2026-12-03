-- Matrimony member registrations are verified by a person before the account is created (like drivers): they used to be
-- approved as soon as the form validated. The seeder only decides this when it first creates the type, so a database that
-- already has MATRIMONY_MEMBER is switched here, once. An admin can still change it afterwards in the onboarding-types screen
-- (this migration never runs again).
UPDATE onboarding_types SET requires_review = TRUE WHERE code = 'MATRIMONY_MEMBER';
