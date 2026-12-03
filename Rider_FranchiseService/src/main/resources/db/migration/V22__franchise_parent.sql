-- A franchise can sit under another (a state franchise over district franchises): one optional parent per franchise.
-- Nothing changes for existing franchises (parent is null). Cycles and depth are checked by the service, not the database.
alter table franchise add column parent_franchise_id varchar(64) references franchise (id);
create index idx_franchise_parent on franchise (tenant_id, parent_franchise_id);
