# Rider_FranchiseService

Franchises, moved out of Rider_UAM (contract: `docs/FRANCHISE_SERVICE_EXTRACTION.md`, model: `docs/FRANCHISE_MODEL_SPEC.md`).

Port `9124` (`FRANCHISE_PORT`), package `com.railcab.franchise`, Eureka name `RealBoom-FranchiseService`, API prefix `/api/v1/franchise`,
PostgreSQL only (Flyway `V1`-`V21` and later, plain JDBC; the folder `src/main/resources/db/migration` is the list). Java 21, Spring Boot 4.1.0, composite build `../Rider_ResilientClient`.

## What it owns

* franchises (`franchise`, id = the old `org_unit.id`), their applications with fee and agent places (`franchise_application`),
  the agents placed in them (`franchise_member`; no ladder, position or assignment any more), franchise plans (`franchise_plan`)
  (the old `franchise_agent_role` table is no longer used and kept only so no data is lost);
* the **locations reference** (`location`): the shared, platform-wide places (state, district, city, municipality, town, ward, mandal, village in
  three levels) that franchise plans are set for, with a CSV import. It has **no organization column** on purpose (see "Locations and
  plans by place"); the plans that point at places stay per organization;
* the **demand alert**: an hourly job (`franchise.demand-alert.enabled`, off by default) that tells an organization when a place no
  franchise covers has collected its threshold of votes for an application (`demand_alert_sent`, V17, one report per place and
  application per repeat period, claimed in the database so several instances never report twice). Threshold (default 25),
  window (30 days), repeat period (30 days) and recipients (default: the organization's support email) are per organization in
  Rider_ConfigService (`franchise.demandAlert.*`), read once `franchise.config.live.enabled` is on;
* the **organization set-up checklist** (`GET /setup-checklist`, privilege `FRANCHISE_SETUP_CHECKLIST_READ`): the operating model
  and subscribed applications from UAM, and per application whether a commission plan is in force and, for FRANCHISE and HYBRID
  organizations, whether a package template and a franchise plan exist; reads only, nothing is created;
* the owner / agent welcome mail and the "more agents" request mail, sent through NMS with a full origin (source service, event
  code, triggering user, franchise id, correlation id);
* the **money rules as admin-editable data** (shadow mode, nothing is paid): the fee schedule (`franchise_fee_schedule`), commission
  plans with their lines (`commission_plan`, `commission_plan_line`), referral plans (`referral_plan`) and payout rules, i.e. the minimum payout
  and the payout fee (`payout_rule`). Every rule is effective-dated, versioned per scope, and applies to a scope with a fixed precedence:
  franchise > city + vertical > vertical > platform. Every value is FIXED or PERCENTAGE (basis points) with optional min / max caps and a GST
  treatment (INCLUSIVE / EXCLUSIVE / NOT_APPLICABLE) with its own rate. A rule in force is never rewritten (it can only be closed; a new rate is a
  new row), so a posted ledger entry keeps its `plan_id` + `plan_version` and a payout request its `rule_id` + `rule_version`;
* the **commission engine**: a pure calculator (`BigDecimal`, basis points and fixed lines, remainder party, referrer carved out of the
  remainder party, plan rounding mode, GST split, conditional cashback) and an append-only ledger with idempotency on
  `(tenant, event, party, party_ref)`, reversing entries, and the GST part booked separately under the `TAX` party. `CommissionLedgerUseCase`
  is what the internal ledger endpoint (`/internal/ledger/postings`, called by Ride and matrimony) books through. The service has no event
  consumer and never calls Payment; it does call Rider_WalletService (shares to wallets, the sale journal and its refunds, see below);
* **earnings to wallets** (on by default; `FRANCHISE_WALLET_ENABLED=false` turns it off): with `franchise.wallet.enabled=true`, booking an event through the internal ledger endpoint also credits the owner's, agent's and referrer's shares to their wallets in Rider_WalletService (`POST /api/v1/wallet/internal/franchise-commissions`, keyed by the event id); the platform's share and the tax stay in the app's revenue. The call is repeated on every posting and the wallet credits an event once, so a failed credit is finished by the caller's retry. Whether a share has reached a wallet is read from the wallet's journals, not kept here.
* **agent wallet allocation**: a franchise gets `franchise.agent-wallet.multiplier` (2 by default) times its fee for an application, shared equally (rounded down to the paisa) over that application's agent places. When a person becomes an agent their share is recorded with the membership (`agent_wallet_allocation`, an outbox) and a scheduled job credits it to their central wallet (`POST /api/v1/wallet/internal/franchise-agent-allocations`, key `FRANCHISE_AGENT:<memberId>`), retrying with back-off; one credit per membership. Nothing is sent while `franchise.wallet.enabled` is off; the shares wait.
* **Wallet is the only ledger of money (since 2026-11-10).** `ledger_entry` is an append-only *split log* (split history and
  reconciliation), never a balance. "My earnings" (`/ledger/mine/*`) reads the person's AGENT_EARNINGS and each owned franchise's
  FRANCHISE_EARNINGS (settled, pending twin, reserved, available, entries) from Wallet's internal read API
  `GET /api/v1/wallet/internal/earnings/{AGENT|FRANCHISE}/{ownerId}/balance|entries|payouts` (service token, `X-Tenant-Id`, GETs retried
  through `ResilientCaller`; Wallet down → 503, never an empty answer). Franchise decides which accounts the person may see.
* **payouts are a facade over Wallet**: `POST /payouts` checks that the caller owns the franchise (party OWNER → the franchise's earnings)
  or was placed in it (AGENT → their own agent earnings) and the payout rule's minimum, then forwards to Wallet's `/me/payouts` or
  `/me/franchises/{id}/payouts` with the caller's bearer token and `Idempotency-Key` (Wallet checks the settled balance and runs
  maker-checker). The rule's fee is not taken from a wallet payout; REFERRER / MEMBER_CASHBACK shares are wallet credits, not payouts.
  `/payouts/mine` lists Wallet's payouts. The older `payout_request` rows (shadow mode) can still be listed and decided by staff
  (`GET /payouts`, `PUT /payouts/{id}/decision`); approval records a status only (`PayoutDisburser` "not enabled");
* the **domain audit events** of every rule and payout change (before / after, redacted) through a database outbox to Rider_AuditService.

**Does not own:** logins, roles, tenants and memberships (Rider_UAM); balances and the real ledger of money (Rider_WalletService); gateway
traffic (Rider_PaymentService); notifications other than the two franchise mails (Rider_NMS); the audit trail itself (Rider_AuditService).

Logins, roles, memberships, subscriptions and grants stay in Rider_UAM; this service calls UAM's internal franchise-access API
(`/api/v1/uam/internal/franchise-access/**`, service token) through the domain port `UamAccess` and `ResilientCaller`
(`franchise.uam.base-url`). A UAM outage is a 503, never an empty answer. No transaction is held open across a UAM call: for an agent
the login is made first, the place is taken in a short transaction on the locked franchise row and confirmed afterwards, and a
failed step gives the place back.

**Attaching an application never subscribes and never grants.** Opening a franchise, adding an application and adding an agent only
*read* UAM (`GET /tenants/{tenant}/subscriptions/{application}`): when the organization is not already subscribed to the application
the answer is **409** `Subscribe <Organization> to <Application> first in Access management > Organizations`, and nothing is created.
The owner and agent logins and the fixed per-application roles are still made here, but nobody is given access to the application:
an administrator grants it deliberately (Access management > Applications > Application access, `POST /api/v1/uam/application-access`
for the role `FRANCHISE_OWNER_<APP>` / `FRANCHISE_AGENT_<APP>` or for a user; see `docs/FRANCHISE_SETUP_GUIDE.md` step 6).

## Endpoints (all answer `CommonResponseObject`)

Public, behind the gateway; privileges unchanged (only `apipath` / `service` slug of the 16 entries change):
`GET|POST /plans`, `GET /plans/resolve`, `GET|PUT|DELETE /plans/{planId}`, the `/locations` endpoints (below), `GET|POST /`, `GET /mine`, `POST /{id}/applications`, `GET|POST /package-templates`, `GET|PUT /package-templates/{id}`,
`PUT /{id}/applications/{code}`, `POST /{id}/applications/{code}/more-agents`, `GET|POST /{id}/agents`. (The agent-role link
endpoints `GET|POST /agent-roles`, `DELETE /agent-roles/{code}/{role}` and `GET /{id}/agent-roles` were removed, see "Roles".) Request and response shapes are those of the old
`/api/v1/uam/franchises` controller (`FranchiseView.unitId` is the franchise id, `AgentView.employeeId` is the member id).

Plan editing reads `GET /plans/{planId}` from the source service, including when opened from a table row. The response uses the
usual `CommonResponseObject` envelope, includes the current place path and `{code, value}` fee, and returns 404 for a missing plan
or one belonging to another organization. The editor never falls back to a stale browser-history or search row. The plan-list
pencil requires both `FRANCHISE_PLAN_READ` and `FRANCHISE_PLAN_UPDATE`. Deploy the matching FranchiseService, UAM and Gateway
privilege catalogs before Rider_Web; grant `FRANCHISE_PLAN_READ` to custom roles that edit plans (SUPER_ADMIN is synchronized by
the existing UAM bootstrap).

Internal (service token only, not in `privilege.json`, blocked at the gateway):
`GET /internal/by-code/{code}?tenantId=&applicationCode=` and `GET /internal/claims?tenantId=&userId=` (ids of the franchises the user
owns plus those they are an active agent of, sorted), and `GET /internal/operator?tenantId=&applicationCode=&locationId=`: the ACTIVE
franchise covering a sale's place for an application, i.e. holding the place or the nearest place above it (`covered` false, still
200, when none does or the place is unknown or switched off). Booking services of a FRANCHISE organization call it to fix a sale's
operator (docs/OPERATING_MODEL_DESIGN.md, section 4); called today by Rider_RideService.

The organization is the `tenantId` claim of the token only; every table has `tenant_id` and every query filters on it.

### Event type catalog (V23) and customer attribution (V24)

* **Event types** (`event_type`, docs/FRANCHISE_PLAN.md step 5): the kinds of business event an application posts (code, application,
  description, `location_based`, active). Rows with no `tenant_id` are shared (seeded: RIDE_COMPLETED, MATRIMONY_SUBSCRIPTION,
  MATRIMONY_CREDIT_PACK, MATRIMONY_OFFLINE_SALE, MATRIMONY_ONBOARDING_FEE, MATRIMONY_ACTIVATION, MARRIAGE_CONFIRMED,
  FOOD_ORDER_DELIVERED, PURCHASE_COMPLETED); an organization's own row adds a code or overrides a shared one for it alone.
  `GET /event-types` (`EVENT_TYPE_LIST`), `POST /event-types` (`EVENT_TYPE_CREATE`), `PUT /event-types/{code}` (`EVENT_TYPE_UPDATE`;
  changing a shared code creates the organization's override). A new EVENT_TYPE_VERTICAL commission plan must name an active code and
  a ledger posting a known one, otherwise **400 `UNKNOWN_EVENT_TYPE`**. Plans saved before the catalog keep working;
  `ops/event-type-catalog-report.sql` lists codes in use that the catalog lacks. Other features read it through
  `EventTypeCatalog` (`isLocationBased(applicationCode)` = any active location-based event of the application).
* **Customer attribution** (`customer_attribution`, step 6, decision D6): per organization, application and customer, the franchise,
  agent and referrer who brought the customer in. Internal only: `PUT /internal/attributions` and
  `GET /internal/attributions?application=&customer=`, organization in the required `X-Tenant-Id` header. A field once set is never
  moved (a repeat or a backfill only fills empty fields). A ledger posting that carries `customerUserId` and names no agent or
  referrer gets them from the attribution; the agent only when the attribution names the sale's franchise or none. Written by
  matrimonial-api (agent adds a customer, sign-up with a franchise or referral code); `scripts/franchise-ledger/backfill-attribution.mjs`
  copies the existing matrimony data once.

## Sale split (the one rule for who gets what)

`POST /internal/sales/splits` (service token) `{tenantId, franchiseId?, vertical, cityCode?, gross, occurredOn}`: the commission
plan in force for the sale (its franchise's, else the organization's city + vertical, vertical or platform plan) splits the gross;
the answer has every party's share, the GST part, `platformFee` and `providerShare`, and the plan id, version and level. It
books nothing; 404 when no plan is in force. Party `PROVIDER` is the one who delivered the sale (driver, restaurant, seller):
a company-run plan is a PLATFORM line with PROVIDER as remainder. Called by Rider_RideService's wallet settlement.

## Company-run sales in the ledger (V12)

`POST /internal/ledger/postings` books a sale with no `franchiseId` as company-run: entries have no franchise and
`operator_type = ORGANIZATION` (a franchise sale is `FRANCHISE`, enforced by a check constraint). It is shared by the
organization's city + vertical, vertical or platform plan; a plan that would give OWNER or AGENT a share is refused (400) for it,
and nothing is credited to wallets (`wallet: ORGANIZATION_SALE`). `providerUserId` names who the PROVIDER share is booked to.
Rider_RideService books every finished ride (company-run and franchise) under `ride-completed:<rideId>` when
`RIDE_SALES_LEDGER_ENABLED` is on.

A posting with no `agentUserId` whose plan has an AGENT line is not refused (for a franchise sale): the AGENT share is booked
under the role name `AGENT` (no person) and, with the sale journal on, credited in Wallet to `SYS_UNASSIGNED_SHARES`. matrimonial-api
never names an agent on its sales (owner decision 2026-11-09); give matrimony franchise plans no AGENT line to send that share to
the plan's remainder party.

## Paid sales and the sales journal

A posting that carries `payment` (`WALLET`, `GATEWAY`, `CASH`, `OFFLINE`) is booked as one Wallet SALE journal with every
party's share when `franchise.sales-journal.enabled` (`FRANCHISE_SALES_JOURNAL_ENABLED`) is on, which is the default and is set
in every FranchiseService Jenkinsfile; the answer's `wallet` is then `SALE_BOOKED` (or `SALE_REVERSED` for a reversed event).
With the switch off such a posting is refused with `wallet: SALES_JOURNAL_DISABLED` and nothing is stored or credited, so Ride
and matrimony keep the sale unpaid and retry; they treat only `SALE_BOOKED` as paid. Postings without `payment` are unchanged.
The mode is logged at startup (`SaleJournalModeReporter`). Repair of older wallet rides: `docs/runbooks/WALLET_RIDES_REPOST.md`.

**Sale request v2 (plan step 7).** Shares are sent as `partyType` + `partyId` (`SaleShares`): OWNER → `FRANCHISE` + the
franchise id (Wallet's `FRANCHISE_EARNINGS`; an OWNER share of a company-run sale stays `USER`), AGENT → `AGENT` + the agent's user
id (`AGENT_EARNINGS`), REFERRER and MEMBER_CASHBACK → `USER`, PROVIDER → `PROVIDER` (`DRIVER_EARNINGS`, unchanged), PLATFORM / TAX /
CUSTOMER_POOL → their system type with no id. A share with no one known (e.g. an unattributed agent) is sent without `partyId` and
Wallet books it unassigned, as before. The request also carries `eventType` (= the posting's event type). Refunds use the same shape.

**Wallet outage: the sale outbox (V25, plan step 11).** When Wallet cannot be reached (`DownstreamUnavailableException`: timeout,
connection error, 5xx, open breaker) the ledger entries are kept, the sale is stored in `sale_posting_outbox` (one row per
organization and event id) and the answer's `wallet` is **`SALE_QUEUED`**: *not booked yet*. Callers must keep the sale unpaid and
repeat the same posting; Ride (`SaleLedgerClient`), matrimony (`FranchiseLedgerClient.requireBooked`) and Royal Food
(`FranchiseLedgerHttpClient`) already treat everything except `SALE_BOOKED` as not booked and retry, so no change was needed
there (Food parks a sale after its configured attempts; a parked food sale is still booked by the relay and its retry then
answers `SALE_BOOKED`). Meanwhile `SaleOutboxRelayJob` (every `franchise.sale-outbox.interval-ms`, default 10 s) claims due rows
under a database lease (`for update skip locked`, safe on several instances), rebuilds the sale from the ledger and books it; the
wait between attempts doubles from 30 s up to `franchise.sale-outbox.max-backoff-minutes` (default 30). Wallet is idempotent on
`Idempotency-Key: sale:<eventId>`, so a sale sent by both the relay and the caller's retry is booked once, and the retry is then
answered `SALE_BOOKED`. A refusal for good (`INSUFFICIENT_BALANCE`, `ACCOUNT_FROZEN`) reverses the ledger event and closes the row
as `REFUSED` (the caller's retry answers `SALE_REVERSED`); an event reversed meanwhile is closed as `REVERSED`. A queued WALLET
sale debits the payer when the relay books it, even if the caller has not retried yet: the caller's retry is what marks it paid.

## Refunds of posted sales

`POST /internal/ledger/reversals` (service token, blocked at the gateway, not in the privilege catalogue)
`{tenantId, eventId, refundEventId, vertical, amount: {code, value}}` gives back part or all of a posted sale after a refund.
`RefundSplit` shares the amount over the sale's original entries in proportion (every party and the TAX entry alike, rounding
settled so the parts add up to the amount to the paisa, never more than an entry or the sale has left after earlier refunds or a
whole reversal) and stores them under `refundEventId`, negative, each with `reverses_entry_id` set (no migration: the column and
its index exist since V1). Repeating the same `refundEventId` stores nothing new (`duplicate: true`). With
`FRANCHISE_SALES_JOURNAL_ENABLED` the same parts are given back in Wallet as one `SALE_REFUND` journal (`POST
/api/v1/wallet/internal/sales/refunds`, key `sale-refund:<refundEventId>`, `wallet: SALE_REFUNDED`); off, the refund stays in the
ledger only (`LEDGER_ONLY`). 404 when the sale has no entries, 400 for another currency or more than is left, 409 `SALE_REFUSED`
when a person already spent their share (the ledger keeps the refund; repeat the call later). Called by matrimonial-api
(`MATRIMONY:SALE_REVERSAL:<refundId>`); this service calls Wallet only, never back.

## Driver subscriptions (V32, docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md D5-D8, D11)

**Owns:** the subscription plans (`driver_subscription_plan`: per organization, optionally per franchise, DAILY/WEEKLY/MONTHLY, price,
cashback % default 50), each driver's subscription (`driver_subscription`, one per driver per organization) and its charges
(`driver_subscription_charge`, one per period, with the cashback due the next Asia/Kolkata day). **Does not own:** money (Wallet),
the driver's profile or online state (Dispatch). Plans are managed by **organization admins only** (an organization-wide plan or a
plan for one of its franchises); franchise owners do not manage plans in this release.

- A driver sees one plan per period: their franchise's (from their ACTIVE `franchise_member` row of type `DRIVER`) where it has one,
  else the organization's. Subscribing without a subscription that covers now charges the first period at once; with one, the new
  plan starts at the next renewal.
- A charge posts event `DRIVER_SUBSCRIPTION` (vertical `BESTRIDE_RIDER_APP`, event id `driver-subscription:<subscriptionId>:<periodStart>`)
  to the commission ledger, shared OWNER + PLATFORM by the franchise's plan for that event (OWNER = the franchise's owner); a
  company-run driver, or a franchise with no plan for the event, gives it all to the PLATFORM (plan id `driver-subscription-platform`).
  It is then booked in Wallet as one sale with source `EARNINGS` and the driver as payer (earnings first, the rest becomes dues).
  Before charging, Wallet's `GET /internal/drivers/{id}/earnings` gives the driver's balance: a charge that would take the dues over
  the organization's limit (`franchise.driver-subscription.dues-limit`, ₹300, per organization `dues-limit-by-tenant.<id>`) is not
  taken and the subscription becomes `BLOCKED_DUES` (tried again every `blocked-retry` until the dues allow it).
- The job (`franchise.driver-subscription.interval-ms`, 5 minutes) renews auto-renewing subscriptions whose period ended, credits the
  cashback due (`POST /api/v1/wallet/internal/drivers/promotion-credits`, key `promotion-credit:<cashback event id>`, journal
  `PROMOTION_CREDIT`, reference `DRIVER_SUBSCRIPTION_CASHBACK`, event id `driver-subscription-cashback:<subscriptionId>:<periodStart>`),
  and sends `DRIVER_SUBSCRIPTION_REMINDER` through NMS (in-app and push, with its origin) the day before a weekly or monthly period
  ends. Each step claims rows under a lease (`for update skip locked`), so it is safe on several instances; a charge is unique per
  subscription and period, and every Wallet call is idempotent on the event id.
- Endpoints: admins `GET|POST /driver-subscription-plans`, `PUT /driver-subscription-plans/{planId}`, `GET /driver-subscriptions`,
  `GET /driver-subscriptions/{id}/charges` (privileges 1266-1270); drivers (signed in only, not in the catalogue)
  `GET|POST /drivers/me/subscription`, `GET /drivers/me/subscription/plans`, `PUT /drivers/me/subscription/auto-renew`,
  `GET /drivers/me/subscription/history`; Dispatch `GET /internal/drivers/{userId}/subscription-status?tenantId=`
  (`{required, active, validUntil, blockedReason}`).
- **Calls:** Wallet (balance, sale, cashback) and NMS. **Called by:** Dispatch (status before a driver goes online). Franchise never
  calls Dispatch, so there is no cycle.

## Demand votes (V11)

People ask for service in a place no franchise serves yet; the organization plans franchises from the counts
(docs/OPERATING_MODEL_DESIGN.md, section 5). Table `location_demand_vote`, one vote per person, place and application.

| Method | Path | Privilege (id) | What |
|---|---|---|---|
| POST | `/demand-votes` | FRANCHISE_DEMAND_VOTE_CREATE (1157) | `{applicationCode, locationId, intent}` (CUSTOMER, PROVIDER, PARTNER) for the signed-in person: 201 new, 200 already asked; 404 unknown or switched-off place; 400 application the organization does not use |
| GET | `/demand-votes/summary` | FRANCHISE_DEMAND_SUMMARY_LIST (1158) | `applicationCode`, optional `parentId`, `from`, `to`, `page`, `size`: the places directly under the parent (top places without one) with their own and their sub-places' votes by intent and the franchise covering them; most votes first. Counts only, never who voted |

A deleted account is detached from its votes through `POST /internal/demand-votes/erasures {userId}` (service token, called
by Rider_CustomerService before it deletes): each vote keeps counting under an anonymous `erased:` id, in every organization.

The vote privilege is self-service: grant it to the customer (and driver) roles. The customer app sends it from the
`RIDE_AREA_NOT_SERVED` refusal. Votes are accepted whatever the organization's operating model.

## Package templates and the money rules of a franchise (V5)

* **Package templates** (`franchise_package_template` + `franchise_package_template_line`, per organization, name unique ignoring case) are
  reusable starting terms of a franchise for one application (the vertical): agent places, fee (fixed or percentage, GST), commission
  lines, referral rate. CRUD under `/api/v1/franchise/package-templates` (privileges `FRANCHISE_PACKAGE_TEMPLATE_LIST/_READ/_CREATE/_UPDATE`);
  switching one on or off is `PUT` with `active`. The lines are validated by building the commission plan they would become
  (`CommissionPlanFactory`, the same code the commission-plan endpoint uses), so the sum rule is never duplicated. Audit:
  `FRANCHISE_PACKAGE_TEMPLATE_CREATED/UPDATED/ACTIVATED/DEACTIVATED` with before / after. Optimistic locking on `version`.
* **Opening / adding an application** may carry, per application, a `templateId`, an explicit `commission` block (lines) and a `referral`
  block. Precedence, part by part: explicit > template > none (none: the platform / vertical plan applies). The final values become the
  franchise's own **FRANCHISE-scope** commission plan and referral plan (vertical = the application), version 1 of that scope, effective from the day
  the franchise takes the application, created **in the same transaction** as the franchise row (`FranchisePackageApplier`); every
  value is validated first, so a refusal creates nothing (no franchise, no owner login, no plan). Missing `agentLimit`, `fee` or
  `currency` come from the template (a percentage template fee needs the amount in the request).
* **Who may set commission:** the gateway only checks `FRANCHISE_CREATE` / `FRANCHISE_APPLICATION_CREATE`. When a commission plan will be created
  (explicit lines, or a template that has lines) the service also requires the caller to hold `COMMISSION_PLAN_CREATE`, and for a referral plan
  `REFERRAL_PLAN_CREATE`; it asks UAM (`GET /tenants/{tenant}/users/{user}/privileges/{privilege}`, service token) which answers from the roles
  of the caller's organization (privileges only, no role names). Missing: **403** with the privilege named, nothing created.
* Examples to load into a test environment only: `ops/example-package-templates.sql` (four presets labelled EXAMPLE, to be confirmed by the owner).
  A fresh environment has no template.

## Locations and plans by place (V4)

Contract with every field, error text, the import format and the screens: `docs/FRANCHISE_CORE_API.md`, part 2 (sections 14-22).

* **Locations** are shared reference data (decision: platform-wide, no `tenant_id`). Any signed-in caller with the read privileges sees the same
  places; only holders of the manage privileges change them, and by default only SUPER_ADMIN holds them. They contain no organization data, and the
  one place a plan shows through (refusing to deactivate a place some plan uses) answers with a fixed text that names nobody. Tenant isolation of
  **plans** is unchanged: every plan query filters on the token's organization (`JdbcFranchisePlanStoreTest`, `PlanLocationsOnPostgresTest`).
* **Types and levels** (closed enum `LocationType`): REGION = STATE, DISTRICT; URBAN = CITY, MUNICIPALITY, TOWN; LOCAL = WARD, MANDAL, VILLAGE. Each
  type lists the parent types it accepts (state > district > city/municipality/town > ward; district > mandal > village), parents sit in the same
  country, a parent has a strictly lower rank than its child so a chain cannot loop. A place is unique by (country, type, code).
* **Plans** have a `scope`: `GENERAL`, `COUNTRY`, `PLACE` (one own plan per place per application per organization, 409 on a duplicate) or
  `TYPE_DEFAULT` (all places of one type under a state or district, or in a country; one per application, type and parent). **Resolution** for a
  place walks: own plan > type default (nearest parent, then country) > nearest parent's own plan > country plan > general plan
  (`GET /plans/resolve`, pure `PlanResolver`). The old area fields (`countryCode`, `stateCode`, `city`, `districtCode`) still work for one release
  and are filled on every answer.
* **Deactivation:** a place used by any plan cannot be deactivated (409); a deactivated place hides everything below it from pickers
  (`usable`), cannot get a plan and cannot be resolved.
* **Allocating a place to a franchise (V7):** each application of a franchise may carry the place it covers (`franchise_application.location_id`,
  nullable; older franchises keep none). It is given in the application terms when a franchise is opened (`locationId` of the application),
  when an application is added, and in `PUT /{id}/applications/{code}` (set or move). The place must exist and be usable. **Only one ACTIVE
  franchise of an organization may cover a place for an application** (409 naming the holder's code otherwise); a CLOSED or SUSPENDED franchise
  releases it, and another organization, or another application, may use the same place. The check runs in the saving transaction under a row
  lock on the place and every place above it (`FranchiseStore.overlappingHolderForUpdate`), so two parallel claims cannot both win, and a refused
  opening creates nothing. **Overlap is refused in both directions:** a claim is refused when another ACTIVE franchise of the organization holds
  the same place for the application, a place that contains it (a district inside a claimed state) or a place inside it (a state when one of
  its districts is claimed); the 409 says which (`FranchiseService.requirePlaceFree`). A franchise is closed or suspended with
  `PUT /{id}/status` (FRANCHISE_STATUS_UPDATE), which releases its places at once.
* **Import:** `POST /locations/imports` (CSV text or JSON rows, max 5000 rows / 2 MB, dry run, per-row errors, all-or-nothing in one transaction,
  upsert by (country, type, code), safe to repeat). `ops/seed-locations-from-geo.mjs` turns Rider_Web's `assets/geo` into import files and
  `ops/sample-locations-urban.csv` is a tiny labelled sample.
* **Migration V4** (non-destructive, existing rows keep working): creates `location`, adds `plan_scope`, `location_id`, `scope_type`,
  `scope_location_id` to `franchise_plan`, turns the states, districts (code `<state>-<district code>`) and typed cities (code = name in capitals
  + `-` + state) named by the existing plans into places, links every plan (blank country = `GENERAL`, country only = `COUNTRY`, otherwise `PLACE`),
  keeps every old column, and replaces the old unique key by three partial unique indexes. Its data part is idempotent (`on conflict do nothing`).
  `ops/migrate-from-uam.sql` creates the places and sets the scope for plans copied from UAM in the same way.
* **Audit:** `LOCATION_CREATED/UPDATED/ACTIVATED/DEACTIVATED/IMPORTED` and `FRANCHISE_PLAN_CREATED/UPDATED/DELETED` with before / after through the
  central-audit outbox.

| Method | Path | Privilege (id) | What |
|---|---|---|---|
| GET | `/locations` | LOCATION_LIST (1100) | search places: country, type, level, parent, active, usable, q; paged |
| GET | `/locations/{id}` | LOCATION_READ (1101) | one place |
| GET | `/locations/{id}/children` | LOCATION_CHILDREN_LIST (1102) | the places under a place (cascading pickers) |
| POST | `/locations` | LOCATION_CREATE (1103) | add a place |
| PUT | `/locations/{id}` | LOCATION_UPDATE (1104) | name, code, parent, order (version required) |
| PUT | `/locations/{id}/status` | LOCATION_STATUS_UPDATE (1105) | activate / deactivate |
| POST | `/locations/imports` | LOCATION_IMPORT_CREATE (1106) | CSV / rows import with dry run |
| GET | `/plans/resolve` | FRANCHISE_PLAN_RESOLVE_READ (1107) | the plan that applies to a place and the rule that matched |
| GET | `/plans` | FRANCHISE_PLAN_LIST (1060) | unchanged without parameters; `page`, `size` and filters (application, scope, locationType, level, stateId, districtId, q) page it |

## Franchise core API (money rules, ledger, payouts)

Full contract with field names, enumerations, errors and screen / permission keys: `docs/FRANCHISE_CORE_API.md`. All answer `CommonResponseObject`;
POST / PUT bodies are `{ "requestObject": { ... } }`; lists are paged (`page` from 0, `size` default 20, capped at 100). The organization and the person
come from the token only.

| Method | Path | Privilege | What |
|---|---|---|---|
| GET / POST | `/fee-schedules` | FRANCHISE_FEE_SCHEDULE_LIST / _CREATE | list, add a fee row for a scope and period |
| PUT | `/fee-schedules/{id}` | FRANCHISE_FEE_SCHEDULE_UPDATE | edit a row that has not started, or close one in force |
| GET / POST | `/commission-plans` | COMMISSION_PLAN_LIST / _CREATE | list, add a plan (next version of its scope) |
| GET / PUT | `/commission-plans/{id}` | COMMISSION_PLAN_READ / _UPDATE | read; edit not started / close in force |
| GET / POST | `/referral-plans` | REFERRAL_PLAN_LIST / _CREATE | list, add |
| PUT | `/referral-plans/{id}` | REFERRAL_PLAN_UPDATE | edit not started / close in force |
| GET / POST | `/payout-rules` | PAYOUT_RULE_LIST / _CREATE | list, add |
| PUT | `/payout-rules/{id}` | PAYOUT_RULE_UPDATE | edit not started / close in force |
| GET | `/rules/resolve` | FRANCHISE_RULE_RESOLVE_READ | the rule in force for franchise / city / vertical / day and the scope it came from |
| GET | `/{franchiseId}/members` | FRANCHISE_MEMBER_LIST | members with places used of places allowed (owner only) |
| GET | `/ledger/entries`, `/ledger/statement` | LEDGER_ENTRY_LIST, COMMISSION_STATEMENT_READ | any franchise of the organization |
| GET | `/ledger/mine/entries`, `/ledger/mine/statement` | LEDGER_ENTRY_MINE_LIST, COMMISSION_STATEMENT_MINE_READ | only the signed-in person's entries |
| GET / POST | `/payouts` | PAYOUT_REQUEST_LIST / _CREATE | all requests; request a payout for yourself |
| GET | `/payouts/mine` | PAYOUT_REQUEST_MINE_LIST | the signed-in person's requests |
| PUT | `/payouts/{id}/decision` | PAYOUT_APPROVE_UPDATE | APPROVE / REJECT (idempotent; never your own; pays nothing) |

**Calls:** Rider_UAM and NMS as before (franchise onboarding, and the demand alert mail `FRANCHISE_DEMAND_THRESHOLD`; the set-up checklist reads `GET .../franchise-access/tenants/{id}/subscriptions` and `GET /api/v1/uam/internal/organizations/{id}/operating-model`); Rider_ConfigService (`GET /api/v1/config/internal/resolve`, service token and `X-Tenant-Id`, only from the demand alert job, never on a request path, so Config calling this service makes no cycle); Rider_AuditService (`POST /api/v1/audit/internal/events`, service token, from the
outbox); Rider_WalletService (`franchise.wallet.base-url`, service token: `POST /api/v1/wallet/internal/franchise-commissions` and
`/franchise-agent-allocations`, and with the sale journal on `POST /api/v1/wallet/internal/sales`, `/sales/refunds` and `/sales/lookups`). Wallet
never calls this service, so there is no cycle. The money-rule and payout endpoints call no other service. **Datastore:** PostgreSQL, Flyway
`V1`-`V21` and later (each file in `db/migration` says what it adds; V5 adds the package templates; V4 adds the locations reference and links the plans to places; V3 adds the rule tables,
`payout_request`, `central_audit_outbox`, scope / GST / line columns on the plans, ledger indexes). **Deploy order:** registry, UAM, then this service
(it must be up before anyone signs in), gateway, then the web apps; the audit service may be down (events wait in the outbox).

### Rule precedence, in one place

For a franchise F in city C and vertical V the rule is the first found in force on the day among: franchise F for V, franchise F (any vertical), city C + V,
V everywhere, the platform. The ledger finds the commission plan and the referral plan this way for the event's day and records the plan id and version it
used; a payout request finds its payout rule the same way (franchise, then platform).

#### Commission plans per place type (`franchise.commission.place-type-tier.mode`)

A commission plan can also be set for one **type of place** (state, district, city, municipality, town, mandal, ward, village) of an application,
optionally within one country: scope level `PLACE_TYPE_VERTICAL` with `placeType`, optional `countryCode` and `vertical` (the application) on the existing
`POST/PUT /commission-plans` body; it is read back in `scope`. Only commission plans have this level (the other rules refuse it). It sits between the
city rule and the vertical rule, so with the tier on the order is: franchise F for V, franchise F, city C + V, **place type T in the franchise's country
+ V, place type T in every country + V**, V everywhere, the platform. T and the country are those of the place the franchise covers for *that* application
(`franchise_application.location_id`), so each application's commission follows its own place; an application with no place never uses the tier. Plans
are per organization (`tenant_id` on every query), versioned per type and country, and a type/country can have only one plan in force at a time.
(Unlike fee plans there is no type default under a parent place yet: only the country-wide and every-country levels.)

| `franchise.commission.place-type-tier.mode` | Effect |
|---|---|
| `OFF` | The tier is never looked up; plans are found exactly as before the tier existed. |
| `SHADOW` (default) | The tier-aware lookup runs next to the current one and a difference is logged (`Commission place-type tier (SHADOW): ...`), but the plan applied, and so every posted amount, is unchanged. A failure of the extra lookup is logged and ignored. |
| `ON` | The plan found with the tier is the one applied. |

`GET /rules/resolve?kind=COMMISSION_PLAN` shows `tierMode`, `tierScope` and `tierRule` (what the tier-aware lookup found; in SHADOW mode `rule` stays the
applied plan) and accepts `placeType` / `countryCode` to simulate a place. Because plans of this level are new data, switching to `ON` changes nothing
until such a plan is created; check the SHADOW log first.

## Settings (none is a rate; the rules themselves are data)

The locations reference has no settings: its caps (5000 import rows, 2,000,000 import characters, 200 listed import errors, 100 per page) are fixed in `LocationConstants` and `Paging`.

| Property | Default | Meaning |
|---|---|---|
| `franchise.core.reward-option` | `A_DAILY_POOL` | customer reward: A daily pool, or `B_PERCENT_OF_FARE` (stored, not used yet) |
| `franchise.core.unearned-cashback-party` | `PLATFORM` | who gets unearned cashback when a plan names nobody |
| `franchise.core.exclusive-territory` | `false` | one franchise per city and vertical (stored, not used yet) |
| `franchise.core.referral-default-basis-points` | `0` | referral commission where no referral plan applies |
| `franchise.core.insufficient-balance` | `BLOCK_GO_ONLINE` | or `ALLOW_CAPPED_DUE` (stored until the wallet phase) |
| `franchise.core.agent-cap-default` | `20` | `maxAgents` of a fee schedule row that names none |
| `franchise.core.default-gst-rate-bp` | `1800` | GST written into a new fee / plan that applies GST and names no rate (stored on the row) |
| `franchise.core.default-rounding` | `HALF_UP` | rounding of a new plan that names none, and of fees and payout fees |
| `franchise.core.agent-share-min-bp` / `-max-bp` | `1000` / `2000` | default bounds of a percentage AGENT line |
| `franchise.commission.place-type-tier.mode` | `SHADOW` | `OFF`, `SHADOW` or `ON`: whether commission plans per place type are used (see "Commission plans per place type") |
| `franchise.payout.disbursement-enabled` | `false` | hand approved payouts to a gateway adapter (none exists yet) |
| `franchise.audit.publish.*` | enabled, `http://RealBoom-AuditService`, service token | the audit outbox push (batch, retry, bounded table) |

Bad values fail at start-up. To load the spec defaults into a test environment run the optional `ops/example-money-rules.sql` (a fresh environment is empty).

## Configuration

`franchise.*` (code prefix/digits, owner and agent role codes, currency, plan countries, `portal-url`), `franchise.uam.*`,
`franchise.nms.*` (base url, API key, resilience, bounded mail executor), `franchise.config.*` (live Config client, off by default), `franchise.demand-alert.*` (the alert job and its default rule), `franchise.auth.jwt-secret` (= UAM's secret) and
`rider.internal.service-token` have **no defaults for secrets**: the service refuses to start without them. No profile is active by default, so a deployment that forgets
`SPRING_PROFILES_ACTIVE` fails fast on the missing secrets: set `dev` (local placeholders, only in `application-dev.properties`), `prod` or
`prod,vault`. A startup guard (`DevSecretsGuard`) also refuses to start when the published dev placeholders are used outside the `dev`
profile. `/api/v1/franchise/actuator/prometheus` needs the service token (`X-Rider-Service-Token`); health and info stay open.
Eureka/graceful-shutdown settings follow the platform convention.

`franchise.reservation-ttl` (default `15m`): an agent's place is reserved (`franchise_member.status = PENDING`) before the login is made in
UAM and counts against the limit until it expires; failed adds release it and remove a login made for it (`DELETE
/tenants/{tenant}/logins/{userId}` on UAM's franchise-access API). Failed clean-ups are logged at ERROR and counted in
`franchise_onboarding_cleanup_failures_total`.

## Moving the data from Rider_UAM (one-off)

UAM's franchise tables are **not dropped**; copy first, verify, drop later in a separate migration.

1. Start this service once so Flyway creates the tables.
2. `psql "$UAM_DB_URL" -v ON_ERROR_STOP=1 -v phase=export -f ops/migrate-from-uam.sql` (read-only; writes six CSV files into the
   current directory, among them `expected_counts.csv`).
3. `psql "$FRANCHISE_DB_URL" -v ON_ERROR_STOP=1 -v phase=import -f ops/migrate-from-uam.sql` (same directory). It prints the row counts to
   compare with `expected_counts.csv`.

Franchise ids are preserved. Only agents with an **open placement** become members (the member id is the old employee id). Every
insert is `on conflict do nothing`, so the import can be repeated and never overwrites rows that exist. `MigrateFromUamScriptTest`
runs both phases against real PostgreSQL databases.

## Build, test, coverage

```
./gradlew test
./gradlew clean coverage     # build/reports/jacoco/test/html/index.html
```
Tests use an embedded PostgreSQL (no Docker). The seed script has a test that runs it with `node` (skipped when `node` is not installed). Bootstrap, pure wiring and the main class are excluded from coverage (listed in `build.gradle`).

## Hand-over notes

* New privileges (ids 1122-1125, SUPER_ADMIN only until an administrator grants them): FRANCHISE_PACKAGE_TEMPLATE_LIST/_READ/_CREATE/_UPDATE. Platform franchise admins who open franchises also need COMMISSION_PLAN_CREATE (and REFERRAL_PLAN_CREATE) to set a commission or referral while opening. The owner and agent roles now also carry WALLET_SELF_STATEMENT_READ/_MONTH_LIST/_SUMMARY_READ/_EXPORT_READ (UAM allow-list extended; deploy UAM first, restart repairs the existing roles).
* Behaviour change: attaching an application no longer subscribes the organization or grants access (409 until an administrator subscribes it).

* New privileges (ids 1100-1107, SUPER_ADMIN only until an administrator grants them): LOCATION_LIST/_READ/_CHILDREN_LIST/_CREATE/_UPDATE/_STATUS_UPDATE/_IMPORT_CREATE and FRANCHISE_PLAN_RESOLVE_READ. A role that edits plans also needs LOCATION_LIST and LOCATION_CHILDREN_LIST for the place picker.
* New privileges (ids 1069-1091, granted to SUPER_ADMIN only until an administrator grants them): FRANCHISE_FEE_SCHEDULE_LIST/_CREATE/_UPDATE, COMMISSION_PLAN_LIST/_READ/_CREATE/_UPDATE, REFERRAL_PLAN_LIST/_CREATE/_UPDATE, PAYOUT_RULE_LIST/_CREATE/_UPDATE, FRANCHISE_RULE_RESOLVE_READ, FRANCHISE_MEMBER_LIST, LEDGER_ENTRY_LIST, COMMISSION_STATEMENT_READ, LEDGER_ENTRY_MINE_LIST, COMMISSION_STATEMENT_MINE_READ, PAYOUT_REQUEST_LIST/_CREATE/_MINE_LIST, PAYOUT_APPROVE_UPDATE. Both `privilege.json` copies carry them. The 16 older `FRANCHISE_*` entries are unchanged.
* Migration V9 adds `commission_plan.place_type` / `country_code` and the `PLACE_TYPE_VERTICAL` scope level (existing plans keep both empty). No new endpoint and no new privilege: the existing COMMISSION_PLAN_* and FRANCHISE_RULE_RESOLVE_READ entries cover the extended bodies.
* Not built yet: wallet debit, event consumers, daily job, gateway payout, per-agent commission override, reading the fee schedule when a franchise is opened.
* Open items for UAM: the franchise-access API needs `GET /applications/{code}` (`{found, code, name, landingPage, baseUrl}`), used only to
  make the welcome mail's application links; when missing, the mail lists application codes.


## Roles (fixed, per application)

Franchise roles are not configured by hand. For every application a franchise takes there are exactly two fixed roles, made in
Rider_UAM automatically (idempotent, additive `POST /roles/ensure`: created when missing, any missing privilege added, none ever removed, name and flags never changed) the first time an application is
attached to a franchise (open franchise, or add application) or an agent is onboarded for it:

| Role code | Name | Privileges |
|---|---|---|
| `FRANCHISE_OWNER_<APPLICATION>` | Franchise owner - `<application name>` | `FRANCHISE_MINE_LIST`, `FRANCHISE_AGENT_LIST`, `FRANCHISE_AGENT_CREATE`, `FRANCHISE_AGENT_REQUEST_CREATE`, `FRANCHISE_MEMBER_LIST`, `LEDGER_ENTRY_MINE_LIST`, `COMMISSION_STATEMENT_MINE_READ`, `PAYOUT_REQUEST_CREATE`, `PAYOUT_REQUEST_MINE_LIST` |
| `FRANCHISE_AGENT_<APPLICATION>` | Franchise agent - `<application name>` | `LEDGER_ENTRY_MINE_LIST`, `COMMISSION_STATEMENT_MINE_READ`, `PAYOUT_REQUEST_CREATE`, `PAYOUT_REQUEST_MINE_LIST`, the four `WALLET_SELF_STATEMENT_*` (an agent's own earnings, payouts and own wallet statement only) |

The sets live in `FranchiseRolePrivileges` (sent on every ensure). They carry nothing that sets a money rule or approves a payout or
shows every franchise's ledger; platform staff need their own role. **Repair:** `FranchiseRoleRepair` runs in the background after
every start and ensures both roles of every application used by an active franchise of any organization (roles are platform-wide);
it is idempotent and additive in UAM, so several instances starting together are safe without a lock. A UAM that is down never blocks
start-up: the failure is logged and counted in `franchise_role_repair_failures_total`, and the next start retries (opening a franchise,
adding an application or adding an agent also ensure the roles). Switch it off with `franchise.role-repair.enabled=false`. UAM must
be deployed first: an older UAM silently keeps an existing empty role.

**Business days:** the days of a rule (effective from/to), the day `rules/resolve` uses by default and the from/to days of the ledger
filters are days in `franchise.business-zone` (default `Asia/Kolkata`, env `FRANCHISE_BUSINESS_ZONE`), not UTC days: a rule starting
today is in force from midnight local time. Stored moments are unaffected. A wrong zone name stops the service at start-up.

**New applications:** `FranchiseRoleReconciler` makes both roles for every *active* application UAM has, not only those a franchise
already uses, so an administrator can see and grant them in Access management right after an application is created. Every
`franchise.role-reconcile.interval-ms` (default 5 minutes, first run after `initial-delay-ms`, default 1 minute) it reads UAM's
`GET /api/v1/uam/internal/franchise-access/applications` and ensures the roles of each application it has not done yet in this run, so
a new application has its roles within one interval. It only calls UAM (never the reverse), is idempotent and lock-free, and a UAM that
is down is logged and counted in `franchise_role_reconcile_failures_total` and retried at the next run. An application switched
off in UAM is skipped until it is switched on again. Switch it off with `franchise.role-reconcile.enabled=false`. Deploy UAM first
(it serves the application list); against an older UAM the run fails harmlessly and the on-demand creation still works.

* The owner is given the owner role of every application of the franchise (more are added as applications are added); an agent is
  given the agent role of the application they were added for (a person who is an agent for two applications holds both).
  The caller no longer picks a role: `roleCode` in the add-agent request is deprecated and ignored (kept for one release so older
  clients do not break). `AgentView.roleCode` now shows the agent role that was given.
* Codes come from `franchise.owner-role` / `franchise.agent-role` (default `FRANCHISE_OWNER` / `FRANCHISE_AGENT`) plus `_` and the
  upper-case application code (`FranchiseRoleCodes`). An application whose code would make the role end in `_ADMIN` cannot be
  taken by a franchise (UAM treats such codes as organization administrator roles and refuses them).
* Backward compatible: people of the first release keep the generic `FRANCHISE_OWNER` / `FRANCHISE_AGENT` roles; both forms count as "is an
  owner" / "is an agent" (exact code, or code + `_` + suffix; `FRANCHISE_OWNERSHIP_AUDITOR` does not). Nothing is renamed or removed.
  An existing generic `FRANCHISE_OWNER` role may still list the removed privilege `FRANCHISE_AGENT_ROLE_MINE_LIST`; it is harmless.
* SUPER_ADMIN holds every privilege in `privilege.json` (UAM re-syncs the role on each start), so it can call every franchise endpoint
  without holding any franchise role.
* Rider_UAM looks up the `franchiseIds` token claim for anyone holding a role that matches the prefixes
  `railcab.uam.franchise.service.lookup-role-prefixes` (default `FRANCHISE_OWNER,FRANCHISE_AGENT`), so the per-application roles are covered.

## Agent deal (V6)
Owns the per-agent commission rate and payout terms (`agent_deal`, append-only, effective-dated versions, `tenant_id` on every row). The owner sets them (`PUT /api/v1/franchise/{franchiseId}/agents/{agentUserId}/deal`, read with GET), the agent reads their own (`GET /api/v1/franchise/deals/mine`). Rate must be within the platform bounds and a change needs the notice period, so accrued earnings are never repriced. Settings: `franchise.agent-deal.*` (min/max rate bp 1000/2000, notice-days 7, default minimum payout 0, fee 0, cycle MONTHLY). Privileges 1126-1128. Contract and open items: `docs/FRANCHISE_CORE_API.md` section 24.
