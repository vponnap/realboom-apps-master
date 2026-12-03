-- Money columns move from DOUBLE PRECISION to exact NUMERIC(14,2); existing values are
-- rounded to 2 decimals during the conversion.

ALTER TABLE driver_payouts ALTER COLUMN requested_amount TYPE NUMERIC(14,2) USING ROUND(requested_amount::numeric, 2);

ALTER TABLE driver_incentives ALTER COLUMN bonus_amount DROP DEFAULT;
ALTER TABLE driver_incentives ALTER COLUMN bonus_amount TYPE NUMERIC(14,2) USING ROUND(bonus_amount::numeric, 2);
ALTER TABLE driver_incentives ALTER COLUMN bonus_amount SET DEFAULT 0;
