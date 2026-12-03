-- Franchise onboarding: the onboarding status on the franchise (activation gate), KYC documents, the payout bank account and the
-- agreement. Existing franchises become ONBOARDED through the column default, so nothing changes for them; a franchise opened from
-- now on is inserted as ONBOARDING by the service. Every new row carries tenant_id and every query filters on it. Nothing existing
-- is deleted.
alter table franchise
    add column onboarding_status varchar(20) not null default 'ONBOARDED',
    add column activated_at      timestamptz,
    add column activated_by      varchar(64);
alter table franchise
    add constraint ck_franchise_onboarding_status check (onboarding_status in ('ONBOARDING', 'ONBOARDED'));

-- KYC documents: the file is in the document service (dms_document_id); at most 20 per franchise (checked by the service).
create table franchise_kyc_document (
    id              varchar(64)  primary key,
    franchise_id    varchar(64)  not null references franchise (id),
    tenant_id       varchar(64)  not null,
    doc_type        varchar(30)  not null,
    doc_number      varchar(50),
    dms_document_id varchar(64)  not null,
    file_name       varchar(255) not null,
    content_type    varchar(100),
    status          varchar(20)  not null,
    reject_reason   varchar(500),
    submitted_by    varchar(64),
    submitted_at    timestamptz  not null,
    reviewed_by     varchar(64),
    reviewed_at     timestamptz,
    constraint ck_franchise_kyc_document_type check (doc_type in
        ('IDENTITY_PROOF', 'ADDRESS_PROOF', 'BUSINESS_REGISTRATION', 'TAX_CERTIFICATE', 'PHOTO', 'OTHER')),
    constraint ck_franchise_kyc_document_status check (status in ('SUBMITTED', 'VERIFIED', 'REJECTED'))
);
create index idx_franchise_kyc_document on franchise_kyc_document (tenant_id, franchise_id, submitted_at);

-- The account a franchise is paid out to: one per franchise, replaced as a whole under optimistic locking (version).
create table franchise_bank_account (
    franchise_id          varchar(64)  not null references franchise (id),
    tenant_id             varchar(64)  not null,
    holder_name           varchar(200) not null,
    country               varchar(2)   not null,
    currency              varchar(3)   not null,
    bank_name             varchar(100),
    account_number        varchar(34),
    iban                  varchar(34),
    routing_code          varchar(11),
    routing_type          varchar(20),
    proof_dms_document_id varchar(64)  not null,
    proof_file_name       varchar(255) not null,
    status                varchar(20)  not null,
    reject_reason         varchar(500),
    reviewed_by           varchar(64),
    reviewed_at           timestamptz,
    version               bigint       not null,
    updated_by            varchar(64),
    updated_at            timestamptz  not null,
    constraint pk_franchise_bank_account primary key (tenant_id, franchise_id),
    constraint ck_franchise_bank_account_status check (status in ('SUBMITTED', 'VERIFIED', 'REJECTED')),
    constraint ck_franchise_bank_account_routing check (routing_type is null or routing_type in ('IFSC', 'ABA', 'SORT_CODE', 'SWIFT')),
    constraint ck_franchise_bank_account_identified check (account_number is not null or iban is not null)
);

-- The franchise agreement: one per franchise, replaced as a whole under optimistic locking (version). The security deposit is an
-- amount with its own currency, set together or not at all (the V14 convention); three decimals so currencies such as KWD fit.
create table franchise_agreement (
    franchise_id                varchar(64)  not null references franchise (id),
    tenant_id                   varchar(64)  not null,
    agreement_number            varchar(50)  not null,
    signed_on                   date         not null,
    starts_on                   date         not null,
    ends_on                     date,
    renewal                     varchar(20)  not null,
    exclusive_territory         boolean      not null default false,
    security_deposit            numeric(17, 3),
    security_deposit_currency   varchar(3),
    signed_copy_dms_document_id varchar(64)  not null,
    signed_copy_file_name       varchar(255) not null,
    version                     bigint       not null,
    recorded_by                 varchar(64),
    recorded_at                 timestamptz  not null,
    constraint pk_franchise_agreement primary key (tenant_id, franchise_id),
    constraint ck_franchise_agreement_renewal check (renewal in ('NONE', 'AUTO', 'BY_NOTICE')),
    constraint ck_franchise_agreement_dates check (ends_on is null or ends_on >= starts_on),
    constraint ck_franchise_agreement_deposit check (security_deposit is null or security_deposit >= 0),
    constraint ck_franchise_agreement_deposit_currency check ((security_deposit is null) = (security_deposit_currency is null))
);
