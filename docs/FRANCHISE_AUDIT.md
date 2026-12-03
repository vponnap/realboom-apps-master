# Franchise → Commission → Ledger audit

Status: Phase 0 audit, read-only. Written 2026-11-09 from the code on `master` @ `b52e0e0d` (branch `docs/franchise-audit`).
Every status below was checked in code; paths are the evidence. Plan for the gaps: [FRANCHISE_PLAN.md](FRANCHISE_PLAN.md).

Scope note: the brief's own spec list was not supplied, so the rows below come from the brief's service-ownership and
flow sections, plus the existing specs (`FRANCHISE_MODEL_SPEC.md`, `FRANCHISE_NETWORK_DESIGN.md`,
`OPERATING_MODEL_DESIGN.md`, `WALLET_LEDGER_SERVICE_DESIGN.md`). Add rows if the full spec list has items not covered.

Abbreviations: **FS** = `Rider_FranchiseService/src/main/java/com/railcab/franchise/`, **WS** =
`Rider_WalletService/src/main/java/com/railcab/wallet/`, **RS** = `Rider_RideService/src/main/java/com/rider/rideservice/`.

---

## 0. Most urgent finding (money): wallet rides can be marked paid without charging the wallet

| | |
|---|---|
| What | Ride and matrimony turn the "sales journal" path **on** by default: `rider.sales-ledger.sales-journal=${RIDE_SALES_JOURNAL_ENABLED:true}` (`Rider_RideService/src/main/resources/application.properties:99`), `app.sales-journal.enabled=${MATRIMONY_SALES_JOURNAL_ENABLED:true}` (`matrimonial-api/.../application.properties:212`). FranchiseService turns it **off** by default: `SaleJournalProperties(@DefaultValue("false") boolean enabled)` (FS `.../SaleJournalProperties.java:13`), and no Jenkinsfile or properties file sets `franchise.sales-journal.enabled`. |
| Effect | With Franchise's flag off, `POST /internal/ledger/postings` ignores the `payment` block and answers `ORGANIZATION_SALE` or a commission status (FS `adapter/in/web/InternalLedgerController.java:132-145`). Ride's `SaleLedgerClient` treats every answer except `SALE_REVERSED` as `BOOKED` (RS `.../SaleLedgerClient.java:54`), and `RideWalletSettlementService` then completes the wallet ride as paid (RS `service/RideWalletSettlementService.java:103-108`). **No Wallet journal debits the rider.** Matrimony's offline-collection journal is skipped the same way (`OfflineCashLedgerService.java:58`). |
| Severity | Critical: lost revenue and a ledger that does not match the rides. Must be fixed before any other franchise work, and existing rides need a reconciliation query (plan step 1). |

---

## 1. Audit matrix

Status key: **Done**, **Partial**, **Missing**, **Broken** (exists but gives wrong results).

### 1.1 FranchiseService

