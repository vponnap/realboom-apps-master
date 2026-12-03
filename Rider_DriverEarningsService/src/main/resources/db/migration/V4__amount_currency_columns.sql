-- Every amount is stored with its own currency ({ code, value }). Neither table of this service had a currency next to its
-- amount, so each amount gets a <column>_currency varchar(3). The amounts are already exact NUMERIC(14,2) (V2) and keep their
-- type. Existing rows were all recorded in INR, the service's default (rider.driver-earnings.currency); a currency is set only
-- where the amount is set, and a check keeps the two together from now on. Existing amounts are not changed.

alter table driver_payouts add column requested_amount_currency varchar(3);
update driver_payouts set requested_amount_currency = case when requested_amount is not null then 'INR' end;
alter table driver_payouts
    add constraint ck_driver_payouts_requested_currency
        check ((requested_amount is null) = (requested_amount_currency is null));

alter table driver_incentives add column bonus_amount_currency varchar(3);
update driver_incentives set bonus_amount_currency = case when bonus_amount is not null then 'INR' end;
alter table driver_incentives
    add constraint ck_driver_incentives_bonus_currency
        check ((bonus_amount is null) = (bonus_amount_currency is null));
