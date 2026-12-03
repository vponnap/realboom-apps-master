# Giving existing data its organization

After the organization (tenant) rollout, every service stores a `tenant_id` and limits reads to the caller's organization.
Rows written **before** the rollout have no organization: they stay visible to **every** organization until you backfill
them. Run this once per environment, **after** the new versions are deployed and **before** you rely on the separation.

Use your real organization id everywhere below. Find it with
`select id, code, name from tenants;` (UAM) or from the `tenantId` claim of a signed-in token. In this document it is
written `<ORG_ID>`.

## Order

1. Deploy gateway and UAM first (the token carries the organization and the `orgWide` claim).
2. Deploy the services below; their migrations add the `tenant_id` columns.
3. Backfill (this page).
4. Reindex search where noted.
5. Turn organization scoping on for the models that need it (see "Search").

## UAM (users, roles, org structure)

- Users that have no organization: start UAM once with `UAM_PLATFORM_ORG_CODE=<your org code>` and
  `UAM_PLATFORM_ORG_ADOPT_UNOWNED=true`, then switch the second setting off again. This gives every account without an
  organization to that one and fills in the memberships.
- Org-structure rows are stored under `railcab.uam.org-structure.default-tenant-id` (default `default`). Check which value
  your rows actually use before changing it:
  `select tenant_id, count(*) from org_units group by 1;` (use the real table names of your environment).

## Postgres services

Run each against the service's own database.

```sql
-- Payment
UPDATE payments                SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE payment_refunds         SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE wallet_topup_sessions   SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE driver_payments         SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE driver_payouts          SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE driver_incentives       SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE driver_safety_deposits  SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE split_fare_requests     SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE wallet_transactions     SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;

-- NMS (when it runs on Postgres)
UPDATE nms_messages            SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE nms_logs                SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE nms_delivery_attempts   SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE nms_in_app_notifications SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE nms_broadcasts          SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE nms_device_tokens       SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;

-- Onboarding
UPDATE onboarding_submissions  SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;

-- DMS (when it runs on Postgres)
UPDATE dms_documents           SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;

-- Audit
UPDATE audit_events            SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;

-- Workflow
UPDATE workflow_change_requests SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE workflow_callbacks       SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
```

Wallet already stores an organization on every ledger row (NOT NULL); rows written before the rollout carry `default`.
If your organization id is not `default`, move them deliberately and with the service stopped (every unique index starts
with the organization), or keep treating `default` as the platform organization.

Workflow **process instances** keep their organization in the `organizationId` process variable; there is nothing to
backfill for finished history, and open instances without it stay visible to everyone until completed.

## Ride, dispatch, customer, driver earnings, train (Postgres)

```sql
-- Ride
UPDATE ride_requests           SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE trip_history            SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE ride_lifecycle_entries  SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE sos_alerts              SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;

-- Dispatch
UPDATE dispatch_search              SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE driver_ride_request_events   SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE drivers                      SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;

-- Customer
UPDATE customers                  SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE customer_support_tickets   SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE corporate_accounts         SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE corporate_employees        SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE user_feedbacks             SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;

-- Driver earnings
UPDATE driver_payouts     SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE driver_incentives  SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;

-- Train (JPA mode; the Mongo collections have the same names, see below)
UPDATE train_bookings       SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE train_cancellations  SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE travel_users         SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE irctc_accounts       SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
UPDATE report_jobs          SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;

-- Pricing: only the records that belong to one organization (redemptions)
UPDATE promo_code_usages SET tenant_id = '<ORG_ID>' WHERE tenant_id IS NULL;
```

## Shared catalog tables: do NOT backfill

In these tables a row with no organization is a **shared default** that every organization falls back to (an
organization's own row, when it has one, wins). That is the intended state, so leave them as they are. Backfilling them
would turn the shared defaults into one organization's private rows and every other organization would lose them.

| Service | Tables |
|---|---|
| Config | `config_value`, `config_value_history`, `config_city`, `config_banner`, `config_faq`, `config_app_version` |
| Pricing | `fare_configs`, `promo_codes`, `geo_zones` |
| Train | `train_class_commissions` |

Only set `tenant_id` on one of these rows when it really must belong to a single organization, for example
`UPDATE promo_codes SET tenant_id = '<ORG_ID>' WHERE code = 'ONLYFORTHEM';`. The Location service keeps driver positions in
Redis and has nothing to migrate (positions refresh with the next ping).

## Mongo services

```js
// DMS
db.dms_documents.updateMany({ $or: [{ tenantId: null }, { tenantId: { $exists: false } }] }, { $set: { tenantId: "<ORG_ID>" } })
// NMS
["nms_messages","nms_logs","nms_delivery_attempts","nms_in_app_notifications","nms_broadcasts","nms_device_tokens"].forEach(c =>
  db[c].updateMany({ $or: [{ tenantId: null }, { tenantId: { $exists: false } }] }, { $set: { tenantId: "<ORG_ID>" } }))
// Train (Mongo mode)
["train_bookings","train_cancellations","travel_users","irctc_accounts"].forEach(c =>
  db[c].updateMany({ $or: [{ tenantId: null }, { tenantId: { $exists: false } }] }, { $set: { tenantId: "<ORG_ID>" } }))
// Audit (collection name = the service's AUDIT_EVENTS_COLLECTION constant)
db.audit_events.updateMany({ $or: [{ tenantId: null }, { tenantId: { $exists: false } }] }, { $set: { tenantId: "<ORG_ID>" } })
```

## Search

- Reindex users after UAM has their organization: `POST /api/v1/uam/search/reindex?model=USER` (SUPER_ADMIN), then read the
  status with `GET` on the same path.
- Reindex DMS documents after the backfill: `POST` the DMS reindex endpoint (`SearchReindexController`).
- A model is only limited by organization when it is listed in `railcab.search.tenant-scoping.models.<MODEL>=OWN`. Users,
  roles, API clients and security policies are built in, and so are RIDE, DRIVER, VEHICLE, SUPPORT_TICKET, REFUND_REQUEST and VENDOR (no service indexes them yet, so they start closed). Add `DOCUMENT` **only after** the DMS backfill and reindex, or
  existing documents disappear from search.
- The `dev` profile switches organization scoping off (`railcab.search.tenant-scoping.enabled=false`). Do not run it in
  production.

## Check

For each table, nothing should be left without an organization:

```sql
select count(*) from payments where tenant_id is null;
```

Then sign in as a user of a second test organization and confirm the lists, the audit screen and the search show nothing
of the first organization's data.