| Spec item | Status | Where (service / class / table) | Notes |
|---|---|---|---|
| Location hierarchy master | Done | FS `domain/location/LocationType`, table `location` (V4, imports V8) | Types STATE, DISTRICT/CITY, MUNICIPALITY, TOWN/WARD, MANDAL, VILLAGE. Country is a `country_code` column, there is no AREA type. Bulk import exists (`/locations/imports`). |
| Ancestor resolution | Done | FS `JdbcPlaceCoverage.java:21-32`, `JdbcFranchiseStore.java:125-133` | Recursive CTE up `parent_id`. Walks **up only**. |
| Franchise plans | Done | table `franchise_plan` (V1, V4 `plan_scope`), `PlanResolver` | Suggests places and fee; not a purchasable product. |
| Franchise packages | Partial | table `franchise_package_template` (V5, V18, V19), `FranchisePackageApplier.createPlans:188-201` | Applied at create: becomes FRANCHISE-scope commission/referral plans effective `LocalDate.now(clock)` (Asia/Kolkata). |
| Purchase → activation flow | Partial | `FranchiseOnboardingService.activate:209`, `OnboardingChecklist.missing:50`, V16 `onboarding_status` | **No purchase or payment step**: the fee is stored, never charged (README:319). Activation is a manual `PUT /{id}/activation` needing legal profile, verified KYC, verified bank, agreement. Two status fields: `status` (created ACTIVE) and `onboarding_status` (created ONBOARDING). |
| Franchise ↔ application ↔ location linking | **Broken** | table `franchise_application` (V1, V7 `location_id`), `JdbcFranchiseStore.addApplication:80`, `FranchiseService.requireTerm:606-607`, `requirePlaceUsable:612` | `location_id` is optional and the web form drops it for most users (section 2, cause 1). |
| Agent ↔ franchise mapping | Partial | table `franchise_member` (V1, V2, V10), `FranchiseService.onboardAgent:374-453`, `requireOnboarded:484` | Works, but blocked with 409 until the franchise is activated (`franchise.onboarding.enforce=true`), while sales already reach it (section 2, cause 4). |
| FranchiseResolver (nearest active franchise for location + app) | Broken | `JdbcPlaceCoverage.COVERING_SQL`, `GET /internal/operator` | Filters `tenant`, `upper(application_code)`, `f.status='ACTIVE'`, nearest ancestor first. Ignores `onboarding_status` and effective dates; walks up only; Ride sends only the city (section 2, causes 2 and 3). |
| Event type catalog | Missing | V21 `commission_plan.event_type` (free text) | No catalog table or validation; AdminWeb picker hard-codes RIDE and MATRIMONY (`franchise-admin.constants.ts:97-100`). |
| Commission plans (config + validation) | Done | `CommissionPlan.java:20-22,157-176`, tables `commission_plan(_line)` (V1, V3, V9, V21) | Versioned, effective-dated, never rewritten in force. Precedence FRANCHISE > PLAN > CITY > PLACE_TYPE > EVENT_TYPE > VERTICAL > PLATFORM. Percent lines must total 10000 bp of the remainder after fixed lines; remainder party guarantees shares = gross. |
| Referral plans | Partial | table `referral_plan` (V3), `CommissionLedgerService.java:100-102,166-173` | Rate config exists, but the REFERRER share is produced only if the caller sends `referrerUserId`, and **no app sends one**. |
| Split calculation | Done | `CommissionCalculator`, `POST /internal/sales/splits` | BigDecimal scale 2, plan rounding mode, GST into TAX, referrer carve-out, conditional cashback. |
| Resolve franchise + agent + referrer from a BusinessEvent | Partial | `InternalLedgerController.java:118-125` | Franchise is resolved; **agent and referrer are taken only from what the caller sends** (none do), so the AGENT share goes to `SYS_UNASSIGNED_SHARES`. |
| Posting request to Wallet | Partial | `SaleJournalService.book:49`, `WalletPostingClient:100-107`, `WalletClientConstants.java:6-14` | `POST /api/v1/wallet/internal/sales`, `Idempotency-Key = prefix + eventId`, shares `{party, userId, amount}`. Off by default (section 0). No explicit `eventType` or party-id beyond userId; no FRANCHISE party (owner paid to personal wallet). Synchronous, retried by ResilientCaller (SAFE); **no outbox**. |
| Never writes ledger/wallet tables; no ledger logic | Broken (by design rule) | table `ledger_entry` (V1, V12), `JdbcLedgerStore:41`, `LedgerQueryService`, `PayoutService:111`, `agent_wallet_allocation` (V13), `AgentWalletPolicy` | No direct writes to Wallet's DB, but Franchise runs a **parallel commission ledger** (balances, statements, payout checks against it) and decides wallet-money creation (2 × fee). Retirement is rollout item R-12 (waiting). |

### 1.2 WalletService

