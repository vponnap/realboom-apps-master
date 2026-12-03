-- V20: every amount is stored with its own currency ({ code, value }). None of this service's tables had a currency column,
-- so each amount gets a <column>_currency varchar(3) next to it. The amounts are already exact NUMERIC (V6, V12, V14, V16,
-- V18) and keep their type and value. Existing rows were all recorded in INR, the service's default (rider.ride.currency);
-- a currency is set only where the amount is set, and a check keeps the two together from now on.
--
-- ride_requests.waiting_charge_per_min is an amount of money per minute, so it gets a currency as well.
-- Not amounts, so no currency: distances, coordinates, minutes and counts.
-- ride_daily_stats.revenue is NOT NULL DEFAULT 0, so its currency defaults to INR as well: an insert that relies on the
-- amount's default still satisfies the check.
-- Amounts inside JSON payloads (integration outbox, lifecycle entries) are messages, not columns, and are left as they are.

alter table ride_requests
    add column estimated_fare_currency         varchar(3),
    add column final_fare_currency             varchar(3),
    add column discount_amount_currency        varchar(3),
    add column cancellation_fee_currency       varchar(3),
    add column long_pickup_fee_currency        varchar(3),
    add column platform_fee_currency           varchar(3),
    add column driver_share_currency           varchar(3),
    add column waiting_charge_per_min_currency varchar(3),
    add column waiting_charge_currency         varchar(3);
update ride_requests
   set estimated_fare_currency         = case when estimated_fare         is not null then 'INR' end,
       final_fare_currency             = case when final_fare             is not null then 'INR' end,
       discount_amount_currency        = case when discount_amount        is not null then 'INR' end,
       cancellation_fee_currency       = case when cancellation_fee       is not null then 'INR' end,
       long_pickup_fee_currency        = case when long_pickup_fee        is not null then 'INR' end,
       platform_fee_currency           = case when platform_fee           is not null then 'INR' end,
       driver_share_currency           = case when driver_share           is not null then 'INR' end,
       waiting_charge_per_min_currency = case when waiting_charge_per_min is not null then 'INR' end,
       waiting_charge_currency         = case when waiting_charge         is not null then 'INR' end
 where estimated_fare is not null or final_fare is not null or discount_amount is not null or cancellation_fee is not null
    or long_pickup_fee is not null or platform_fee is not null or driver_share is not null
    or waiting_charge_per_min is not null or waiting_charge is not null;
alter table ride_requests
    add constraint ck_ride_requests_estimated_fare_currency
        check ((estimated_fare is null) = (estimated_fare_currency is null)),
    add constraint ck_ride_requests_final_fare_currency
        check ((final_fare is null) = (final_fare_currency is null)),
    add constraint ck_ride_requests_discount_amount_currency
        check ((discount_amount is null) = (discount_amount_currency is null)),
    add constraint ck_ride_requests_cancellation_fee_currency
        check ((cancellation_fee is null) = (cancellation_fee_currency is null)),
    add constraint ck_ride_requests_long_pickup_fee_currency
        check ((long_pickup_fee is null) = (long_pickup_fee_currency is null)),
    add constraint ck_ride_requests_platform_fee_currency
        check ((platform_fee is null) = (platform_fee_currency is null)),
    add constraint ck_ride_requests_driver_share_currency
        check ((driver_share is null) = (driver_share_currency is null)),
    add constraint ck_ride_requests_waiting_charge_per_min_currency
        check ((waiting_charge_per_min is null) = (waiting_charge_per_min_currency is null)),
    add constraint ck_ride_requests_waiting_charge_currency
        check ((waiting_charge is null) = (waiting_charge_currency is null));

alter table trip_history add column final_fare_currency varchar(3);
update trip_history set final_fare_currency = 'INR' where final_fare is not null;
alter table trip_history
    add constraint ck_trip_history_final_fare_currency check ((final_fare is null) = (final_fare_currency is null));

alter table ride_daily_stats add column revenue_currency varchar(3) default 'INR';
update ride_daily_stats set revenue_currency = case when revenue is not null then 'INR' end;
alter table ride_daily_stats
    add constraint ck_ride_daily_stats_revenue_currency check ((revenue is null) = (revenue_currency is null));
