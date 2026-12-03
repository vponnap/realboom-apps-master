-- Fares, fees and discounts become exact decimals (they were DOUBLE PRECISION). Existing values are rounded to
-- 2 decimals, which is how every fare has always been displayed and charged.
ALTER TABLE ride_requests ALTER COLUMN estimated_fare TYPE NUMERIC(14,2) USING ROUND(estimated_fare::numeric, 2);
ALTER TABLE ride_requests ALTER COLUMN final_fare TYPE NUMERIC(14,2) USING ROUND(final_fare::numeric, 2);
ALTER TABLE ride_requests ALTER COLUMN discount_amount TYPE NUMERIC(14,2) USING ROUND(discount_amount::numeric, 2);
ALTER TABLE ride_requests ALTER COLUMN cancellation_fee TYPE NUMERIC(14,2) USING ROUND(cancellation_fee::numeric, 2);
ALTER TABLE trip_history ALTER COLUMN final_fare TYPE NUMERIC(14,2) USING ROUND(final_fare::numeric, 2);