| Spec item | Status | Where | Notes |
|---|---|---|---|
| Ledger accounts per party | Partial | WS `domain/model/AccountType.java` (25 types), `ledger_account` (V1) | Covers customer, agent, driver, tax, clearing, suspense, platform. **No FRANCHISE owner type or account**: owners/agents are credited to their personal `CUSTOMER_WALLET` (`PostingService.java:979-993`). |
| Journals and entries, double-entry, append-only | Partial | `journal`, `ledger_entry` (V1), `PostingService.java:1757-1766` | Entries refuse UPDATE/DELETE by trigger (V1:105-113); debits = credits enforced; `journal` itself is mutable (status) and V8 deleted account rows. |
| Idempotent on eventId | Done | `IdempotencyKeyInterceptor`, unique (tenant, scope, key) V1:76 + `request_hash`, V16 per-event guard | Replay → `replayed=true`; different payload → 409 `IDEMPOTENCY_CONFLICT`; different key same event → 409. |
| Atomic posting + balances | Done | one `TransactionTemplate`, `SELECT … FOR UPDATE` ordered, `@Version`, `balance_after` | |
| Shared Realboom wallet, cashback usable across apps | Done (per organization) | `CUSTOMER_WALLET perApp=false`, `app_ledger_summary`, `AppPolicy.can_consume` | Same user in two organizations has two wallets (unique per tenant). |
| Posting API validates debits = credits | Done | `POST /internal/sales` (`InternalSaleController.java:41`, `SaleUseCase.java:30-66`) | Not documented in `WALLET_API_CONTRACT.md`. Older special-purpose endpoints still exist (`/franchise-commissions`, `/franchise-agent-allocations`, `/ride-settlements`, `/drivers/ride-sales`). |
| Reversals | Done | `POST /admin/journals/{id}/reverse`, `/internal/sales/refunds` | Full and partial (per share). |
| PENDING → SETTLED | Missing | `JournalStatus` only POSTED/REVERSED (V1:77) | No settlement status, field or job. |
| Payouts | Partial | `/internal/drivers/payouts`, partner-float settlements | Driver payouts only (ledger side). **No agent or franchise payout**; Workflow maker-checker only for grants/top-ups/adjustments, threshold 0 = off. |
| Reconciliation job | Done | `ReconciliationService.java:72-77`, nightly 02:30 UTC | Internal consistency only; no comparison with Franchise or gateway (Franchise side has `/internal/ledger/sale-checks`). |
| Ledger explorer APIs | Done | `AdminWalletController.java:75-306`, realboom-wallet-web journals screens | Privileges enforced at the gateway only; service checks just "a user". |
| No commission logic in Wallet | Broken (by design rule) | `commission_rule` (V1, V2), `CommissionCalculator`, `PostingService.planCommission:1372-1460`, `AgentCommissionPolicy` | Disabled (`railcab.wallet.agent-commission.enabled=false`) but present. |
| Tenant on postings | Partial | `SecurityConstants.java:34-42`, `ServiceAuthenticationFilter.java:26-70` | `/internal/franchise-commissions` and `/internal/ride-settlements` silently fall back to the default tenant. |

### 1.3 App events and integration

