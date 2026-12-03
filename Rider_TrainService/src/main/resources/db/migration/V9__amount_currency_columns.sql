-- V9: every amount is stored with its own currency ({ code, value }). None of this service's tables had a currency column,
-- so each amount gets a <column>_currency varchar(3) next to it. The amounts are already exact NUMERIC (V1, V8) and keep
-- their type and value. Existing rows were all recorded in INR, the service's default (railcab.train.currency); a currency
-- is set only where the amount is set, and a check keeps the two together from now on.
--
-- Not amounts, so no currency: train_bookings.platform_commission_pct and payment_fee_pct (percentages).
-- train_class_commissions.commission_value is a percentage when commission_type is 'percentage' and a flat amount
-- otherwise, so its currency is set only for a non-percentage commission.
-- train_daily_stats.revenue is NOT NULL DEFAULT 0, so its currency defaults to INR as well: an insert that relies on the
-- amount's default still satisfies the check.
-- Amounts inside the jsonb columns (IRCTC responses, passengers) are IRCTC data and are left as they are.

alter table train_bookings
    add column ticket_fare_currency          varchar(3),
    add column catering_charge_currency      varchar(3),
    add column irctc_service_charge_currency varchar(3),
    add column agent_service_charge_currency varchar(3),
    add column our_service_charge_currency   varchar(3),
    add column platform_commission_currency  varchar(3),
    add column platform_gst_currency         varchar(3),
    add column payment_fee_currency          varchar(3),
    add column payment_fee_gst_currency      varchar(3),
    add column total_amount_currency         varchar(3),
    add column paid_amount_currency          varchar(3),
    add column refund_amount_currency        varchar(3),
    add column refunded_amount_currency      varchar(3);
update train_bookings
   set ticket_fare_currency          = case when ticket_fare          is not null then 'INR' end,
       catering_charge_currency      = case when catering_charge      is not null then 'INR' end,
       irctc_service_charge_currency = case when irctc_service_charge is not null then 'INR' end,
       agent_service_charge_currency = case when agent_service_charge is not null then 'INR' end,
       our_service_charge_currency   = case when our_service_charge   is not null then 'INR' end,
       platform_commission_currency  = case when platform_commission  is not null then 'INR' end,
       platform_gst_currency         = case when platform_gst         is not null then 'INR' end,
       payment_fee_currency          = case when payment_fee          is not null then 'INR' end,
       payment_fee_gst_currency      = case when payment_fee_gst      is not null then 'INR' end,
       total_amount_currency         = case when total_amount         is not null then 'INR' end,
       paid_amount_currency          = case when paid_amount          is not null then 'INR' end,
       refund_amount_currency        = case when refund_amount        is not null then 'INR' end,
       refunded_amount_currency      = case when refunded_amount      is not null then 'INR' end;
alter table train_bookings
    add constraint ck_train_bookings_ticket_fare_currency
        check ((ticket_fare is null) = (ticket_fare_currency is null)),
    add constraint ck_train_bookings_catering_charge_currency
        check ((catering_charge is null) = (catering_charge_currency is null)),
    add constraint ck_train_bookings_irctc_service_charge_currency
        check ((irctc_service_charge is null) = (irctc_service_charge_currency is null)),
    add constraint ck_train_bookings_agent_service_charge_currency
        check ((agent_service_charge is null) = (agent_service_charge_currency is null)),
    add constraint ck_train_bookings_our_service_charge_currency
        check ((our_service_charge is null) = (our_service_charge_currency is null)),
    add constraint ck_train_bookings_platform_commission_currency
        check ((platform_commission is null) = (platform_commission_currency is null)),
    add constraint ck_train_bookings_platform_gst_currency
        check ((platform_gst is null) = (platform_gst_currency is null)),
    add constraint ck_train_bookings_payment_fee_currency
        check ((payment_fee is null) = (payment_fee_currency is null)),
    add constraint ck_train_bookings_payment_fee_gst_currency
        check ((payment_fee_gst is null) = (payment_fee_gst_currency is null)),
    add constraint ck_train_bookings_total_amount_currency
        check ((total_amount is null) = (total_amount_currency is null)),
    add constraint ck_train_bookings_paid_amount_currency
        check ((paid_amount is null) = (paid_amount_currency is null)),
    add constraint ck_train_bookings_refund_amount_currency
        check ((refund_amount is null) = (refund_amount_currency is null)),
    add constraint ck_train_bookings_refunded_amount_currency
        check ((refunded_amount is null) = (refunded_amount_currency is null));

alter table train_cancellations
    add column cancellation_charges_currency varchar(3),
    add column cash_deducted_currency        varchar(3),
    add column refund_amount_currency        varchar(3);
update train_cancellations
   set cancellation_charges_currency = case when cancellation_charges is not null then 'INR' end,
       cash_deducted_currency        = case when cash_deducted        is not null then 'INR' end,
       refund_amount_currency        = case when refund_amount        is not null then 'INR' end;
alter table train_cancellations
    add constraint ck_train_cancellations_cancellation_charges_currency
        check ((cancellation_charges is null) = (cancellation_charges_currency is null)),
    add constraint ck_train_cancellations_cash_deducted_currency
        check ((cash_deducted is null) = (cash_deducted_currency is null)),
    add constraint ck_train_cancellations_refund_amount_currency
        check ((refund_amount is null) = (refund_amount_currency is null));

alter table train_class_commissions add column commission_value_currency varchar(3);
update train_class_commissions
   set commission_value_currency = case when commission_value is not null
                                         and lower(commission_type) <> 'percentage' then 'INR' end;
alter table train_class_commissions
    add constraint ck_train_class_commissions_commission_value_currency
        check ((commission_value is not null and lower(commission_type) <> 'percentage')
               = (commission_value_currency is not null));

alter table train_daily_stats add column revenue_currency varchar(3) default 'INR';
update train_daily_stats set revenue_currency = case when revenue is not null then 'INR' end;
alter table train_daily_stats
    add constraint ck_train_daily_stats_revenue_currency check ((revenue is null) = (revenue_currency is null));
