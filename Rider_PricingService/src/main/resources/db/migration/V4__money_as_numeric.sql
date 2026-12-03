-- Fares, rates, promo amounts and zone overrides become exact decimals (they were DOUBLE PRECISION).
-- Existing values are rounded to the new scale: 2 decimals for amounts, 4 for per-unit rates and promo values
-- (a promo value is a percentage or a flat amount). night_charge_pct and max_surge_multiplier stay DOUBLE PRECISION.
ALTER TABLE fare_config_vehicle_rates ALTER COLUMN base_fare TYPE NUMERIC(14,2) USING ROUND(base_fare::numeric, 2);
ALTER TABLE fare_config_vehicle_rates ALTER COLUMN per_km_rate TYPE NUMERIC(14,4) USING ROUND(per_km_rate::numeric, 4);
ALTER TABLE fare_config_vehicle_rates ALTER COLUMN per_minute_rate TYPE NUMERIC(14,4) USING ROUND(per_minute_rate::numeric, 4);
ALTER TABLE fare_config_vehicle_rates ALTER COLUMN minimum_fare TYPE NUMERIC(14,2) USING ROUND(minimum_fare::numeric, 2);
ALTER TABLE fare_config_vehicle_rates ALTER COLUMN waiting_charge_per_min TYPE NUMERIC(14,4) USING ROUND(waiting_charge_per_min::numeric, 4);
ALTER TABLE promo_codes ALTER COLUMN discount_value TYPE NUMERIC(14,4) USING ROUND(discount_value::numeric, 4);
ALTER TABLE promo_codes ALTER COLUMN max_discount_amount TYPE NUMERIC(14,2) USING ROUND(max_discount_amount::numeric, 2);
ALTER TABLE promo_codes ALTER COLUMN min_order_amount TYPE NUMERIC(14,2) USING ROUND(min_order_amount::numeric, 2);
ALTER TABLE promo_code_usages ALTER COLUMN discount_amount TYPE NUMERIC(14,2) USING ROUND(discount_amount::numeric, 2);
ALTER TABLE geo_zones ALTER COLUMN base_fare_override TYPE NUMERIC(14,2) USING ROUND(base_fare_override::numeric, 2);
ALTER TABLE geo_zones ALTER COLUMN per_km_override TYPE NUMERIC(14,4) USING ROUND(per_km_override::numeric, 4);