| Spec item | Status | Where | Notes |
|---|---|---|---|
| Best Ride publishes BusinessEvent | Partial | RS `RideSaleLedgerService.postDueSales:51`, `SaleLedgerClient` → Franchise `/internal/ledger/postings` | REST poller (ride row is the queue). eventId `ride-completed:<rideId>`, type `RIDE_COMPLETED`, app `BESTRIDE_RIDER_APP`, gross, provider = driver, city, payment source/payer. **No agent, referrer, customer location below city.** Broken result handling (section 0). |
| Pasupu Kumkuma publishes BusinessEvent | Partial | `MatrimonySalesJournalService.postDue:196`, `FranchiseLedgerClient`, table `matrimony_sale` | Subscriptions, credit packs, offline fee, activation (agent named, flag off), marriage fee. Sale postings send agent = null (`:252-258`). Referral reward paid directly via Wallet grants, not Franchise. |
| Royal Food publishes BusinessEvent | Missing | `food-delivery-platform` `DomainEventPublisher.java:20-30` | Kafka `payment-success` has no amount, app code or city; no Franchise/Wallet consumer; own `platformFee` on orders. |
| Best Purchase publishes BusinessEvent | Missing | none | No e-commerce service exists in the repo. |
| Async posting retried safely, idempotent | Partial | Ride/matrimony pollers with backoff; Franchise → Wallet synchronous | Idempotent end to end on eventId; Franchise has no outbox, so a Wallet outage fails the app's call (apps retry). |
| No commission computed in app services | Broken | `RideSettlementConstants.java:11` 10%, Payment `PlatformFeeProperties.java:15` 20%, DriverEarnings `DriverEarningsProperties.java:15` 10% | Fallback percentages when the central split is unavailable or off. |
| Agent ↔ customer attribution | Partial | matrimony `User.franchiseId` (`User.java:85`), `Referral.agentUserId` (`AgentService.java:189-194`) | Ride has none; Franchise never looks it up. |
| Referral registry | Partial | matrimony `Profile.referralCode`, `ReferralService.recordReferral:37-51` | Matrimony only; UAM has no referral; Franchise has rates but no registry. |
| franchiseIds token claim for new owners/agents | Done (with caveat) | UAM `JwtService.java:95-109`, `RemoteFranchiseClaims`, FS `JdbcFranchiseStore.java:349-357` | Needs re-login/refresh; owner role grant depends on roles existing (`FranchiseService.java:670-683`); application access is granted manually in UAM. |
| Privileges | Partial | `privilege.json` (franchise 79, wallet 78) | Missing entries for `GET /api/v1/wallet/agent/me/customers/{id}/statement(/months)`; `RuleSummaryController` `/summary` paths fall on `{id}` READ; privilege 899 is CREATE on a path ending in a user id. |
| Admin screens | Done | Rider_Web access-management (franchises, plans, places, packages, members, my-earnings/payouts), AdminWeb franchise-admin (rules, payout approvals, ledger), wallet-web journals/reconciliation | Franchise form records a place only for holders of `LOCATION_LIST` + `LOCATION_CHILDREN_LIST` (`franchise-form.ts:257-260`). |

---

## 2. Root cause: new franchises do not link to locations, agents and transactions

The create path itself stores consistent rows: `POST /` → `FranchiseController.create:79` → `FranchiseService.create:121` →
`createFranchise:182` → `insert(status='ACTIVE', onboarding_status='ONBOARDING')` (`JdbcFranchiseStore:66-73`) →
`addApplication(..., term.locationId())` → package plans, all in one transaction. There is no cache to evict. The link
breaks because of what create **allows** and what the read path **expects**:

