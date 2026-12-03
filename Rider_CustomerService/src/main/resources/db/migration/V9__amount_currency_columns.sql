-- V9: every amount is stored with its own currency ({ code, value }): each amount column gets a <column>_currency varchar(3)
-- next to it. None of this service's tables had a currency column, so every amount gets one. Existing amounts are recorded in
-- INR (the service's default, rider.currency); a currency is set only where the amount is set, and a check keeps the two
-- together from now on. Existing amounts are not changed.
--
-- customers.wallet_balance was the last DOUBLE PRECISION amount: it becomes exact NUMERIC(19,4). The column is vestigial and
-- unmapped (Rider_WalletService owns balances, see V1's note); it is converted only so no floating-point amount is left.
--
-- promo_codes.discount_value is a percentage for PERCENTAGE promos and an amount otherwise (FLAT), so its currency is set
-- only when the promo is not a percentage. promo_codes.min_order_amount is NOT NULL DEFAULT 0, so its currency defaults to
-- INR as well, so an insert that relies on the amount's default still satisfies the check.

alter table customers alter column wallet_balance type numeric(19,4) using round(wallet_balance::numeric, 4);
alter table customers add column wallet_balance_currency varchar(3);
update customers set wallet_balance_currency = case when wallet_balance is not null then 'INR' end;
alter table customers
    add constraint ck_customers_wallet_balance_currency check ((wallet_balance is null) = (wallet_balance_currency is null));

alter table corporate_accounts
    add column credit_limit_currency varchar(3),
    add column used_credit_currency  varchar(3);
update corporate_accounts
   set credit_limit_currency = case when credit_limit is not null then 'INR' end,
       used_credit_currency  = case when used_credit  is not null then 'INR' end;
alter table corporate_accounts
    add constraint ck_corporate_accounts_credit_limit_currency check ((credit_limit is null) = (credit_limit_currency is null)),
    add constraint ck_corporate_accounts_used_credit_currency  check ((used_credit  is null) = (used_credit_currency  is null));

alter table promo_codes
    add column discount_value_currency      varchar(3),
    add column max_discount_amount_currency varchar(3),
    add column min_order_amount_currency    varchar(3) default 'INR';
update promo_codes
   set discount_value_currency      = case when discount_value is not null
                                            and coalesce(discount_type, '') <> 'PERCENTAGE' then 'INR' end,
       max_discount_amount_currency = case when max_discount_amount is not null then 'INR' end,
       min_order_amount_currency    = case when min_order_amount    is not null then 'INR' end;
alter table promo_codes
    add constraint ck_promo_codes_discount_value_currency
        check ((discount_value is not null and coalesce(discount_type, '') <> 'PERCENTAGE') = (discount_value_currency is not null)),
    add constraint ck_promo_codes_max_discount_amount_currency
        check ((max_discount_amount is null) = (max_discount_amount_currency is null)),
    add constraint ck_promo_codes_min_order_amount_currency
        check ((min_order_amount is null) = (min_order_amount_currency is null));

alter table promo_code_usages add column discount_amount_currency varchar(3);
update promo_code_usages set discount_amount_currency = case when discount_amount is not null then 'INR' end;
alter table promo_code_usages
    add constraint ck_promo_code_usages_discount_amount_currency
        check ((discount_amount is null) = (discount_amount_currency is null));
