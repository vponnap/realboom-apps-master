-- §4.1/§4.6 legal entities. `created_by`/`created_at`/`updated_by`/`updated_at` back the shared
-- AuditInfo embeddable (com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable), reused
-- identically by locations and items below.
create table legal_entities (
    id                    varchar(36)  not null,
    code                  varchar(20)  not null,
    name                  varchar(120) not null,
    functional_currency   varchar(3)   not null,
    allow_negative_stock  bit          not null,
    active                bit          not null,
    version               int          not null,
    created_by            varchar(100),
    created_at            datetime(6),
    updated_by            varchar(100),
    updated_at            datetime(6),
    primary key (id)
) engine=InnoDB;

alter table legal_entities add constraint uk_legal_entities_code unique (code);
