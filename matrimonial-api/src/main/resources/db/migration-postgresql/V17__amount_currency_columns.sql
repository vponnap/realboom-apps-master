-- Money stage 2 (PostgreSQL set; the MySQL set has the same change as V51): every stored amount carries its currency.
--
-- Tables that already have one currency column governing all their amounts keep it and get no per-amount column:
--   payment_transactions (amount -> currency), refunds (amount -> currency), credit_packs (price -> currency),
--   subscription_plans (price and list_price -> currency), operational_settings (onboarding_fee_amount -> onboarding_fee_currency).
-- Their amounts are already numeric(15,2) and keep that type.
-- matrimony_daily_stats.value is a rebuildable rollup (counts and sums of the rows above) and is left as it is.
--
-- A member's annual income and a partner preference's income range are free numbers (whole rupees until now, bigint) with
-- no currency: they become numeric(19,4) with a <column>_currency next to each. Existing values are kept exactly, rows with
-- a value get 'INR' (the only currency used so far), rows without one get none, and a check keeps the two together.

ALTER TABLE profiles ALTER COLUMN annual_income TYPE numeric(19,4) USING annual_income::numeric(19,4);
ALTER TABLE profiles ADD COLUMN annual_income_currency varchar(3);
UPDATE profiles SET annual_income_currency = 'INR' WHERE annual_income IS NOT NULL;
ALTER TABLE profiles ADD CONSTRAINT ck_profiles_annual_income_currency
  CHECK ((annual_income IS NULL) = (annual_income_currency IS NULL));

ALTER TABLE preferences ALTER COLUMN min_annual_income TYPE numeric(19,4) USING min_annual_income::numeric(19,4);
ALTER TABLE preferences ALTER COLUMN max_annual_income TYPE numeric(19,4) USING max_annual_income::numeric(19,4);
ALTER TABLE preferences ADD COLUMN min_annual_income_currency varchar(3);
ALTER TABLE preferences ADD COLUMN max_annual_income_currency varchar(3);
UPDATE preferences SET min_annual_income_currency = 'INR' WHERE min_annual_income IS NOT NULL;
UPDATE preferences SET max_annual_income_currency = 'INR' WHERE max_annual_income IS NOT NULL;
ALTER TABLE preferences ADD CONSTRAINT ck_preferences_min_annual_income_currency
  CHECK ((min_annual_income IS NULL) = (min_annual_income_currency IS NULL));
ALTER TABLE preferences ADD CONSTRAINT ck_preferences_max_annual_income_currency
  CHECK ((max_annual_income IS NULL) = (max_annual_income_currency IS NULL));
