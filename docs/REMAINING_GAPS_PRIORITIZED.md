# Remaining gaps to replace Aditya Railcab, by priority

Last updated: 2026-10-07 (after the web batch: privileges 689-696, Train migrations V4/V5, Ride migration V5). Source: `docs/RIDER_VS_ADITYA_GAP_ANALYSIS.md` (gap IDs such as PAY-07 refer to it) plus the work done and deferred in the build sessions since. IDs like G11 refer to `docs/ADMIN_SCREENS_SPEC.md` section 3.

**Status basis.** Everything marked "built" was verified by local unit and integration tests only. Nothing has been run against live services, a real PostgreSQL or MongoDB, Redis, IRCTC or Razorpay, or deployed. Treat "built" as "built and tested locally".

**Effort key:** S = days, M = 1 to 2 weeks, L = several weeks (one engineer).

---

## How to read the priorities

| Priority | Meaning |
|---|---|
| **P0** | Blocks go-live or risks money or data loss. Do before any real traffic moves over. |
| **P1** | Blocks replacing a whole Aditya capability (a product that exists today would be missing). |
| **P2** | Parity and operations: needed for day-to-day running, but the business can start without it. |
| **P3** | Later, optional, or needs a business decision before it can be scoped. |

---

## P0 — before any real traffic

| # | Gap | Status now | Effort | Notes / depends on |
|---|---|---|---|---|
| P0-1 | **Run everything against real infrastructure.** Real PostgreSQL and MongoDB migrations, Redis, Eureka, Vault, a live Workflow service, IRCTC sandbox, Razorpay test mode. Includes the audit service, config service, train service and the new migrations (Payment V9/V10, NMS V4, Train V3). | Not done | M | Local tests use H2 and embedded Mongo. Migration SQL for the new tables has not run on real PostgreSQL. |
| P0-2 | **Money stored as `double`** in older services (about 57 files originally) (MON-01). Move to `BigDecimal` with explicit scale and rounding. **Payment is done** apart from its two edges: the amounts it sends to and reads from Rider_RideService, and amounts reported by payment gateways (converted exactly at the edge). Converted: wallet ledger, payments, refunds, driver earnings, payouts, safety deposits, incentives, split fare and the admin summary, with Payment migrations V11, V12 and V13 (`NUMERIC`). | Payment, Ride, Pricing, DriverEarnings and Customer done; AdminAPI open | M | **Done (2026-10-08):** Ride (Flyway V6), Pricing (V4), DriverEarnings (V2) and Customer (V5) now use `BigDecimal` / `NUMERIC`, rounded HALF_UP to 2 decimals (4 for per-unit rates and promo values); JSON stays a plain number so callers are unchanged. **Still `double`:** AdminAPI (analytics and finance read raw Mongo documents and hard-code a 15% commission, so do it after the P0-8 commission decision) and BookingsAPI (slated for deletion, not worth converting). **Mobile apps: no change needed.** They only display server-computed amounts (`toStringAsFixed`); the one client-side calculation is a per-km display figure. V4, V5, V6 and V11-V13 have only run against the H2 test schema, not a real PostgreSQL; run them on a copy first. |
| P0-3 | **Grant the new privileges to roles and roll out the privilege catalogue.** 688 entries exist. 67 endpoints have an operation that does not match the HTTP method (see `docs/PRIVILEGE_CATALOG_AUDIT.md`), so some are unprotected or wrongly protected. Stage the rollout: grant first, then enforce. New privileges (config 647-672, audit 673-679, NMS attempts 680-681, train admin 682-688, web batch 689-697) are not assigned to any role yet. The catalogue exists in two copies (`Rider_ApiGateway` and `Rider_UAM` `privilege.json`) that must stay identical; 689-697 were synced on 2026-10-07. | Not done | M | Until granted, only super admins can use the new screens. |
| P0-4 | **Rotate committed credentials.** The Mongo password and Razorpay test secret were committed in `Rider_AdminAPI`, `Rider_ApiGateway` and `Rider_BookingsAPI` dev properties. | Code done, rotation not done | S | Source now reads `ADMIN_MONGO_URI`, `BOOKINGS_MONGO_URI`, `MONGO_URI`, `RAZORPAY_KEY_ID` and `RAZORPAY_KEY_SECRET` (no secret defaults; local dev needs them set). The old values are still in git history, so the password and key must be rotated. Left for a separate pass: Razorpay key id (public) in the apps and compose files, `Rider_BookingsAPI/application.properties`. |
| P0-5 | **Close the public identity holes.** `POST /api/v1/customers` now requires the caller to be the profile owner (backend provisioning uses the service-token endpoint). The onboarding `POST /submissions` ignores a `userId` in the body. | Built | S | Other onboarding endpoints address a submission by its random id, which acts as the applicant's only handle; re-check that design if applicants ever get sessions. |
| P0-6 | **Role-name checks.** Payment's owner bypass (ADMIN, SUPER_ADMIN) and Workflow's SUPER_ADMIN checks now use the gateway's `X-User-Elevated` header, set when a caller's role holds privilege 697 `PLATFORM_ELEVATED_ACCESS`. Services honour it only with a matching `X-Gateway-Token`. | Built, needs rollout | S | **Before deploy:** set `GATEWAY_FORWARD_KEY` on Payment and Workflow (same value as the gateway), and grant 697 to every admin role that must act on other users' payments or workflow tasks; SUPER_ADMIN gets it automatically from UAM's catalogue sync. Until then admins other than SUPER_ADMIN lose that access. Left: `Rider_BookingsAPI` `hasRole` (goes with its deletion), the backend `SERVICE` identity (a service token, not a role), and NMS role filters used to pick broadcast audiences. |
| P0-7 | **Decide and build staff MFA policy (PLT-03) and new-user sign-up by OTP (PLT-02).** UAM phone OTP cannot sign up new users. If BookingsAPI handled registration, deleting it removes sign-up. | Decision needed | M | See `RIDER_VS_ADITYA_GAP_ANALYSIS.md` section 5 before deleting BookingsAPI. |
| P0-8 | **Fix the commission conflict.** Platform commission is 20%, 10% and 15% in different places. Pick one value and seed it in the config service. | Decision needed | S | Currently not seeded, on purpose. |
| P0-9 | **Verify Jenkins end to end** for all services and AdminWeb: UAM, Train and Config Jenkinsfile edits (in the `digital-apps` repo) need to be committed and pushed, then every job rebuilt. | In progress | S | Jenkinsfile edits made locally, not pushed. |

