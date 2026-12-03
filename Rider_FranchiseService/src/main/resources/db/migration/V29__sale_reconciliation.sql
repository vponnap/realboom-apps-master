-- Nightly Franchise-Wallet sale reconciliation (docs/FRANCHISE_PLAN.md, step 11): for each organization and UTC day, Franchise's
-- split log (ledger_entry) is compared with Wallet's SALE journals. One run row per (organization, day), rechecked in place on later
-- nights, so a rerun never adds a second result; its per-vertical totals and mismatches are replaced with each finished check. The
-- lease lets several instances run the job without checking the same day twice. Every row carries tenant_id and every query
-- filters on it.
create table sale_reconciliation_run (
    id               varchar(64)  primary key,
    tenant_id        varchar(64)  not null,
    business_day     date         not null,
    status           varchar(16)  not null,
    attempts         integer      not null default 0,
    started_at       timestamptz  not null,
    finished_at      timestamptz,
    lease_until      timestamptz,
    franchise_events integer      not null default 0,
    wallet_events    integer      not null default 0,
    matched          integer      not null default 0,
    mismatches       integer      not null default 0,
    truncated        boolean      not null default false,
    failure_reason   varchar(1000),
    constraint uk_sale_reconciliation_day unique (tenant_id, business_day),
    constraint ck_sale_reconciliation_status check (status in ('RUNNING', 'MATCHED', 'MISMATCHED', 'FAILED'))
);
-- The screen lists newest day first; the job looks for failed days to retry.
create index idx_sale_reconciliation_status on sale_reconciliation_run (status, business_day);

create table sale_reconciliation_vertical (
    run_id           varchar(64)   not null references sale_reconciliation_run (id) on delete cascade,
    tenant_id        varchar(64)   not null,
    vertical         varchar(100)  not null,
    franchise_count  integer       not null,
    franchise_gross  numeric(16,2) not null,
    wallet_count     integer       not null,
    wallet_gross     numeric(16,2) not null,
    matched          integer       not null,
    mismatched       integer       not null,
    constraint pk_sale_reconciliation_vertical primary key (run_id, vertical)
);

create table sale_reconciliation_mismatch (
    run_id           varchar(64)   not null references sale_reconciliation_run (id) on delete cascade,
    tenant_id        varchar(64)   not null,
    event_id         varchar(150)  not null,
    vertical         varchar(100)  not null,
    mismatch_type    varchar(30)   not null,
    franchise_gross  numeric(16,2),
    wallet_gross     numeric(16,2),
    detail           varchar(1000),
    constraint pk_sale_reconciliation_mismatch primary key (run_id, event_id),
    constraint ck_sale_reconciliation_mismatch_type
        check (mismatch_type in ('MISSING_IN_WALLET', 'MISSING_IN_FRANCHISE', 'AMOUNT_DIFFERS', 'SPLIT_DIFFERS'))
);
create index idx_sale_reconciliation_mismatch_tenant on sale_reconciliation_mismatch (tenant_id, run_id, mismatch_type);

-- The job reads one organization's split log one day at a time.
create index if not exists idx_ledger_tenant_posted on ledger_entry (tenant_id, posted_at);
