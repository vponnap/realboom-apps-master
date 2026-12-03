-- Agent wallet allocations (an outbox). A franchise is given a multiple of its fee (twice by default) to share equally between
-- the agent places of an application; when a person becomes an agent their share is recorded here in the same transaction and
-- then credited to their central wallet by Rider_WalletService (the only writer of balances). One allocation per membership:
-- re-adding the same membership never credits twice. Nothing existing is read, changed or deleted by this migration.
create table agent_wallet_allocation (
    id               varchar(64)    primary key,
    tenant_id        varchar(64)    not null,
    franchise_id     varchar(64)    not null references franchise (id),
    member_id        varchar(64)    not null,
    agent_user_id    varchar(64)    not null,
    application_code varchar(100)   not null,
    amount           numeric(19, 2) not null check (amount > 0),
    currency         varchar(3)     not null,
    status           varchar(20)    not null default 'PENDING',
    attempts         integer        not null default 0,
    last_error       varchar(500),
    next_attempt_at  timestamptz    not null,
    locked_until     timestamptz,
    lock_token       varchar(36),
    created_at       timestamptz    not null,
    credited_at      timestamptz,
    constraint uk_agent_wallet_allocation_member unique (tenant_id, member_id)
);

-- The delivery job reads the pending ones that are due, oldest first.
create index idx_agent_wallet_allocation_due on agent_wallet_allocation (next_attempt_at) where status = 'PENDING';
