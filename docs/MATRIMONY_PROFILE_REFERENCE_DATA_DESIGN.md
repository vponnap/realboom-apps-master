# Matrimony profile reference data (dropdowns instead of free text)

## Current state (found)

- Ops "Add a customer" (`matrimonial-web-ops` `agent/add-customer`) draws the active `MATRIMONY_AGENT_MEMBER` onboarding schema with the shared
  `rou-onboarding-form`. A TEXT field becomes a dropdown **only** when Ops configured values for it in Platform Config
  (`/config/options?category=`), and only five categories exist (`COMMUNITY, RELIGION, EDUCATION, PROFESSION, MOTHER_TONGUE`).
  Nothing is seeded, so on a fresh deployment every field is free text.
- Gothram, nakshatra, country, state and city have no category at all. Height is a number (API: 50-272 cm). Annual income is a `Long`.
- `PlatformConfigOption` has no parent, so state/city cannot depend on country/state.
- The profile fields in the API are plain strings; the lists are advisory (never enforced), so old free-text values keep loading and saving.
- Public/Ops endpoints: `GET /config/options` (active, public) and `/ops/config/options` (list all, create, activate, deactivate).
- Postgres is the production backend: every schema change needs both `db/migration` (MySQL) and `db/migration-postgresql`.

## Decisions

1. **No third-party geo package.** `country-state-city` is GPL-3.0 (17 MB, unmaintained since 2023) and `@countrystatecity/countries` is ODbL
   (59 MB). Neither is acceptable for a proprietary app or for the bundle. Instead country, state and city are **Ops-managed reference
   lists** seeded with India-first data (countries commonly used, all Indian states and union territories, major cities). Ops adds more in
   Platform Config; no deploy needed. Google Places or another keyed service is a later option.
2. **Hierarchy** via a nullable `parentValue` on `PlatformConfigOption` (state -> country name, city -> state name).
3. **Lists** (all categories seeded only when the category is empty, so Ops edits are never overwritten): RELIGION, COMMUNITY, MOTHER_TONGUE,
   EDUCATION, PROFESSION, GOTHRAM, NAKSHATRA (27), COUNTRY, STATE, CITY.
4. **Combobox, not a strict select.** The shared form gets a type-ahead field (`<input list>`/datalist) fed by `suggestions`; any typed value
   is accepted ("Other" never blocks onboarding). Country/state/city use `suggestions` plus `dependsOn` (child suggestions follow the parent
   answer, child is cleared when the parent changes).
5. **Income** stays numeric (API is `Long`) with a currency hint; **height** is a numeric field limited to 120-220 cm.
6. Self-registration uses the same lists through the public `GET /config/options` (no auth), exposed by the web sign-up form builder.

## Files

- matrimonial-api: `DomainEnums.ConfigCategory` (new values), `PlatformConfigOption` + entity + document + DTOs + service (`parentValue`),
  `GET /config/options?category=&parentValue=`, migrations `V46` (MySQL) / `V10`-style next number (PostgreSQL) for the column and the seeds.
- rou-shared-lib: `rou-onboarding-form` (`suggestions`, `dependsOn`), packed with `Rider-angular-common/build.sh`.
- matrimonial-web-ops: add-customer constants/service/ts, platform-config screen (new categories, parent column), i18n x7.
- matrimonial-web-customer: profile form(s) and the sign-up form use the same service.
- Flutter (not implemented): see the report.
