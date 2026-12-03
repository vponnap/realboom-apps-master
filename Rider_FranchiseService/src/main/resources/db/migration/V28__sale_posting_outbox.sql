-- Sale posting outbox (docs/FRANCHISE_PLAN.md, step 11). When Rider_WalletService cannot be reached while a paid sale is posted,
-- the sale is kept here and answered SALE_QUEUED (not booked yet); a relay job books it in Wallet later with backoff. The shares are
-- not copied: they are the event's own ledger entries, read again at delivery time. One row per sale per organization; Wallet is
-- idempotent on the event id (Idempotency-Key sale:<eventId>), so a sale delivered by the relay and by the caller's retry is booked
-- once. Nothing existing is read, changed or deleted by this migration.
create table sale_posting_outbox (
    id               varchar(64)   primary key,
    tenant_id        varchar(64)   not null,
    event_id         varchar(200)  not null,
    app_code         varchar(100)  not null,
    request_type     varchar(60)   not null,
    source           varchar(20)   not null,
    payer_user_id    varchar(64),
    status           varchar(20)   not null default 'PENDING',
    attempts         integer       not null default 0,
    last_error       varchar(500),
    next_attempt_at  timestamptz   not null,
    locked_until     timestamptz,
    lock_token       varchar(36),
    created_at       timestamptz   not null,
    delivered_at     timestamptz,
    constraint uk_sale_posting_outbox_event unique (tenant_id, event_id),
    constraint ck_sale_posting_outbox_status check (status in ('PENDING', 'DELIVERED', 'REFUSED', 'REVERSED'))
);

-- The relay reads the pending ones that are due, oldest first.
create index idx_sale_posting_outbox_due on sale_posting_outbox (next_attempt_at) where status = 'PENDING';
