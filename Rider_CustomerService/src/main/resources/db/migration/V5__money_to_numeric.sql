-- Money columns move from DOUBLE PRECISION to exact NUMERIC (BigDecimal in the entities).
-- Amounts are NUMERIC(14,2); promo discount_value is a percentage or flat amount, so it keeps 4 decimals.
-- customers.wallet_balance is vestigial and unmapped, so it is left alone.

ALTER TABLE corporate_accounts ALTER COLUMN credit_limit TYPE NUMERIC(14,2) USING ROUND(credit_limit::numeric, 2);
ALTER TABLE corporate_accounts ALTER COLUMN used_credit TYPE NUMERIC(14,2) USING ROUND(used_credit::numeric, 2);

ALTER TABLE promo_codes ALTER COLUMN discount_value TYPE NUMERIC(14,4) USING ROUND(discount_value::numeric, 4);
ALTER TABLE promo_codes ALTER COLUMN max_discount_amount TYPE NUMERIC(14,2) USING ROUND(max_discount_amount::numeric, 2);
ALTER TABLE promo_codes ALTER COLUMN min_order_amount TYPE NUMERIC(14,2) USING ROUND(min_order_amount::numeric, 2);

ALTER TABLE promo_code_usages ALTER COLUMN discount_amount TYPE NUMERIC(14,2) USING ROUND(discount_amount::numeric, 2);
