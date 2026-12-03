-- Every amount is stored with its own currency ({ code, value }), as the rest of this service's tables already do. The three tables
-- below were the only ones whose amounts had no currency next to them. Each amount gets a <column>_currency varchar(3):
--   * package template lines take their template's currency (or INR when the template names none),
--   * commission plan lines and referral plans had no currency anywhere and are recorded in INR, the service's default
--     (franchise.currency); a deployment with another default is corrected by an administrator from the screens.
-- A currency is set only where the amount is set, and a check keeps the two together from now on. Rows are only added to, never
-- deleted; existing amounts are not changed.

alter table commission_plan_line
    add column fixed_amount_currency varchar(3),
    add column min_amount_currency   varchar(3),
    add column max_amount_currency   varchar(3);
update commission_plan_line
   set fixed_amount_currency = case when fixed_amount is not null then 'INR' end,
       min_amount_currency   = case when min_amount   is not null then 'INR' end,
       max_amount_currency   = case when max_amount   is not null then 'INR' end;
alter table commission_plan_line
    add constraint ck_commission_line_fixed_currency check ((fixed_amount is null) = (fixed_amount_currency is null)),
    add constraint ck_commission_line_min_currency   check ((min_amount   is null) = (min_amount_currency   is null)),
    add constraint ck_commission_line_max_currency   check ((max_amount   is null) = (max_amount_currency   is null));

alter table referral_plan
    add column fixed_amount_currency varchar(3),
    add column min_amount_currency   varchar(3),
    add column max_amount_currency   varchar(3);
update referral_plan
   set fixed_amount_currency = case when fixed_amount is not null then 'INR' end,
       min_amount_currency   = case when min_amount   is not null then 'INR' end,
       max_amount_currency   = case when max_amount   is not null then 'INR' end;
alter table referral_plan
    add constraint ck_referral_fixed_currency check ((fixed_amount is null) = (fixed_amount_currency is null)),
    add constraint ck_referral_min_currency   check ((min_amount   is null) = (min_amount_currency   is null)),
    add constraint ck_referral_max_currency   check ((max_amount   is null) = (max_amount_currency   is null));

alter table franchise_package_template_line
    add column fixed_amount_currency varchar(3),
    add column min_amount_currency   varchar(3),
    add column max_amount_currency   varchar(3);
update franchise_package_template_line l
   set fixed_amount_currency = case when l.fixed_amount is not null then coalesce(t.currency, 'INR') end,
       min_amount_currency   = case when l.min_amount   is not null then coalesce(t.currency, 'INR') end,
       max_amount_currency   = case when l.max_amount   is not null then coalesce(t.currency, 'INR') end
  from franchise_package_template t
 where t.id = l.template_id and t.tenant_id = l.tenant_id;
alter table franchise_package_template_line
    add constraint ck_package_line_fixed_currency check ((fixed_amount is null) = (fixed_amount_currency is null)),
    add constraint ck_package_line_min_currency   check ((min_amount   is null) = (min_amount_currency   is null)),
    add constraint ck_package_line_max_currency   check ((max_amount   is null) = (max_amount_currency   is null));
