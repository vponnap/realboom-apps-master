# Deployment checklist: changes made on 2026-10-08 and 2026-10-09

Everything below was built and tested locally only (unit and slice tests, type and template checks). Nothing has run against real PostgreSQL, MongoDB, Redis, Eureka, the gateway or a browser. Work through the sections in order; each says what to check before moving on.

## 1. Build and publish

| Item | Action |
|---|---|
| Shared web library | Run `Rider-angular-common/build.sh` (builds `rou-shared-lib`, packs it, copies the `.tgz` into Rider_Web and Rider_AdminWeb), then `npm install` in both apps. The `.tgz` is not committed. If npm silently keeps an old copy, update the `integrity` of `node_modules/rou-shared-lib` in each `package-lock.json` to the sha512 of the new `.tgz`. |
| New web packages | Rider_Web: `@ng-idle/core` 16.0.0 (idle timeout). Rider_AdminWeb: `leaflet` 1.9.4 and `@types/leaflet` (fleet map). Run `npm install` and `ng build` once; the lock-file entries for these were edited or generated without a full build. |
| Jenkins job files | The Jenkinsfiles are in the separate `digital-apps` repo (`jenkins-pipeline/best-ride/`). Commit and push: Pricing (adds `Rider_ResilientClient` to the sparse checkout), and Dispatch, Ride, Location, Pricing, Workflow, Onboarding, Train (config-client variables). Earlier UAM, Train and Config edits there are also still unpushed. Rebuild every job after pushing. |
| Jenkins credential | Create the **Secret text** credential `bestride_internal_service_token`. Its value must equal the `RIDER_INTERNAL_SERVICE_TOKEN` the Config service pipeline uses. Without it the seven services' jobs fail at the start. |

## 2. Database migrations (never run on a real database)

| Service | Migration | What it does |
|---|---|---|
| Rider_RideService | `V7__ride_requests_created_at_index.sql` | index on `created_at` for the rides date-range filter |
| Rider_TrainService | `V6__report_jobs.sql` | tables for asynchronous admin report jobs |

Check each service starts with Flyway enabled and the migration applies. Train report jobs are **on by default** (`TRAIN_REPORT_JOBS_ENABLED`, default `true`); set it to `false` to switch the feature off without a rollback.

## 3. Privileges (the most important step)

### 3.1 New privileges, 698 to 722
Only SUPER_ADMIN holds them after deployment (UAM re-syncs SUPER_ADMIN from `privilege.json` at start). Grant to the staff roles that need them. Staff roles are created by a SUPER_ADMIN, so these grants live in the database, not in code.

- **Fleet map:** 698 `LOCATION_DRIVERS_LIVE_READ`
- **Customer admin:** 699 `CUSTOMER_ADMIN_LIST`, 700 `_READ`, 701 `_BLOCK`, 702 `_UNBLOCK`, 722 `CUSTOMER_ADMIN_STATS` (customer counts by status)
- **Train report jobs:** 703 `TRAIN_ADMIN_REPORT_JOB_CREATE`, 704 `_LIST`, 705 `_READ`, 706 `_DOWNLOAD`
- **Access management:** 707 `CLIENT_ROTATE_SECRET`, 708 `USER_DEVICE_TRUST`, 709 `USER_DEVICE_BLOCK`, 710 `USER_MFA_DISABLE`, 711 `REFRESH_TOKEN_PRINCIPAL_DELETE`
- **Pricing geo-zones (writes):** 712 `PRICING_GEO_ZONE_CREATE`, 713 `_UPDATE`, 714 `_DELETE`. These writes used to be covered by the broad `RIDER_PRICING_MANAGE`; a role that only has that wildcard loses geo-zone editing until it gets these.
- **Search re-index (UAM, NMS, DMS):** 715 to 720 (`*_SEARCH_REINDEX_CREATE` and `_READ`). Give them to the person who will run the backfill.
- **Payment refund:** 721 `ADMIN_PAYMENT_REFUND`. Grant to the finance roles that refund payments; the AdminWeb refund buttons are hidden without it and the gateway now enforces it.

