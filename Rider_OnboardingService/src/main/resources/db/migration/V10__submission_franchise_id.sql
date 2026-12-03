-- The franchise a driver submission places the driver in (driver franchise model): the id of an active franchise of the
-- submission's organization, checked with Rider_FranchiseService when the submission is created. Null = company-run, and
-- for every other onboarding type. On approval the driver becomes a DRIVER member of that franchise.
ALTER TABLE onboarding_submissions ADD COLUMN IF NOT EXISTS franchise_id VARCHAR(64) NULL;
