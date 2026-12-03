# Franchise → Commission → Ledger: implementation plan (gaps only)

Status: in development on `feat/franchise-ledger` since 2026-11-09 (see "Status per step" below). Based on [FRANCHISE_AUDIT.md](FRANCHISE_AUDIT.md).
Order = risk first (money), then the linking bug, then the missing pieces, then clean-up. Each step is one PR, deployable
on its own, behind no new flag unless stated, with tests (90% on changed code, 70% floor) and tenant-isolation tests for
any new table or query. Service ownership follows the brief: FranchiseService computes, WalletService books.

## Decisions needed before building (owner's call)

| # | Question | Recommended default |
|---|---|---|
| D1 | Turn the sales journal on in Franchise (and keep it on everywhere), or turn it off in Ride and matrimony? | **On everywhere**: it is the target flow (one Wallet journal with every share). |
| D2 | Is a place mandatory when a franchise is created for a location-based app (Best Ride, Royal Food)? | **Yes**, for those apps; optional only for apps with no location dimension. |
| D3 | Ride sends only the city. Should Franchise find the most specific place from the pickup point, or should franchises below city level be matched from the city? | **Pickup point**: Franchise resolves lat/lng → deepest place (new internal endpoint), then walks up. |
| D4 | May a franchise receive sales before activation (ONBOARDING)? | **No**: resolver requires ONBOARDED; agents can be added during onboarding (relax the gate to "not CLOSED"). |
| D5 | Where does the franchise owner's share go? | A new Wallet **FRANCHISE_EARNINGS** account owned by the franchise (payable to the franchise's bank), not the owner's personal wallet. |
| D6 | Who is "the agent" of a ride? | The agent the customer is attributed to (onboarding referral code / agent-created customer), held by Franchise. |
| D7 | Does a sale settle at once, or PENDING until the money arrives? | Wallet/offline: settled at once. Gateway: PENDING until capture. Cash: PENDING until the driver's cash is handed over. |

## Status per step (2026-11-10)

