-- V11: every amount is stored with its own currency ({ code, value }): each amount column gets a <column>_currency varchar(3)
-- next to it. driver_ride_request_events.fare_amount and total_amount are this service's only amounts (distance_km, the
-- online hours and the coordinates are not money and stay as they are). They were DOUBLE PRECISION and become exact
-- NUMERIC(19,4); existing values are only rounded to 4 decimals, which a stored fare never exceeds.
--
-- The table had no currency column, so each amount gets one. Existing amounts are recorded in INR (the platform's default);
-- a currency is set only where the amount is set, and a check keeps the two together from now on. No row is deleted and no
-- amount is changed.

alter table driver_ride_request_events
    alter column fare_amount  type numeric(19,4) using round(fare_amount::numeric, 4),
    alter column total_amount type numeric(19,4) using round(total_amount::numeric, 4);

alter table driver_ride_request_events
    add column fare_amount_currency  varchar(3),
    add column total_amount_currency varchar(3);

update driver_ride_request_events
   set fare_amount_currency  = case when fare_amount  is not null then 'INR' end,
       total_amount_currency = case when total_amount is not null then 'INR' end
 where fare_amount is not null or total_amount is not null;

alter table driver_ride_request_events
    add constraint ck_drre_fare_amount_currency  check ((fare_amount  is null) = (fare_amount_currency  is null)),
    add constraint ck_drre_total_amount_currency check ((total_amount is null) = (total_amount_currency is null));
