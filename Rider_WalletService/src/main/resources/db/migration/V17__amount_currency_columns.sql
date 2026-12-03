-- V17: every amount is stored with its own currency ({ code, value }): each amount column gets a <column>_currency varchar(3)
-- next to it. No wallet table had a currency column, so every amount gets one. Every amount was already exact NUMERIC(18,2)
-- and keeps its type; no stored amount, balance, idempotency key or existing check is changed, and no row is deleted.
-- Existing amounts are recorded in INR, the service's default (railcab.wallet.currency).
--
-- Amounts that can never be null (balances, journal totals, ledger lines, lots, allocations, holds, per-app totals, cash
-- handovers, treasury, the daily statistics cache) get a currency that can never be null either: the column is added NOT NULL
-- with DEFAULT 'INR'. In PostgreSQL 11+ that fills every existing row without rewriting the table or running an UPDATE, so
-- ledger_entry's append-only trigger is not touched and no row is locked for longer than the ALTER itself. Because both columns
-- are NOT NULL, "the currency is set exactly when the amount is set" already holds; no extra check is added on those tables
-- (it would only re-scan the ledger). The default stays so instances still running the previous version keep posting during a
-- rolling deploy; the service itself always writes the currency explicitly. It can be dropped in a later migration.
--
-- Amounts that may be null (thresholds, an alert's or a dispute's amount, a commission rule's cap) get a nullable currency,
-- backfilled where the amount is set, and a check keeps the two together from now on. commission_rule.value is a percentage
-- for PERCENT rules and an amount for FLAT ones, so its currency is set only for FLAT rules.

-- Amounts that are never null ------------------------------------------------------------------------------------------------
alter table ledger_account
    add column balance_currency      varchar(3) not null default 'INR',
    add column credit_limit_currency varchar(3) not null default 'INR';

alter table journal
    add column total_amount_currency varchar(3) not null default 'INR';

alter table ledger_entry
    add column amount_currency        varchar(3) not null default 'INR',
    add column balance_after_currency varchar(3) not null default 'INR';

alter table credit_lot
    add column original_amount_currency  varchar(3) not null default 'INR',
    add column remaining_amount_currency varchar(3) not null default 'INR';

alter table lot_allocation
    add column amount_currency          varchar(3) not null default 'INR',
    add column refunded_amount_currency varchar(3) not null default 'INR';

alter table wallet_hold
    add column amount_currency          varchar(3) not null default 'INR',
    add column captured_amount_currency varchar(3) not null default 'INR';

alter table app_ledger_summary
    add column total_credit_currency varchar(3) not null default 'INR',
    add column total_debit_currency  varchar(3) not null default 'INR';

alter table cash_handover
    add column amount_currency varchar(3) not null default 'INR';

alter table wallet_treasury
    add column balance_currency varchar(3) not null default 'INR';

alter table wallet_treasury_entry
    add column amount_currency        varchar(3) not null default 'INR',
    add column balance_after_currency varchar(3) not null default 'INR';

alter table wallet_daily_stats
    add column amount_currency varchar(3) not null default 'INR';

-- Amounts that may be null ---------------------------------------------------------------------------------------------------
alter table commission_rule
    add column value_currency         varchar(3),
    add column max_per_event_currency varchar(3);
update commission_rule
   set value_currency         = case when rate_type = 'FLAT' then 'INR' end,
       max_per_event_currency = case when max_per_event is not null then 'INR' end
 where rate_type = 'FLAT' or max_per_event is not null;
alter table commission_rule
    add constraint ck_commission_rule_value_currency check ((rate_type = 'FLAT') = (value_currency is not null)),
    add constraint ck_commission_rule_max_per_event_currency
        check ((max_per_event is null) = (max_per_event_currency is null));

alter table wallet_alert_settings
    add column low_float_threshold_currency      varchar(3),
    add column large_transfer_threshold_currency varchar(3);
update wallet_alert_settings
   set low_float_threshold_currency      = case when low_float_threshold      is not null then 'INR' end,
       large_transfer_threshold_currency = case when large_transfer_threshold is not null then 'INR' end
 where low_float_threshold is not null or large_transfer_threshold is not null;
alter table wallet_alert_settings
    add constraint ck_alert_low_float_currency
        check ((low_float_threshold is null) = (low_float_threshold_currency is null)),
    add constraint ck_alert_large_currency
        check ((large_transfer_threshold is null) = (large_transfer_threshold_currency is null));

alter table wallet_alert add column amount_currency varchar(3);
update wallet_alert set amount_currency = 'INR' where amount is not null;
alter table wallet_alert
    add constraint ck_wallet_alert_amount_currency check ((amount is null) = (amount_currency is null));

alter table wallet_dispute add column amount_currency varchar(3);
update wallet_dispute set amount_currency = 'INR' where amount is not null;
alter table wallet_dispute
    add constraint ck_wallet_dispute_amount_currency check ((amount is null) = (amount_currency is null));

alter table float_terms add column alert_threshold_currency varchar(3);
update float_terms set alert_threshold_currency = 'INR' where alert_threshold is not null;
alter table float_terms
    add constraint ck_float_terms_threshold_currency check ((alert_threshold is null) = (alert_threshold_currency is null));
