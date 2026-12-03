-- Source transactions mark canonical records for the shared SearchAPI. No per-user snapshots.
create table franchise_search_tenant (
 tenant_id varchar(64) primary key
);
create table franchise_search_work (
 tenant_id varchar(64) not null,
 model varchar(80) not null,
 revision bigint not null default 1,
 enqueued_at timestamp not null default current_timestamp,
 lease_until timestamp not null default timestamp '1970-01-01',
 lease_token varchar(64),
 last_error varchar(120),
 primary key(tenant_id,model)
);
create table franchise_search_manifest (
 tenant_id varchar(64) not null,
 model varchar(80) not null,
 model_key varchar(200) not null,
 generation varchar(64) not null,
 primary key(tenant_id,model,model_key)
);
create function franchise_search_mark(t varchar, models text[]) returns void language plpgsql as $$
declare m text; fresh integer;
begin
 if t is null or t = '' then return; end if;
 if t <> '*' then
  insert into franchise_search_tenant values(t) on conflict do nothing;
  get diagnostics fresh = row_count;
  if fresh > 0 then
   insert into franchise_search_work(tenant_id,model) values(t,'FRANCHISE_EVENT_TYPE')
   on conflict(tenant_id,model) do update set revision=franchise_search_work.revision+1;
  end if;
 end if;
 foreach m in array models loop
  insert into franchise_search_work(tenant_id,model) values(t,m)
  on conflict(tenant_id,model) do update set revision=franchise_search_work.revision+1;
 end loop;
end $$;
create function franchise_search_changed() returns trigger language plpgsql as $$
declare r jsonb; t varchar; old_t varchar; models text[]; known record;
begin
 r = case when tg_op='DELETE' then to_jsonb(old) else to_jsonb(new) end;
 t = r->>'tenant_id';
 models = case tg_table_name
  when 'franchise' then array['FRANCHISE_FRANCHISE','FRANCHISE_MINE']
  when 'franchise_application' then array['FRANCHISE_FRANCHISE','FRANCHISE_MINE','FRANCHISE_MEMBER','FRANCHISE_ADMIN_MEMBER']
  when 'franchise_member' then array['FRANCHISE_FRANCHISE','FRANCHISE_MINE','FRANCHISE_AGENT','FRANCHISE_MEMBER','FRANCHISE_ADMIN_MEMBER','FRANCHISE_DRIVER','FRANCHISE_ADMIN_DRIVER']
  when 'franchise_plan' then array['FRANCHISE_PLAN']
  when 'franchise_fee_schedule' then array['FRANCHISE_FEE_SCHEDULE']
  when 'commission_plan' then array['FRANCHISE_COMMISSION_PLAN']
  when 'commission_plan_line' then array['FRANCHISE_COMMISSION_PLAN']
  when 'referral_plan' then array['FRANCHISE_REFERRAL_PLAN']
  when 'payout_rule' then array['FRANCHISE_PAYOUT_RULE']
  when 'franchise_package_template' then array['FRANCHISE_PACKAGE_TEMPLATE']
  when 'named_money_plan' then array['FRANCHISE_FEE_SCHEDULE','FRANCHISE_COMMISSION_PLAN','FRANCHISE_REFERRAL_PLAN','FRANCHISE_PACKAGE_TEMPLATE']
  when 'event_type' then array['FRANCHISE_EVENT_TYPE']
  when 'driver_subscription_plan' then array['FRANCHISE_DRIVER_SUBSCRIPTION_PLAN','FRANCHISE_DRIVER_SUBSCRIPTION']
  when 'driver_subscription' then array['FRANCHISE_DRIVER_SUBSCRIPTION']
  when 'driver_subscription_charge' then array['FRANCHISE_DRIVER_SUBSCRIPTION_CHARGE']
  when 'ledger_entry' then array['FRANCHISE_LEDGER_ENTRY']
  when 'payout_request' then array['FRANCHISE_PAYOUT']
  when 'sale_reconciliation_run' then array['FRANCHISE_SALE_RECONCILIATION']
  when 'location' then array['FRANCHISE_LOCATION','FRANCHISE_LOCATION_CHILD','FRANCHISE_PLACE_OPTION','FRANCHISE_PLACE_OPTION_CHILD']
  else array[]::text[] end;
 if tg_table_name='location' then
  perform franchise_search_mark('*',models);
  for known in select tenant_id from franchise_search_tenant loop
   perform franchise_search_mark(known.tenant_id,array['FRANCHISE_PLAN','FRANCHISE_FRANCHISE','FRANCHISE_MINE']);
  end loop;
 elsif t is null then
  for known in select tenant_id from franchise_search_tenant loop
   perform franchise_search_mark(known.tenant_id,models);
  end loop;
 else
  perform franchise_search_mark(t,models);
  if tg_op='UPDATE' then
   old_t = to_jsonb(old)->>'tenant_id';
   if old_t is distinct from t then perform franchise_search_mark(old_t,models); end if;
  end if;
 end if;
 return null;