---

## P1 — whole capabilities still missing

| # | Gap | Status now | Effort | Notes / depends on |
|---|---|---|---|---|
| P1-1 | **Customer app has no train booking** (APP-01): search, availability, PNR, webview booking, cancel and TDR, ticket PDF, IRCTC account linking, saved passengers. | Not started | L | The train backend and admin screens exist. This is the missing product front end. |
| P1-2 | **Config client library so services read live config.** Seeded values change nothing until each service reads them. Migrate the first settings (wave 1) and retire AdminAPI's old settings stub. | Library built; all LOW-risk wave-1 settings wired in 7 services (2026-10-08) | M | The config client (`realboom-config-client`, 17 tests) is the shared library; it is a module inside the `Rider_ResilientClient` build (`Rider_ResilientClient/config-client`), so services and Jenkins jobs need only the one `includeBuild('../Rider_ResilientClient')` they already have; `Rider_DispatchService` reads its 7 wave-1 tunables through `DispatchSettings`, **off by default** (`CONFIG_LIVE_ENABLED=false`) so behaviour is unchanged until switched on. Before switching on, make the Config values match what the deployment runs: Config seeds catalogue defaults at first start and would silently replace a property overridden by environment. Not yet run against a real Config service. `Rider_RideService` does the same through `RideSettings` for its 9 settings (no-driver timeout, driver-arriving cancellation fee, start-OTP limits, scheduled-ride and SOS settings), also off by default (`CONFIG_LIVE_ENABLED`); the fee and OTP limits are HIGH risk in Config, so changes to them need maker-checker approval there. Also wired, same pattern and same off-by-default switch: Location (heartbeat-stale, surge radius, max plausible speed), Pricing (fare-quote TTL, now read per issue instead of once at startup), Workflow (default notification channels), Onboarding (notification channels) and Train (search rate limit per minute, applied to the very next request). **Before enabling live config in a service, set `RIDER_INTERNAL_SERVICE_TOKEN` there**: Workflow and Train had no internal service token, so each got an empty-default property and fail at startup if live is on without it; the token must equal the one Config's internal chain accepts. **Still to do, all HIGH risk (need a rollout decision, since they move money or lock people out):** train fees, refund-auto, reconciliation and IRCTC OTP limits (rider-train), UAM OTP and login lockout (rider-uam), payment gateway, fare verification and settlement delay (rider-payment), pricing night window, driver-earnings incentives JSON, `dispatch.searchRadiiKm` (JSON, still a constant in code), `consumerReadiness` in the catalogue, retiring AdminAPI's settings stub. Also needs the Mongo adapters for the config service (P2-12). |
| P1-3 | **Driver payout state machine, cash-owed ledger, QR payments, Razorpay settlement reconciliation** (PAY-07 to PAY-11, G17). Existing payouts create empty batches. | Not started | L | Regulatory question: is the driver wallet a stored-value balance? Decide before building. |
| P1-4 | **Driver app gaps** (APP-02): UPI QR payment sheet, complaints, tickets, delete-account, emergency-contact screen. | Not started | M | QR depends on P1-3. |
| P1-5 | **Customer data operations in AdminWeb** (G11, G13, G14, G18): customer admin, driver complaints, ratings moderation, coupons. SOS handling (G12) is built: search, acknowledge and resolve, plus the SOS screen. | G12 built, rest not started | L | SOS list shows ids only (no names or phones yet). Each remaining item needs new backend endpoints first. Promo logic is duplicated across Pricing and Customer (PRM-01/02). |
| P1-6 | **Trusted-contact SOS alerts** (SAF-01). Alerts are not sent because the Customer service has no internal emergency-contact endpoint. NMS templates for SOS are missing. | Partly done | S | Needs the endpoint and the templates. |
| P1-7 | **GST invoices and credit notes** (TAX-01/02). | Not started | M | Needs a tax decision: who is the supplier of record for agent fees, commission and payment-fee pass-through. |
| P1-8 | **Field-level encryption of personal data, and consent, erasure and export** (PLT-08/09). | Not started | M to L | Put consent and privacy inside UAM. |
| P1-9 | **Test coverage on money and dispatch paths** (ENG-06). Older services have very thin tests. | Partly done | L | The services built this project have good local coverage. Older ones do not. |

