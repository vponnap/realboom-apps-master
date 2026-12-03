-- The agent places of a franchise opened from a package now come only from the package's fee plan (fee schedule row "max agents"),
-- so the package no longer stores its own copy. Dropping the column also drops its check constraint (ck_package_template_places).
alter table franchise_package_template drop column agent_places;