A proposed role-by-role grant table is in `docs/PRIVILEGE_GRANTS_PROPOSAL.md` (not applied; confirm it first).

### 3.2 Existing admin privileges whose enforcement changed
These staff actions were open to any signed-in user and are now enforced. `AdminWebClientCoverageTest` proves it for the calls AdminWeb makes (most of the list below, plus the payment inquiry and list); the few it does not exercise (payment create and submit) were corrected by the same rule. Roles that perform them must hold the privilege, or they will get 403:

`ADMIN_USER_CREATE/UPDATE/DELETE/TOGGLE_STATUS`, `ADMIN_DRIVER_APPROVE/REJECT/SUSPEND/REACTIVATE/BGV_CLEAR`, `ADMIN_FARE_CONFIG_CREATE`, `ADMIN_SURGE_ZONE_OVERRIDE_SET/CLEAR`, `ADMIN_PAYOUT_INITIATE`, `ADMIN_DISPUTE_RESOLVE`, `ADMIN_INVOICE_GENERATE`, `ADMIN_NOTIFICATION_SEND/CANCEL/TEMPLATE_CREATE_ADMIN`, `ADMIN_SETTINGS_UPDATE`, `ADMIN_RIDE_OVERRIDE_FARE/FORCE_COMPLETE/REASSIGN/CANCEL/OVERRIDE_CANCELLATION_FEE`, `ADMIN_SUPPORT_REVIEW_CONFIRM/REOPEN`, `ADMIN_SUPPORT_TICKET_CREATE/ASSIGN/RESOLVE/REQUEST_RESOLUTION_REVIEW/ESCALATE/MESSAGE_CREATE`, `ADMIN_SUPPORT_REFUND_INITIATE`, `ADMIN_VEHICLE_CREATE/VERIFY/ACTIVATE/DEACTIVATE/UPDATE_LOCATION`, `ADMIN_VENDOR_APPROVE/REJECT/SUSPEND`, `ADMIN_PAYMENT_CREATE/CHECK_STATUS/SUBMIT/LIST`.

Reads are unchanged (still governed by `ADMIN_READ`), so read screens should not start returning 403.

### 3.3 Other privilege prerequisites from earlier work
- Privilege 697 `PLATFORM_ELEVATED_ACCESS` to every admin role that must act on other users' payments or workflow tasks.
- `GATEWAY_FORWARD_KEY` set on Payment and Workflow (same value as the gateway).

## 4. Gateway change: verify in UAM before relying on it

The gateway now **keeps the `admin` segment** when it forwards to AdminAPI (`RouteConfig` and `PrivilegeBasedAccessFilter`, kept identical): `/api/v1/admin/vendors/{id}/suspend` reaches AdminAPI as `/api/v1/admin/vendors/{id}/suspend`, which is what its controllers declare. Two endpoints AdminAPI serves outside `/admin` keep the plain path: public vendor registration (`vendors/register`) and the payment webhooks (`webhooks/...`).

After deploying the gateway and AdminAPI, in the browser's Network tab (or `curl` with a SUPER_ADMIN token) check:
1. Suspend or approve a driver or vendor in AdminWeb: the request is `/api/v1/admin/...` and returns 200 (not 404 and not 403).
2. AdminWeb payments screen loads (`/api/admin/payment/getall`) and an inquiry works.
3. Vendor self-registration from Rider_Web still works (`/api/v1/admin/vendors/register`).
4. The Razorpay and notification webhooks still reach AdminAPI (check the AdminAPI log).
5. A user with a role that does **not** hold `ADMIN_VENDOR_SUSPEND` gets 403 on the vendor suspend call.

Rollback: redeploy the previous gateway and the previous `privilege.json` together (they must change as a pair).

## 5. Configuration switches