end $$;
create trigger franchise_search_changed after insert or update or delete on franchise for each row execute function franchise_search_changed();
create trigger franchise_application_search_changed after insert or update or delete on franchise_application for each row execute function franchise_search_changed();
create trigger franchise_member_search_changed after insert or update or delete on franchise_member for each row execute function franchise_search_changed();
create trigger franchise_plan_search_changed after insert or update or delete on franchise_plan for each row execute function franchise_search_changed();
create trigger franchise_fee_schedule_search_changed after insert or update or delete on franchise_fee_schedule for each row execute function franchise_search_changed();
create trigger commission_plan_search_changed after insert or update or delete on commission_plan for each row execute function franchise_search_changed();
create trigger commission_plan_line_search_changed after insert or update or delete on commission_plan_line for each row execute function franchise_search_changed();
create trigger referral_plan_search_changed after insert or update or delete on referral_plan for each row execute function franchise_search_changed();
create trigger payout_rule_search_changed after insert or update or delete on payout_rule for each row execute function franchise_search_changed();
create trigger franchise_package_template_search_changed after insert or update or delete on franchise_package_template for each row execute function franchise_search_changed();
create trigger named_money_plan_search_changed after insert or update or delete on named_money_plan for each row execute function franchise_search_changed();
create trigger event_type_search_changed after insert or update or delete on event_type for each row execute function franchise_search_changed();
create trigger driver_subscription_plan_search_changed after insert or update or delete on driver_subscription_plan for each row execute function franchise_search_changed();
create trigger driver_subscription_search_changed after insert or update or delete on driver_subscription for each row execute function franchise_search_changed();
create trigger driver_subscription_charge_search_changed after insert or update or delete on driver_subscription_charge for each row execute function franchise_search_changed();
create trigger ledger_entry_search_changed after insert or update or delete on ledger_entry for each row execute function franchise_search_changed();
create trigger payout_request_search_changed after insert or update or delete on payout_request for each row execute function franchise_search_changed();
create trigger sale_reconciliation_run_search_changed after insert or update or delete on sale_reconciliation_run for each row execute function franchise_search_changed();
create trigger location_search_changed after insert or update or delete on location for each row execute function franchise_search_changed();
-- Existing records are backfilled asynchronously, including effective shared event types for each known organization.
insert into franchise_search_tenant
select tenant_id from franchise where tenant_id is not null
union
select tenant_id from franchise_application where tenant_id is not null
union
select tenant_id from franchise_member where tenant_id is not null
union
select tenant_id from franchise_plan where tenant_id is not null
union
select tenant_id from franchise_fee_schedule where tenant_id is not null
union
select tenant_id from commission_plan where tenant_id is not null
union
select tenant_id from commission_plan_line where tenant_id is not null
union
select tenant_id from referral_plan where tenant_id is not null
union
select tenant_id from payout_rule where tenant_id is not null
union
select tenant_id from franchise_package_template where tenant_id is not null
union
select tenant_id from named_money_plan where tenant_id is not null
union
select tenant_id from event_type where tenant_id is not null
union
select tenant_id from driver_subscription_plan where tenant_id is not null
union
select tenant_id from driver_subscription where tenant_id is not null
union
select tenant_id from driver_subscription_charge where tenant_id is not null
union
select tenant_id from ledger_entry where tenant_id is not null
union
select tenant_id from payout_request where tenant_id is not null
union
select tenant_id from sale_reconciliation_run where tenant_id is not null
on conflict do nothing;
do $$
declare t record;
begin
 perform franchise_search_mark('*',array['FRANCHISE_LOCATION','FRANCHISE_LOCATION_CHILD','FRANCHISE_PLACE_OPTION','FRANCHISE_PLACE_OPTION_CHILD']);
 for t in select tenant_id from franchise_search_tenant loop
  perform franchise_search_mark(t.tenant_id,array['FRANCHISE_FRANCHISE','FRANCHISE_PLAN','FRANCHISE_AGENT','FRANCHISE_ADMIN_MEMBER','FRANCHISE_MEMBER','FRANCHISE_ADMIN_DRIVER','FRANCHISE_DRIVER','FRANCHISE_FEE_SCHEDULE','FRANCHISE_COMMISSION_PLAN','FRANCHISE_REFERRAL_PLAN','FRANCHISE_PAYOUT_RULE','FRANCHISE_EVENT_TYPE','FRANCHISE_PACKAGE_TEMPLATE','FRANCHISE_DRIVER_SUBSCRIPTION_PLAN','FRANCHISE_DRIVER_SUBSCRIPTION','FRANCHISE_DRIVER_SUBSCRIPTION_CHARGE','FRANCHISE_LEDGER_ENTRY','FRANCHISE_PAYOUT','FRANCHISE_SALE_RECONCILIATION','FRANCHISE_MINE']);
 end loop;
end $$;
