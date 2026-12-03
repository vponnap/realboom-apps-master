-- §4.3 locations. The site root row (parent_id null, level = 'SITE') plays the role the FSD calls
-- `Site` -- see Location's class comment for why there's no separate sites table.
create table locations (
    id                 varchar(36)   not null,
    site_id            varchar(36)   not null,
    parent_id          varchar(36),
    code               varchar(20)   not null,
    name               varchar(120)  not null,
    level              varchar(20)   not null,
    location_type      varchar(20),
    pick_sequence      int,
    capacity_weight    decimal(18,4),
    capacity_volume    decimal(18,4),
    mixing_rule        varchar(30)   not null,
    temperature_band   varchar(20),
    pickable           bit           not null,
    countable          bit           not null,
    status             varchar(20)   not null,
    owning_entity_id   varchar(36),
    timezone           varchar(60),
    version            int           not null,
    created_by         varchar(100),
    created_at         datetime(6),
    updated_by         varchar(100),
    updated_at         datetime(6),
    primary key (id)
) engine=InnoDB;

alter table locations add constraint uk_locations_site_code unique (site_id, code);
alter table locations add constraint fk_locations_parent foreign key (parent_id) references locations (id);
alter table locations add constraint fk_locations_owning_entity foreign key (owning_entity_id) references legal_entities (id);

create table location_hazmat_allowed (
    location_id   varchar(36) not null,
    hazmat_class  varchar(20) not null
) engine=InnoDB;

alter table location_hazmat_allowed add constraint fk_location_hazmat_allowed_location foreign key (location_id) references locations (id);
