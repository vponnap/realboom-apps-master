-- Read-only report: event types already used that the event type catalog (V23) does not know, per organization.
-- Nothing is changed. A row here means a commission plan or past ledger entries name a code that a new plan or posting could no
-- longer use (400 UNKNOWN_EVENT_TYPE): add the code to the catalog (Event types screen, or POST /api/v1/franchise/event-types) or
-- retire the plan. Run with psql against the franchise database: psql "$FRANCHISE_DB_URL" -f ops/event-type-catalog-report.sql

-- 1. Commission plans of the event-type level whose event type is not in force for their organization.
select p.tenant_id, 'commission_plan' as used_in, p.event_type as code, count(*) as rows_using_it
from commission_plan p
where p.event_type <> ''
  and not exists (select 1 from event_type e
                  where e.code = p.event_type and (e.tenant_id is null or e.tenant_id = p.tenant_id))
group by p.tenant_id, p.event_type

union all

-- 2. Ledger entries posted with an event type that is not in force for their organization.
select l.tenant_id, 'ledger_entry' as used_in, l.event_type as code, count(*) as rows_using_it
from ledger_entry l
where not exists (select 1 from event_type e
                  where e.code = l.event_type and (e.tenant_id is null or e.tenant_id = l.tenant_id))
group by l.tenant_id, l.event_type

order by 1, 2, 3;