| # | Cause | Evidence | Effect |
|---|---|---|---|
| 1 | The place is optional, and the UI sends none for most staff | `FranchiseService.requireTerm:606-607` keeps `locationId` null; `requirePlaceUsable:612` returns early on null; Rider_Web `franchise-form.ts:257-260` shows the place picker only with `LOCATION_LIST` + `LOCATION_CHILDREN_LIST`, which only SUPER_ADMIN holds by default (README:316); `franchises.helpers.ts:122` omits it otherwise | `franchise_application.location_id IS NULL`; the resolver's `join … on up.id = fa.location_id` never matches, so **no sale is ever routed to the franchise**. |
| 2 | Ride asks with the city only, and the resolver walks up only | `RideOperatorResolver.java:~75` sends Config `city.locationId`; `JdbcPlaceCoverage.COVERING_SQL` walks ancestors of that place | A franchise holding a ward/town/mandal **inside** the city is never found. Config cities without `locationId` (optional, `CityRequests.java:39`; rollout R-01 "Not started") make FRANCHISE organizations refuse the booking and HYBRID ones book it as ORGANIZATION. |
| 3 | The organization's operating model | `OperatorLookupClient` → UAM operating-model; DIRECT is the default | In a DIRECT organization Ride never asks Franchise; every sale is ORGANIZATION. Create does not warn (only `DirectOrganizationService` flags it later). |
| 4 | New franchises are ONBOARDING; agents are blocked but sales are not | `franchise.onboarding.enforce=true` (application.properties:79), `requireOnboarded:484`, resolver ignores `onboarding_status` | Adding an agent returns 409 until the manual 4-item activation; meanwhile the franchise already receives sales with **no agents**. |
| 5 | Transactions never name an agent or referrer | Ride `SaleLedgerDtos.java:28-30` has no `agentUserId`; matrimony sends null (`MatrimonySalesJournalService.java:252-258`); Franchise resolves neither (`InternalLedgerController.java:118-125`) | AGENT share booked to role "AGENT" → Wallet `SYS_UNASSIGNED_SHARES` (`SaleJournalService.shareOf:74-78`); REFERRER share never produced. |
| 6 | Application code must match exactly | Ride uses `BESTRIDE_RIDER_APP` (`rider.operator.application-code`) | A franchise opened for another code is invisible to Ride. |
| 7 | Sale day vs plan start day | package plans effective `LocalDate.now` in Asia/Kolkata (`ClockConfig`); Ride's sale day is `createdAt.toLocalDate()` in the JVM zone | Rides in the first hours after creation can miss the new FRANCHISE plan and fall to the vertical plan. |
| 8 | Owner token claim is stale | claims issued at login/refresh only | A new owner sees "no franchise" until signing in again. |

Causes 1, 2 and 5 explain almost every report of "not linked to locations / agents / transactions"; cause 4 explains
"agent can't be added" on a new franchise; section 0 explains transactions that complete without wallet movement.

---

## 3. Ownership violations to move

| Rule | Violation | Move to |
|---|---|---|
| Wallet holds no commission logic | `commission_rule`, `CommissionCalculator`, `planCommission`/`postTriggeredCommission`, `AgentCommissionPolicy` (disabled) | Delete from Wallet (Franchise already computes splits). |
| Franchise writes no ledger | Franchise `ledger_entry` commission ledger, `LedgerQueryService` balances/statements, `PayoutService` balance checks, `agent_wallet_allocation` + its outbox | Wallet journals become the only ledger; Franchise keeps an event log of computed splits (no balances), statements read from Wallet; allocation amount computed in Franchise, money moved only by Wallet (R-12). |
| Apps compute no commission | Ride 10%, Payment 20%, DriverEarnings 10% fallbacks | Use the stored central split; fail closed (retry) when it is unavailable. |
| Wallet docs describe split semantics | `WALLET_API_CONTRACT.md:132` ("2 × fee split equally") | Move the rule to Franchise docs. |

---

## 4. Branches and docs

- The seven remote branches (`feat/franchise-sale-journal`, `feat/ride-sale-journal`, `feat/wallet-sale-journal`,
  `feat/ride-sales-ledger`, `feat/ledger-check-screen`, `fix/cash-ops-followups`, `docs/franchise-rollout-tracker`) are not
  ancestors of master, but their content is already on master in re-committed form. Treat them as superseded; delete after a
  final look.
- Stale docs: Rider_FranchiseService README (says migrations V1-V4 and "no call to Payment or Wallet"; README:172 overlap
  rule is the opposite of the code), `OPERATING_MODEL_DESIGN.md:103` ("most specific place of the booking", Ride sends the
  city), `WALLET_LEDGER_SERVICE_DESIGN.md` §4 chart of accounts and §16.4, `WALLET_API_CONTRACT.md` missing `/internal/sales`.
