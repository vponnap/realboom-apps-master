-- Company-run sales in the ledger (docs/OPERATING_MODEL_DESIGN.md, section 6). A sale is operated by a franchise or by the
-- organization itself; an organization's own sale has no franchise. The operator's id is the franchise id or the organization
-- (tenant_id), so it is not stored twice. Existing rows are all franchise sales.
alter table ledger_entry alter column franchise_id drop not null;
alter table ledger_entry add column operator_type varchar(20) not null default 'FRANCHISE';
alter table ledger_entry add constraint ck_ledger_operator check (
    (operator_type = 'FRANCHISE' and franchise_id is not null) or (operator_type = 'ORGANIZATION' and franchise_id is null));
create index idx_ledger_organization_sales on ledger_entry (tenant_id, posted_at) where franchise_id is null;