---

## P2 — parity and operations

| # | Gap | Status now | Effort | Notes |
|---|---|---|---|---|
| P2-1 | **UAM and Dispatch didn't send an origin to NMS**, so those messages showed no source in the communication log. | Built (2026-10-08) | S | UAM sends `sourceService` and `eventCode`; Dispatch also sends `entityType` RIDE and the ride id. Rider_RideService still sends no origin. |
| P2-2 | **Digimile SMS delivery receipts won't work as built.** The callback needs a header Digimile cannot send; parameter names were guessed. | Open | S | Needs something in front of NMS to add the secret, or a provider-specific scheme. |
| P2-3 | **Train backend gaps.** Built: TDR filings list (G3), Vikalp opt-in list (G8), alerts feed (G9). Still open: async report jobs (G10). | G10 not started | M | Vikalp reads opt-ins from each booking's stored response; a booking leaves the list if cancelled after opting. |
| P2-4 | **Commission edit reason.** The update request now takes `reason` and stores it as `last_change_reason`. | Built | S | Train migration V4. |
| P2-5 | **Live fleet map** (G15). Ride CSV export and the cancellation-fee override (G16) are built. | Map not started | M | Map library choice needed. The rides screen still has no date filters. |
| P2-6 | **Localisation in both mobile apps** (APP-03), plus deep links, device integrity and certificate pinning (APP-04), a driver-app version check (APP-05) and a customer-app SOS screen (APP-06). | Not started | M | The app-version endpoint exists in the config service. |
| P2-7 | **Remaining resilience wrapping:** AdminAPI's UAM, DMS, Workflow and Eureka clients. Streaming/async request paths (calls still block on virtual threads). | Partly done | S to M | All other service-to-service calls use the shared client. |
| P2-8 | **Observability uniformity:** metrics and tracing absent in Onboarding, Workflow and AdminAPI, structured logs, alerts (ENG-03/04/05). | Not started | M | |
| P2-9 | **Infrastructure as code:** Kubernetes manifests for most services and Terraform (ENG-02). | Not started | L | |
| P2-10 | **Time handling uses `LocalDateTime` without a zone** in the cab services (ENG-08), and missing uniqueness constraints on some business pairs (ENG-09). | Not started | M | |
| P2-11 | **Workflow engine decision** (Camunda vs Flowable, licensing) and abstraction layer. | Decision needed | M | Flowable is the working default today. |
| P2-12 | **Config service Mongo adapters.** It runs on PostgreSQL only; the default profile is `dev,postgres`. | Not started | M | Other services are dual persistence. |
| P2-13 | **Mobile CI and real tests** (APP-07), plus web tests beyond one default spec per app (ENG-10). | Not started | M | |

