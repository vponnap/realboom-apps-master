-- Agent deal: the commission rate and payout terms the franchise owner agreed with one agent for one application.
-- Append-only and effective-dated: a change is a new row (deal_version + 1) that starts on effective_from, at least the notice period
-- after it was announced, so earnings already accrued are never repriced. Only a row that has not started yet may be replaced.
-- Every row carries tenant_id and every query filters on it.

create table agent_deal (
    id                    varchar(64)   primary key,
    tenant_id             varchar(64)   not null,
    franchise_id          varchar(64)   not null references franchise (id),
    application_code      varchar(100)  not null,
    agent_user_id         varchar(64)   not null,
    deal_version          integer       not null,
    rate_bp               integer       not null,
    minimum_payout_amount numeric(14,2) not null,
    payout_fee_amount     numeric(14,2) not null,
    payout_cycle          varchar(12)   not null,
    currency              varchar(3)    not null,
    effective_from        date          not null,
    notice_days           integer       not null,
    announced_by          varchar(64)   not null,
    announced_at          timestamp(6)  not null,
    constraint ck_agent_deal_rate check (rate_bp between 0 and 10000),
    constraint ck_agent_deal_amounts check (minimum_payout_amount >= 0 and payout_fee_amount >= 0),
    constraint ck_agent_deal_cycle check (payout_cycle in ('DAILY', 'WEEKLY', 'FORTNIGHTLY', 'MONTHLY')),
    constraint uk_agent_deal_version unique (tenant_id, franchise_id, application_code, agent_user_id, deal_version),
    constraint uk_agent_deal_start unique (tenant_id, franchise_id, application_code, agent_user_id, effective_from)
);
create index idx_agent_deal_agent on agent_deal (tenant_id, agent_user_id, effective_from);
