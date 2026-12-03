-- Money stage 2 (MySQL set; the PostgreSQL set has the same change as V17): every stored amount carries its currency.
--
-- Tables that already have one currency column governing all their amounts keep it and get no per-amount column:
--   payment_transactions (amount -> currency), refunds (amount -> currency), credit_packs (price -> currency),
--   subscription_plans (price and list_price -> currency), operational_settings (onboarding_fee_amount -> onboarding_fee_currency).
-- Their amounts are already decimal(15,2) and keep that type.
--
-- A member's annual income and a partner preference's income range are free numbers (whole rupees until now, bigint) with
-- no currency: they become decimal(19,4) with a <column>_currency next to each. Existing values are kept exactly, rows with
-- a value get 'INR' (the only currency used so far), rows without one get none, and a check keeps the two together.

ALTER TABLE `profiles`
  MODIFY COLUMN `annual_income` decimal(19,4) NULL,
  ADD COLUMN `annual_income_currency` varchar(3) NULL;

UPDATE `profiles` SET `annual_income_currency` = 'INR' WHERE `annual_income` IS NOT NULL;

ALTER TABLE `profiles`
  ADD CONSTRAINT `CK_profiles_annual_income_currency`
    CHECK ((`annual_income` IS NULL) = (`annual_income_currency` IS NULL));

ALTER TABLE `preferences`
  MODIFY COLUMN `min_annual_income` decimal(19,4) NULL,
  MODIFY COLUMN `max_annual_income` decimal(19,4) NULL,
  ADD COLUMN `min_annual_income_currency` varchar(3) NULL,
  ADD COLUMN `max_annual_income_currency` varchar(3) NULL;

UPDATE `preferences` SET `min_annual_income_currency` = 'INR' WHERE `min_annual_income` IS NOT NULL;
UPDATE `preferences` SET `max_annual_income_currency` = 'INR' WHERE `max_annual_income` IS NOT NULL;

ALTER TABLE `preferences`
  ADD CONSTRAINT `CK_preferences_min_annual_income_currency`
    CHECK ((`min_annual_income` IS NULL) = (`min_annual_income_currency` IS NULL)),
  ADD CONSTRAINT `CK_preferences_max_annual_income_currency`
    CHECK ((`max_annual_income` IS NULL) = (`max_annual_income_currency` IS NULL));
