-- TEST ONLY (src/test/resources; never on the production classpath). V8 removed the apps V1 used to seed, so the
-- integration tests register the apps they use here, with the flags V1 gave them. Flyway runs this callback after
-- every migrate; ON CONFLICT keeps it idempotent.
INSERT INTO wallet_app (app_code, display_name, enabled, can_issue, can_consume) VALUES
    ('MATRIMONY', 'Matrimony', TRUE, TRUE, TRUE),
    ('BESTRIDE',  'BestRide',  TRUE, TRUE, TRUE),
    ('FOOD',      'Food',      TRUE, TRUE, FALSE)
ON CONFLICT (app_code) DO NOTHING;