| Setting | Where | Default | Note |
|---|---|---|---|
| `CONFIG_LIVE_ENABLED` | Jenkinsfile of Dispatch, Ride, Location, Pricing, Workflow, Onboarding, Train | `'false'` | Set `'true'` per service to read tunables from the Config service. Before switching on, make the Config values match what the deployment runs: Config seeds catalogue defaults on first start and would replace any property overridden by environment. |
| `CONFIG_SERVICE_URL`, `CONFIG_POLL_INTERVAL_SECONDS` | same Jenkinsfiles | `http://bestride-config-container:9022`, `30` | |
| `RIDER_INTERNAL_SERVICE_TOKEN` | same Jenkinsfiles, from the credential in section 1 | | Workflow and Train had no token before; they fail at startup with live config on if it is missing. |
| `railcab.search.reindex.batch-size` | UAM, NMS, DMS | 200 (max 1000) | records per page during the search re-index |

## 6. Search backfill (after UAM, NMS, DMS and Search are deployed)

Prerequisites: the Search service, Elasticsearch and the search Redis (`bestride-search-redis-container`) are running; UAM, NMS and DMS have `SEARCH_REDIS_HOST` pointing at it (already set in their Jenkinsfiles).

As a user holding the re-index privileges, in this order:
1. `POST /api/v1/uam/search/reindex`, then poll `GET` on the same path until `state` is `COMPLETED`. Add `?model=USER` (or ROLE, GROUP, TENANT, APPLICATION, API_CLIENT, SECURITY_POLICY) to run one model.
2. `POST /api/v1/nms/search/reindex` (notification templates), poll its `GET`.
3. `POST /api/dms/search/reindex` (documents), poll its `GET`.

Then open Rider_Web Access Management: the users, roles and groups lists should include records that existed before search was running. Check `failed` is 0 in each report; a non-zero count means Redis could not accept some events.

Existing NMS deployments: the SOS events are only seeded when the NMS events table is empty. Add `SOS_ALERT_RAISED`, `SOS_ALERT_ESCALATED` and `SOS_CONTACT_ALERT` through the NMS events admin API so the new default SOS templates take effect.

## 7. Web apps: what to check in a browser (none of this has been opened in one)

- **Sign-in and routes:** opening `/home` or any `/admin/...` URL without being signed in redirects to `/auth/login`.
- **Idle timeout:** after 9.5 minutes of no activity a warning with a 30 second countdown appears (Stay signed in / Log out); doing nothing signs the user out and shows the timed-out notice. Activity inside AdminWeb pages counts, because AdminWeb runs inside Rider_Web.
- **Privilege-based screens:** sign in as a role with few privileges: menu items and buttons for things it cannot do are hidden. If the new UAM endpoint `GET /api/v1/uam/identity/me/privileges` is not deployed yet, both apps fall back to the old role-based hints.
- **New screens:** rides date filters, live fleet map (Leaflet loads OpenStreetMap tiles from the public servers; consider your own tile host for production), customer admin (block/unblock).
- **Maker-checker badge:** a user who can review change requests sees a count next to "Change requests" in the Rider_Web sidebar (refreshed every minute; "99+" above 99; a dot when the menu is collapsed). Users without the privilege see nothing and no call is made.
- **Translations:** every new string exists in all 7 languages but the six non-English ones are AI-written and need native-speaker review before production.

## 8. Known gaps, not blockers

- Gateway/AdminAPI path agreement (section 4) is verified by tests and code reading only.
- Controls with no catalog entry stay ungated: the `/auth/sessions` self-service calls (AdminAPI no longer has an auth controller, so they most likely return 404). The payment reconcile and profile screens are intentionally open to the signed-in user.
- Search publishers for ride, driver, vehicle, support ticket, refund and vendor records do not exist; nothing queries search for those yet.
- Pre-existing failing tests: 4 in AdminWeb (app title spec, two audit-events specs) and the DMS full-application context test.
- Mobile-app services (Ride 13, Payment 5, Dispatch 3, Pricing 3, Onboarding 6, Workflow 1, UAM 3 endpoints) still have catalog operations that do not match their HTTP methods; fixing them changes enforcement for the customer and driver apps and needs its own staged rollout (`docs/PRIVILEGE_CATALOG_AUDIT.md`).
- Credentials committed earlier (Mongo password, Razorpay test key) still need rotating.
