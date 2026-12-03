-- A franchise's legal profile: legal entity, tax ids and addresses. The franchise table has no legal name, so the profile carries
-- it. Every row carries tenant_id and every query filters on it. A profile is replaced as a whole under optimistic locking
-- (version). Nothing existing is read, changed or deleted by this migration.
create table franchise_legal_profile (
    franchise_id         varchar(64)  not null references franchise (id),
    tenant_id            varchar(64)  not null,
    entity_type          varchar(30),
    legal_name           varchar(200),
    trading_name         varchar(200),
    registration_number  varchar(50),
    registration_country varchar(2),
    tax_registered       boolean      not null default false,
    version              bigint       not null,
    updated_by           varchar(64),
    updated_at           timestamptz  not null,
    constraint pk_franchise_legal_profile primary key (tenant_id, franchise_id),
    constraint ck_franchise_legal_profile_entity_type check (entity_type is null or entity_type in
        ('INDIVIDUAL', 'SOLE_PROPRIETOR', 'PARTNERSHIP', 'LLP', 'PRIVATE_COMPANY', 'PUBLIC_COMPANY', 'NON_PROFIT', 'GOVERNMENT', 'OTHER'))
);

-- The profile's tax and registration ids: at most one per type.
create table franchise_tax_id (
    franchise_id varchar(64) not null,
    tenant_id    varchar(64) not null,
    tax_type     varchar(20) not null,
    tax_value    varchar(40) not null,
    constraint pk_franchise_tax_id primary key (franchise_id, tax_type),
    constraint fk_franchise_tax_id_profile foreign key (tenant_id, franchise_id)
        references franchise_legal_profile (tenant_id, franchise_id) on delete cascade
);
-- For later look-ups of who holds a tax id within an organization.
create index idx_franchise_tax_id_value on franchise_tax_id (tenant_id, tax_type, tax_value);

-- The profile's addresses: at most one registered and one operating address.
create table franchise_address (
    franchise_id varchar(64)  not null,
    tenant_id    varchar(64)  not null,
    kind         varchar(20)  not null,
    line1        varchar(200) not null,
    line2        varchar(200),
    city         varchar(100) not null,
    region       varchar(100),
    postal_code  varchar(12),
    country      varchar(2)   not null,
    constraint pk_franchise_address primary key (franchise_id, kind),
    constraint ck_franchise_address_kind check (kind in ('REGISTERED', 'OPERATING')),
    constraint fk_franchise_address_profile foreign key (tenant_id, franchise_id)
        references franchise_legal_profile (tenant_id, franchise_id) on delete cascade
);
