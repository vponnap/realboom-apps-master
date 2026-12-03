-- V8: every amount is stored with its own currency ({ code, value }). None of this service's tables had a currency column,
-- so each amount gets a <column>_currency varchar(3) next to it. The amounts are already exact NUMERIC (V4, V7) and keep
-- their type and value. Existing rows were all recorded in INR, the service's default (rider.pricing.currency); a currency
-- is set only where the amount is set, and a check keeps the two together from now on.
--
-- The per-unit rates of a rate card (per km, per minute, waiting per minute) and of a zone (per km override) are amounts of
-- money per unit, so they get a currency as well.
-- Not amounts, so no currency: fare_config_vehicle_rates.night_charge_pct (a percentage), fare_configs.max_surge_multiplier
-- and geo_zones.surge_multiplier (multipliers).
-- promo_codes.discount_value is a percentage for PERCENTAGE promos and an amount otherwise (FLAT, also the default when no
-- type is set), so its currency is set only when the promo is not a percentage.
-- Amounts that are NOT NULL DEFAULT 0 (the rate card's amounts, promo_codes.min_order_amount, geo_zones.base_fare_override,
-- pickup_fee and drop_fee) get a currency that defaults to INR as well: an insert that relies on the amount's default still
-- satisfies the check.
-- One statement per column and per constraint, so the same script also runs on the H2 test database.

alter table fare_config_vehicle_rates add column base_fare_currency varchar(3) default 'INR';
alter table fare_config_vehicle_rates add column per_km_rate_currency varchar(3) default 'INR';
alter table fare_config_vehicle_rates add column per_minute_rate_currency varchar(3) default 'INR';
alter table fare_config_vehicle_rates add column minimum_fare_currency varchar(3) default 'INR';
alter table fare_config_vehicle_rates add column waiting_charge_per_min_currency varchar(3) default 'INR';
update fare_config_vehicle_rates
   set base_fare_currency              = case when base_fare              is not null then 'INR' end,
       per_km_rate_currency            = case when per_km_rate            is not null then 'INR' end,
       per_minute_rate_currency        = case when per_minute_rate        is not null then 'INR' end,
       minimum_fare_currency           = case when minimum_fare           is not null then 'INR' end,
       waiting_charge_per_min_currency = case when waiting_charge_per_min is not null then 'INR' end;
alter table fare_config_vehicle_rates add constraint ck_fare_rates_base_fare_currency
    check ((base_fare is null) = (base_fare_currency is null));
alter table fare_config_vehicle_rates add constraint ck_fare_rates_per_km_rate_currency
    check ((per_km_rate is null) = (per_km_rate_currency is null));
alter table fare_config_vehicle_rates add constraint ck_fare_rates_per_minute_rate_currency
    check ((per_minute_rate is null) = (per_minute_rate_currency is null));
alter table fare_config_vehicle_rates add constraint ck_fare_rates_minimum_fare_currency
    check ((minimum_fare is null) = (minimum_fare_currency is null));
alter table fare_config_vehicle_rates add constraint ck_fare_rates_waiting_charge_per_min_currency
    check ((waiting_charge_per_min is null) = (waiting_charge_per_min_currency is null));

alter table promo_codes add column discount_value_currency varchar(3);
alter table promo_codes add column max_discount_amount_currency varchar(3);
alter table promo_codes add column min_order_amount_currency varchar(3) default 'INR';
update promo_codes
   set discount_value_currency      = case when discount_value is not null
                                            and coalesce(discount_type, '') <> 'PERCENTAGE' then 'INR' end,
       max_discount_amount_currency = case when max_discount_amount is not null then 'INR' end,
       min_order_amount_currency    = case when min_order_amount    is not null then 'INR' end;
alter table promo_codes add constraint ck_promo_codes_discount_value_currency
    check ((discount_value is not null and coalesce(discount_type, '') <> 'PERCENTAGE') = (discount_value_currency is not null));
alter table promo_codes add constraint ck_promo_codes_max_discount_amount_currency
    check ((max_discount_amount is null) = (max_discount_amount_currency is null));
alter table promo_codes add constraint ck_promo_codes_min_order_amount_currency
    check ((min_order_amount is null) = (min_order_amount_currency is null));

alter table promo_code_usages add column discount_amount_currency varchar(3);
update promo_code_usages set discount_amount_currency = case when discount_amount is not null then 'INR' end;
alter table promo_code_usages add constraint ck_promo_code_usages_discount_amount_currency
    check ((discount_amount is null) = (discount_amount_currency is null));

alter table geo_zones add column base_fare_override_currency varchar(3) default 'INR';
alter table geo_zones add column per_km_override_currency varchar(3);
alter table geo_zones add column pickup_fee_currency varchar(3) default 'INR';
alter table geo_zones add column drop_fee_currency varchar(3) default 'INR';
update geo_zones
   set base_fare_override_currency = case when base_fare_override is not null then 'INR' end,
       per_km_override_currency    = case when per_km_override    is not null then 'INR' end,
       pickup_fee_currency         = case when pickup_fee         is not null then 'INR' end,
       drop_fee_currency           = case when drop_fee           is not null then 'INR' end;
alter table geo_zones add constraint ck_geo_zones_base_fare_override_currency
    check ((base_fare_override is null) = (base_fare_override_currency is null));
alter table geo_zones add constraint ck_geo_zones_per_km_override_currency
    check ((per_km_override is null) = (per_km_override_currency is null));
alter table geo_zones add constraint ck_geo_zones_pickup_fee_currency
    check ((pickup_fee is null) = (pickup_fee_currency is null));
alter table geo_zones add constraint ck_geo_zones_drop_fee_currency
    check ((drop_fee is null) = (drop_fee_currency is null));
