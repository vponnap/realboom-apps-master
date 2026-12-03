-- §5.14 FR-SEC-008 / §3.4 / §12.3 CFR-02/03 security.rbac (SEC) module.
-- Role: named, versioned permission/threshold bundle. RoleAssignment: role held by a user over a
-- scope (empty scope sets = wildcard, §3.4 "Wildcards allowed"). SoDRule: conflicting role-pair
-- matrix (BR-063). ElectronicSignature: append-only, tamper-evident signature record (CFR-02/03).
-- BreakGlassElevation: time-boxed, justified permission elevation (FR-SEC-008).
-- `created_by`/`created_at`/`updated_by`/`updated_at` back the shared AuditInfo embeddable
-- (com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable), reused identically elsewhere.
-- SoDRule, ElectronicSignature and BreakGlassElevation carry no audit/version fields, matching
-- their domain classes exactly.

create table roles (
    id             varchar(36)  not null,
    code           varchar(40)  not null,
    name           varchar(120) not null,
    system_role    bit          not null,
    version        int          not null,
    created_by     varchar(100),
    created_at     datetime(6),
    updated_by     varchar(100),
    updated_at     datetime(6),
    primary key (id)
) engine=InnoDB;

alter table roles add constraint uk_roles_code unique (code);

create table role_permissions (
    role_id          varchar(36) not null,
    permission_code  varchar(30) not null
) engine=InnoDB;

alter table role_permissions add constraint fk_role_permissions_role foreign key (role_id) references roles (id);

create table role_permission_thresholds (
    role_id          varchar(36)    not null,
    permission_code  varchar(30)    not null,
    threshold_value  decimal(18,4)
) engine=InnoDB;

alter table role_permission_thresholds add constraint fk_role_permission_thresholds_role foreign key (role_id) references roles (id);

create table role_assignments (
    id                       varchar(36)  not null,
    user_id                  varchar(100) not null,
    role_id                  varchar(36)  not null,
    effective_from           datetime(6),
    effective_until          datetime(6),
    delegated_from_user_id   varchar(100),
    active                   bit          not null,
    version                  int          not null,
    created_by               varchar(100),
    created_at               datetime(6),
    updated_by               varchar(100),
    updated_at               datetime(6),
    primary key (id)
) engine=InnoDB;

alter table role_assignments add constraint fk_role_assignments_role foreign key (role_id) references roles (id);

create index ix_role_assignments_user on role_assignments (user_id);

create table role_assignment_scope_entities (
    role_assignment_id  varchar(36) not null,
    entity_id           varchar(36) not null
) engine=InnoDB;

alter table role_assignment_scope_entities add constraint fk_role_assignment_scope_entities_assignment foreign key (role_assignment_id) references role_assignments (id);

create table role_assignment_scope_sites (
    role_assignment_id  varchar(36) not null,
    site_id             varchar(36) not null
) engine=InnoDB;

alter table role_assignment_scope_sites add constraint fk_role_assignment_scope_sites_assignment foreign key (role_assignment_id) references role_assignments (id);

create table role_assignment_scope_item_categories (
    role_assignment_id  varchar(36) not null,
    item_category_id    varchar(36) not null
) engine=InnoDB;

alter table role_assignment_scope_item_categories add constraint fk_role_assignment_scope_item_categories_assignment foreign key (role_assignment_id) references role_assignments (id);

create table sod_rules (
    id            varchar(36) not null,
    role_code_a   varchar(40) not null,
    role_code_b   varchar(40) not null,
    hard_block    bit         not null,
    primary key (id)
) engine=InnoDB;

create table electronic_signatures (
    id              varchar(36)  not null,
    actor_id        varchar(100) not null,
    printed_name    varchar(200) not null,
    action_meaning  varchar(200) not null,
    subject_type    varchar(60)  not null,
    subject_id      varchar(36)  not null,
    signed_at       datetime(6)  not null,
    record_hash     varchar(64)  not null,
    primary key (id)
) engine=InnoDB;

create table break_glass_elevations (
    id             varchar(36)  not null,
    actor_id       varchar(100) not null,
    permission     varchar(30)  not null,
    justification  varchar(500) not null,
    granted_at     datetime(6)  not null,
    expires_at     datetime(6)  not null,
    reviewed_by    varchar(100),
    reviewed_at    datetime(6),
    review_notes   varchar(500),
    primary key (id)
) engine=InnoDB;