| Step | Status | Notes |
|---|---|---|
| 1 Paid-without-debit hole | Done | Agent A: only `SALE_BOOKED` completes a paid sale; `SALES_JOURNAL_DISABLED` when the journal is off. |
| 2–4 Linking (place, pickup point, onboarding) | Done | Agent B: Franchise V25 (first V22; renumbered at the merge with master, whose V22–V24 were released), Ride V21, Config V13. `ApplicationPlaceRule` now reads the event catalog (`CatalogApplicationPlaceRule`), the constant set {BESTRIDE_RIDER_APP, FOOD_DELIVER_APP} only for an application the catalog has no row for (agent I). |
| 5–6 Event catalog, attribution | Done | Agent C: Franchise V26, V27 (first V23, V24), matrimony V56. |
| 7 Posting contract v2 + franchise account | Done | Wallet side agent D (V18–V20). Franchise side agent I: `SaleShares` sends OWNER → `FRANCHISE`+franchise id, AGENT → `AGENT`, REFERRER/MEMBER_CASHBACK → `USER`, PROVIDER → `PROVIDER` (kept on the provider's earnings account, not `USER`), PLATFORM/TAX/CUSTOMER_POOL as system types; `eventType` sent; refunds use the same shape; unattributed shares still go unassigned. |
| 8 PENDING → SETTLED | Done | Wallet agent D; settle/cancel callers (Payment capture, cash handover) agent H. |
| 9 Agent and franchise payouts | Partial | Wallet payouts with maker-checker done (D, H). Moving Franchise `PayoutService` balance checks to Wallet: wave 3, in progress by another agent. |
| 10 Remove duplicated logic | Partial | 10/20/10 % fallbacks removed (agent F). Wallet commission engine removal and Franchise statements from Wallet: in progress by other agents. |
| 11 Reliability and access | Partial | Outbox done (agent I): `sale_posting_outbox` (Franchise V28, first V25), `SALE_QUEUED`, `SaleOutboxRelayJob`. Privilege fixes done (agent G, 1221–1226). Nightly reconciliation: in progress by another agent. |
| 12 Remaining verticals | Partial | Royal Food postings done (agent E); Best Purchase contract in `docs/BEST_PURCHASE_EVENT_CONTRACT.md`; stale-doc and old-branch clean-up open. |

## Steps

### Step 1 (P0, money): close the paid-without-debit hole
- **Ride, matrimony:** treat only `SALE_BOOKED` (and the legacy commission statuses when the journal is *intended* off) as success. Any other answer while the journal is on fails the posting and retries, never completes a wallet ride (RS `SaleLedgerClient.java:54`, `RideWalletSettlementService.java:103-108`; matrimony `OfflineCashLedgerService`).
- **Franchise:** answer with an explicit `SALES_JOURNAL_DISABLED` refusal when a posting carries `payment` but the journal is off, instead of silently ignoring it (`InternalLedgerController.java:132`).
- **Config:** per D1, set `franchise.sales-journal.enabled=true` default and `FRANCHISE_SALES_JOURNAL_ENABLED` in every FranchiseService Jenkinsfile; startup log states the mode.
- **Repair:** a read-only report (SQL + script) listing wallet rides closed as paid with no Wallet SALE journal (`ride_requests` × Wallet `journal.reference_id`), and a runbook to re-post them through `/internal/ledger/postings` (idempotent on eventId).
- Tests: contract tests for each status combination; end-to-end test that a wallet ride is not closed when Franchise refuses.

### Step 2 (P0, linking bug): every franchise gets a resolvable place
- **Create/update validation (Franchise):** for applications marked location-based (catalog flag, step 5), `locationId` is required and must be usable (`requireTerm`, `requirePlaceUsable`); error says which place level is expected.
- **Web (Rider_Web franchise form):** the place picker is shown to everyone who may create a franchise; the two location-read privileges are added to the franchise-admin role set (or the picker uses a franchise-scoped read endpoint guarded by the create privilege). Translations in 7 languages.
- **Backfill report:** list franchises whose `franchise_application.location_id` is null, per organization, shown on the existing setup checklist (`SetupChecklistController`) with a "set place" action.
- Tests: create without place refused for location-based apps; resolver finds a newly created franchise immediately; tenant isolation.

### Step 3 (P0, linking bug): resolve from the most specific place (D3)
- **Franchise:** `GET /internal/places/locate?lat=&lng=&tenant` → deepest `location` containing the point (needs place geometry or centroid + radius: decide data source; interim fallback = city place). Resolver walks up from there.
- **Ride:** `RideOperatorResolver` sends pickup lat/lng (keeps city as fallback); Config city → place link (R-01) validated on save (`CityRequests.java:39` must reference an existing place) with a readiness check listing cities without a place.
- **Plan start day:** compute the sale day in the organization's timezone on both sides (TIMEZONE_CONTRACT.md), so a plan effective "today" covers rides from its first minute.
- Tests: ward-level franchise found from a pickup inside it; city fallback; no place → explicit refusal for FRANCHISE orgs.

### Step 4 (P0/P1): consistent onboarding state (D4)
- Resolver adds `onboarding_status = 'ONBOARDED'`; agent onboarding allowed while ONBOARDING (gate = not CLOSED/SUSPENDED); activation keeps its 4-item checklist.
- Warn at create when the organization's operating model is DIRECT (franchise would never receive sales).
- Refresh the owner's/agent's `franchiseIds` claim on next refresh token use (already) and show "sign in again to see your franchise" in Rider_Web after create.
- Tests: ONBOARDING franchise not resolved; agent add allowed during onboarding.

### Step 5 (P1): event type catalog
- **Franchise:** table `event_type` (code, application, description, location_based, active; tenant-shared catalog with per-tenant enable), Flyway migration, admin CRUD + privileges (`EVENT_TYPE_LIST/CREATE/UPDATE`), seed RIDE_COMPLETED, MATRIMONY_SUBSCRIPTION, MATRIMONY_CREDIT_PACK, MATRIMONY_OFFLINE_SALE, MATRIMONY_ACTIVATION, MARRIAGE_CONFIRMED, FOOD_ORDER_DELIVERED, PURCHASE_COMPLETED.
- `commission_plan.event_type` and postings validated against the catalog; AdminWeb picker reads the catalog instead of the hard-coded list.

### Step 6 (P1): agent and referrer resolved by Franchise (D6)
- **Franchise** becomes the attribution owner: table `customer_attribution` (tenant, application, customer_user_id, franchise_id, agent_user_id, referrer_user_id, source, attributed_at), internal write endpoint called by matrimony (agent-created customer, referral code at sign-up) and by UAM/apps at sign-up with a referral or franchise code; internal read used by the posting path.
- **Posting path:** apps send `customerUserId`; Franchise fills AGENT and REFERRER from the attribution (caller-supplied ids still win for explicit events such as matrimony activation).
- **Migration:** copy matrimony `Referral.agentUserId` / `User.franchiseId` into Franchise once (script + verification), then matrimony reads from Franchise.
- Tests: AGENT share credited to the attributed agent; no attribution → AGENT share per plan remainder rule (not unassigned); tenant isolation.

### Step 7 (P1): richer posting contract + franchise account (D5)
- **Wallet:** party lines carry `partyType` + `partyId` (USER, FRANCHISE, PLATFORM, TAX, PROVIDER, …) and the request carries `eventType`; new account type `FRANCHISE_EARNINGS` (owner type FRANCHISE) created on first posting; Flyway migration; `/internal/sales` documented in `WALLET_API_CONTRACT.md`.
- **Franchise:** sends OWNER share as `FRANCHISE:<franchiseId>` instead of the owner's user id.
- Tenant mandatory on `/internal/franchise-commissions` and `/internal/ride-settlements` (no default fallback) until they are retired.

### Step 8 (P1): PENDING → SETTLED (D7)
- **Wallet:** journal `settlement_status` (PENDING, SETTLED, CANCELLED) + `settled_at`; earnings from a PENDING journal sit in a `*_PENDING` account and move to the payable account on settlement; settlement triggered by Payment capture (gateway), cash handover (cash), immediately for WALLET/OFFLINE; a nightly job lists PENDING older than N days.
- Payouts may only draw settled balances.

### Step 9 (P1): agent and franchise payouts
- **Wallet:** payout requests for AGENT_EARNINGS and FRANCHISE_EARNINGS with maker-checker through Rider_WorkflowService (threshold configurable, default on), bank details from the franchise/agent profile, PAYOUT_CLEARING journal, returns.
- **Franchise:** payout rules (V3) provide limits/schedule only; its own `payout_request` balance checks move to Wallet.

### Step 10 (P2): remove duplicated ledger and commission logic
- Wallet: delete `commission_rule`, `CommissionCalculator`, `planCommission`/`postTriggeredCommission`, `AgentCommissionPolicy` and their admin endpoints/privileges (data kept read-only in a dated archive table).
- Franchise: stop writing balances to its `ledger_entry` once every vertical posts through the sales journal; keep it as an append-only *split log*; statements and "my earnings" read Wallet (R-12). `agent_wallet_allocation` keeps computing the amount; Wallet alone moves money.
- Ride, Payment, DriverEarnings: delete the 10% / 20% / 10% fallbacks; use the stored central split, retry when unavailable.

### Step 11 (P2): reliability and access
- Franchise → Wallet posting through a DB outbox (retry with backoff, idempotent on eventId) so a Wallet outage no longer fails the app's call.
- Reconciliation: nightly Franchise split log vs Wallet SALE journals (counts and sums per day, per vertical) feeding the existing ledger-check screen.
- Privilege fixes: add `WALLET_AGENT_CUSTOMER_STATEMENT_READ` (+ months), exact entries for the rule `/summary` paths, fix privilege 899 operation; `PrivilegeCatalogConventionsTest` passes.

### Step 12 (P2/P3): remaining verticals and clean-up
- **Royal Food:** publish `FOOD_ORDER_DELIVERED` with eventId, gross, app code, city/pickup point, customer, restaurant (provider) to Franchise `/internal/ledger/postings`; drop the local `platformFee` computation.
- **Best Purchase:** no service exists; define the event contract (`PURCHASE_COMPLETED`) only.
- Docs: fix the stale README and design sections listed in the audit; delete the seven superseded remote branches after a final check.

## Rough effort (one engineer)
Step 1: 2–3 days · Steps 2–4: 1–1.5 weeks · Steps 5–7: 1.5–2 weeks · Steps 8–9: 2 weeks · Steps 10–12: 2 weeks.
Steps 1–4 fix the reported bug and the money risk and can ship first.

---

## Build contract (development started 2026-11-09, branch feat/franchise-ledger)

Decisions D1–D7: the recommended defaults above were taken (owner instruction: "do end-to-end development as per prompt").

### Reserved numbers (never reuse; each wave/agent uses only its own range)
| Area | Wave 1 agent | Flyway versions | privilegeIds |
|---|---|---|---|
| Money fix (step 1) | A | none expected | none |
| Linking (steps 2–4) | B | Franchise V25 (first V22), Ride V21, Config V13 | 1192–1196 reserved; shipped as 1242–1243 (renumbered at the merge with master) |
| Event catalog + attribution (steps 5–6) | C | Franchise V26 (event_type), V27 (customer_attribution), matrimony V56 | 1197–1206 reserved; shipped as 1244–1246 |
| Wallet: party lines, franchise account, settlement, payouts (steps 7 wallet side, 8, 9) | D | Wallet V18, V19, V20 | 1207–1220 reserved; shipped as 1247–1257 |
| Wave 2 (steps 7 franchise side, 10–12) | E… | Franchise V25+, Wallet V21+, others next free | 1221+ |
| Step 7 franchise side, place rule, outbox | I | Franchise V28 (`sale_posting_outbox`, first V25) | 1236–1239 reserved, none used |

### Interfaces between agents
- **Posting status (A):** Franchise `/internal/ledger/postings` answers `SALE_BOOKED`, `SALE_REVERSED`, `ORGANIZATION_SALE`, commission statuses, and new `SALES_JOURNAL_DISABLED` (when a request carries `payment` but the journal is off). Ride/matrimony complete a sale only on `SALE_BOOKED` when they sent `payment`.
- **Outbox (I, step 11):** when Wallet cannot be reached a paid posting answers **`SALE_QUEUED`**: the ledger entries are stored and the sale waits in `sale_posting_outbox` (Franchise V28) for `SaleOutboxRelayJob` (DB lease, backoff 30 s doubling to 30 min). `SALE_QUEUED` is NOT booked: callers keep the sale unpaid and repeat the posting, which answers `SALE_BOOKED` once Wallet has it (Wallet is idempotent on `sale:<eventId>`). Ride, matrimony and Royal Food already retry everything but `SALE_BOOKED` (verified, no change). Details: Rider_FranchiseService/README.md "Paid sales and the sales journal".
- **Locate (B):** Franchise `GET /api/v1/franchise/internal/places/locate?lat=&lng=` (service token, tenant from token/header) → `{locationId, type, name, path:[ids up to root]}` or 404. `GET /internal/operator` gains optional `lat`,`lng` (most specific place wins; `locationId` stays as fallback).
- **Event catalog (C):** table `event_type(code PK per tenant-or-shared, application_code, description, location_based, active)`; `GET /api/v1/franchise/event-types` (list) and admin create/update; `location_based` drives B's "place mandatory" rule (B reads it through `EventTypeCatalog.isLocationBased(applicationCode)`; until C lands B uses a constant set {BESTRIDE_RIDER_APP, FOOD_DELIVER_APP}).
- **Attribution (C):** table `customer_attribution(tenant_id, application_code, customer_user_id, franchise_id, agent_user_id, referrer_user_id, source, attributed_at)` unique (tenant, application, customer); internal `PUT /api/v1/franchise/internal/attributions` and `GET /internal/attributions?application=&customer=`; postings accept `customerUserId` and fill AGENT/REFERRER from it when the caller sent none.
- **Wallet sale request v2 (D):** `POST /api/v1/wallet/internal/sales` accepts optional `eventType` and per share `partyType` (USER | FRANCHISE | PLATFORM | TAX | PROVIDER | AGENT) + `partyId`; old `{party, userId}` still accepted. `partyType=FRANCHISE` books to account type `FRANCHISE_EARNINGS` (owner type FRANCHISE, created on first use). Journals gain `settlement_status` PENDING/SETTLED/CANCELLED: source WALLET/OFFLINE → SETTLED at once; GATEWAY/CASH → PENDING until `POST /internal/sales/{eventId}/settle` (Payment capture / cash handover). Payouts draw only settled balances; agent/franchise payout requests go through Workflow maker-checker.