---

## P3 — later or needs a decision

| # | Gap | Notes |
|---|---|---|
| P3-1 | Public marketing website and CMS, public ride-tracking share page (WEB-01) | Check whether Aditya's website and public tracking are actually used. |
| P3-2 | Franchise module (PAY-12), corporate billing, masked calls (CAB-12) | Check usage before building. |
| P3-3 | Native-speaker review of all AI-written translations (about 7 languages across the new screens and the older ones) | Needed before production; not a build task. |
| P3-4 | Driver app reviews screen and rider rating (APP-08) | Low severity. |
| P3-5 | Component tests for the larger drawers and dialogs | Small polish. The sidebar "pending requests" badge for maker-checker was built on 2026-10-09 (Rider_Web `PendingReviewsService`). |
| P3-6 | Doc gaps (ENG-11), including the missing `docs/design/` folder the config references | Small. |

---

## Cross-cutting risks to keep in mind

1. **Token compatibility.** The standalone AdminWeb login is almost certainly dead (AdminAPI no longer issues tokens, and the gateway has no route for it). The new screens work with UAM tokens only. Either point the standalone login at UAM or support AdminWeb only through the Rider_Web federation. The gateway and every service must share one `JWT_SECRET`.
2. **Rider_Web sidebar visibility.** The host's permission map now hides entries from roles it doesn't recognise. If UAM admin roles are not named SUPER_ADMIN and similar, new menu items may disappear.
3. **Existing admin screens need re-checking.** The existing `/admin/settings` menu item is now hidden from every role except SUPER_ADMIN.
4. **UI consistency work in progress.** The new AdminWeb screens (audit logs, train, config, change requests) are being restyled to match the existing AdminWeb and Rider_Web look. Visual verification in a browser, in light and dark themes and Arabic, has not been done.
5. **Build and deploy.** Services that depend on `Rider_ResilientClient` (most of them) need the jar built on the host before `docker build`. UAM, Train, Config, NMS, AdminAPI and others now follow this. Every new service must too.
6. **Before deleting `Rider_BookingsAPI`:** run the checks in section 5 of the gap analysis (sockets, cash payment, sign-up, device tokens, trusted-contact alerts).
7. **GitNexus impact analysis could not run** (index build failed), so blast radius checks relied on caller searches and tests.

---

## Suggested order of work

1. P0-1 to P0-9 (go-live safety): real infrastructure, money types, privilege rollout, credentials, identity holes.
2. P1-2 (config client) and P1-1 (customer-app train module), then P1-3 and P1-4 (payouts, QR and the driver app).
3. P1-5 to P1-8 (customer data operations, SOS, GST, privacy) as the business decisions land.
4. P2 items in parallel with the above, starting with P2-1 and P2-2 (small fixes).
5. P3 as capacity allows.
