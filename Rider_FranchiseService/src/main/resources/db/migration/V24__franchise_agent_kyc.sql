-- KYC documents of an agent (a franchise member), kept apart from the franchise's own documents so the franchise's onboarding checklist
-- is unchanged. Same document types and review states as the franchise's. Additive only.
create table franchise_agent_kyc_document (
    id              varchar(64)  primary key,
    tenant_id       varchar(64)  not null,
    franchise_id    varchar(64)  not null references franchise (id),
    member_id       varchar(64)  not null references franchise_member (id),
    doc_type        varchar(30)  not null,
    doc_number      varchar(64),
    dms_document_id varchar(64)  not null,
    file_name       varchar(255) not null,
    content_type    varchar(100),
    status          varchar(20)  not null,
    reject_reason   varchar(500),
    submitted_by    varchar(64),
    submitted_at    timestamptz  not null,
    reviewed_by     varchar(64),
    reviewed_at     timestamptz,
    constraint ck_agent_kyc_document_type check (doc_type in
        ('IDENTITY_PROOF', 'ADDRESS_PROOF', 'BUSINESS_REGISTRATION', 'TAX_CERTIFICATE', 'PHOTO', 'OTHER')),
    constraint ck_agent_kyc_document_status check (status in ('SUBMITTED', 'VERIFIED', 'REJECTED'))
);
create index idx_agent_kyc_member on franchise_agent_kyc_document (tenant_id, member_id, submitted_at);
