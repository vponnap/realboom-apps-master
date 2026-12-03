# RealBoom Wallet & Ledger Service: Design

Status: **BUILT, not yet committed or deployed** (2026-10-13). §16 lists what is built, how it was tested, and what is still open. §13 records the decisions taken.
Date: 2026-10-13
Service: `Rider_WalletService` (Spring Boot, port 9121). Web: `realboom-wallet-web`.

**Core rule (decided 2026-10-13):** the wallet is the **only** source of credits and debits for every customer and agent. Matrimony credit packs and matrimony credit counters are discontinued (§9.3).

---

## 1. Purpose

RealBoom runs several apps: Matrimony, BestRide (Ride), Food, and future ones. All of them share one Rider_UAM identity, so a user has a single user id and password across the apps they are granted. This service gives that one identity **one credit wallet that every app can use**:

- An agent working in any app loads credits into a customer's wallet. Example: a Matrimony agent loads 10,000 credits.
- The customer then sees **10,000 credits in every app** and can spend them in any app (Ride, Food, Matrimony).
- Every movement is recorded in a **double-entry ledger** with the app dimension on every line. The ledger answers:
  - which app credits came from, and through which agent
  - which app consumed them
  - which agent brought which customer, and what the agent earned
  - the system-level position: credits outstanding, per-app revenue, agent commission, and inter-app settlement.
- The wallet is found by **user id only**: the UAM `sub` claim of whoever is logged in. The apps never send a user id for the self-service calls.

Web scope: one standalone web app, `realboom-wallet-web`, for **agents** and **admins/ops** only (§12). The customer apps (Flutter, matrimony-web-customer) already show wallet history and call the customer APIs in §7.1. No customer web screens are built.

## 2. What exists today (and why a new service)

| Where | What it has | Gap for this requirement |
|---|---|---|
| `Rider_PaymentService` `wallet/` | INR wallet: `wallet_accounts` (row lock only), `wallet_transactions` (single-entry, CREDIT/DEBIT, `idempotencyKey`), gateway top-up sessions | Single-entry. No app dimension, no agent, no system accounts. Ride-only. |
| `matrimonial-api` credits | `credit_balances` (int counter, no `@Version`, lost-update race in `consumeOne`), `credit_grants`, `credit_packs` | Matrimony-only, typed credits (CONTACT_REVEAL, …), no ledger |
| `matrimonial-api` referrals | `referrals.agentUserId`, `rewardCredits` set by `ReferralRewardService` | **Agent rewards are recorded but never paid into any balance** |
| `Rider_CustomerService` | unmapped legacy `customers.wallet_balance`; corporate `credit_limit/used_credit` | Running totals only |
| `food-delivery-platform` | coupons/offers, payments | No wallet. **Own auth, not on UAM** (see §13 Q5) |
| `Rider_UAM` | One identity (`sub`), `apps` claim, application-access grants, `tenantId`; roles incl. `AGENT`/`ASSOCIATE` (granted, not built-in) | No wallet, no referral link |

No double-entry ledger exists anywhere in the platform. Changing PaymentService's ride-only INR wallet into a multi-app, multi-party ledger would break its money-safety work (PAY-01/02/03 fixes). So this is a **new service** that owns cross-app credits. PaymentService stays the owner of real-money gateway calls (§9.2).

## 3. Concepts

| Term | Meaning |
|---|---|
| **App** | A UAM application code (`MATRIMONY`, `BESTRIDE`, `FOOD`, …). Taken from the UAM `application` module, never invented locally. Every journal and ledger line carries one. |
| **Credit** | The wallet unit. Integer-like but stored as `NUMERIC(18,2)` so fractional pricing works. Its INR value is configuration (`railcab.wallet.credit-inr-value`, default 1.00), not a constant (§13 Q1). |
| **Account** | A ledger account with an owner: `CUSTOMER`, `AGENT` or `SYSTEM`. |
| **Journal** | One business transaction (agent load, consume, refund, …). It is made of 2 or more **entries** whose debits equal their credits. Immutable once posted. |
| **Entry** | One line: account, DEBIT or CREDIT, amount, app code, balance-after. |
| **Lot** | A batch of credits that landed in a customer wallet from one source (app, agent, journal). Consumption draws lots down FIFO, which tells us *whose* credits were spent in *which* app. |
| **Hold** | A reservation of credits for a consumption whose final amount is not known yet (a ride fare). Captured or released later. |
| **Agent link** | "This customer was brought by this agent, in this app". It drives agent earnings. |

### 3.1 "Debit ledger and credit ledger per app"

The requirement says every customer and every agent has, for every app, one debit ledger and one credit ledger. In double-entry terms:

- Each party has **one pooled account per account type**. This is why the balance is the same in every app.
- Every entry is tagged with `app_code`.
- So the "credit ledger for app X" = that account's CREDIT entries where `app_code = X`, and the "debit ledger for app X" = its DEBIT entries where `app_code = X`.

These per-app views are served from indexed queries and a maintained per-app summary table (§5.8). They are not separate accounts. Separate per-app accounts would make cross-app spending go negative per app, because credits loaded from Matrimony and spent in Ride would leave the Ride account below zero.

## 4. Accounts (chart of accounts)

The normal side is the side that increases the balance. Customer and agent balances are platform **liabilities** (normal side CREDIT).

| Account type | Owner | Per-app? | Normal side | What it holds |
|---|---|---|---|---|
| `CUSTOMER_WALLET` | customer userId | no (pooled) | CREDIT | Spendable credits |
| `CUSTOMER_HELD` | customer userId | no | CREDIT | Credits reserved by open holds |
| `AGENT_FLOAT` | agent userId | no | CREDIT | Credits the agent can load into customers |
| `AGENT_EARNINGS` | agent userId | no | CREDIT | What the agent has earned and not been paid out: AGENT shares of sales sent as `partyType=AGENT` (and the old, disabled wallet commission). Payable, not spendable (no lots); payouts draw only this settled balance (§16.5) |
| `SYS_ISSUANCE` | SYSTEM | yes | DEBIT | Credits created by the platform (grants, promos, admin float top-ups). Contra to the liabilities. |
| `SYS_PURCHASE_CLEARING` | SYSTEM | yes | DEBIT | Credits bought with real money through PaymentService |
| `SYS_APP_REVENUE` | SYSTEM | yes | CREDIT | Credits consumed in that app (the app's revenue in credits) |
| `SYS_COMMISSION_EXPENSE` | SYSTEM | yes | DEBIT | Agent commission paid, per app the commission arose in |
| `SYS_EXPIRED` | SYSTEM | yes | CREDIT | Credits expired from lots (only if expiry is enabled, §13 Q3) |
| `SYS_ADJUSTMENT` | SYSTEM | no | DEBIT | Manual corrections by admins |
| `COLLECTOR_CASH` | staff userId (AGENT owner) | no | DEBIT | Fees a staff member collected offline and has not handed over |
| `SYS_CASH_RECEIVED`, `SYS_WRITE_OFF` | SYSTEM | yes | DEBIT | Collected cash the organization received / accepted as lost |
| `SYS_OPENING_BALANCE`, `SYS_REFUND_CLEARING`, `SYS_FRANCHISE_ALLOCATION` | SYSTEM | yes | DEBIT | Balances carried over; refunds credited to the wallet; franchise agent allocations |
| `DRIVER_EARNINGS` | driver userId (CUSTOMER owner) | no | CREDIT | A provider's ride/sale earnings not yet paid out (no lots) |
| `DRIVER_DUES` | driver userId (CUSTOMER owner) | no | DEBIT | Fees a provider owes for cash sales; recovered from the next earnings first |
| `SYS_GATEWAY_CLEARING` | SYSTEM | yes | DEBIT | Money received through the payment gateway, before it is shared out |
| `SYS_PAYOUT_CLEARING` | SYSTEM | yes | CREDIT | Driver, agent and franchise payouts sent to the bank (a return comes back out of it) |
| `SYS_SALES` | SYSTEM | yes | CREDIT | Every SALE passes through it (balance always zero); its entries are the app's sales turnover |
| `SYS_TAX_PAYABLE`, `SYS_CUSTOMER_POOL`, `SYS_UNASSIGNED_SHARES` | SYSTEM | yes | CREDIT | Tax share; customer-pool share; shares booked to a role with no party id |
| `SYS_OFFLINE_SALES` | SYSTEM | yes | DEBIT | Sales paid in cash to staff and recorded by hand, until handed over |
| `FRANCHISE_EARNINGS` | **franchise id** (owner type `FRANCHISE`, V18) | no | CREDIT | What a franchise has earned (its OWNER share, `partyType=FRANCHISE`, docs/FRANCHISE_PLAN.md D5) and not been paid out. Created on the first posting, one per franchise per organization. Payable to the franchise's bank, not to the owner's personal wallet |
| `CUSTOMER_WALLET_PENDING`, `AGENT_EARNINGS_PENDING`, `FRANCHISE_EARNINGS_PENDING`, `DRIVER_EARNINGS_PENDING` | same owner as the twin | no | CREDIT | **Pending twins** (V19): the earnings shares of a gateway or cash sale whose money has not arrived. A `SALE_SETTLEMENT` journal moves them to the twin (`CUSTOMER_WALLET` with a new lot, `AGENT_EARNINGS`, `FRANCHISE_EARNINGS`, `DRIVER_EARNINGS` after dues); cancelling the sale reverses them. Never spent, never paid out |

Invariants, checked by the reconciliation job (§8.4):
- For every journal, sum of DEBIT entries = sum of CREDIT entries.
- `account.balance` = sum of its entries with signs applied.
- Platform-wide, all debits equal all credits.
- Customer, agent and franchise accounts never go below zero, unless the agent float has a credit limit (§13 Q2).
- Every pending account holds exactly what the sales still `PENDING` parked in it (check `PENDING_SETTLEMENT`, V19).

**Why pending twins (and not a pending sub-balance or one system clearing account).** Each party account that can receive a sale
share has a pending twin of the same owner. A gateway or cash sale credits the twin; settling it is one ordinary journal (Dr twin /
Cr payable account). This keeps three properties with no special cases: (1) the payable balance *is* the settled balance, so "a
payout draws only settled money" is enforced by the normal non-negative floor of the account and needs no extra arithmetic; (2)
every person's pending money is visible per owner ("my pending earnings") without reading journals; (3) the ledger stays
append-only and balanced, and the reconciliation job can prove that the twins hold exactly what the PENDING sales parked. A single
`SYS_PENDING` clearing account would hide who is owed what, and a sub-balance column on the account would be a balance that no
entry explains.

## 5. Data model (PostgreSQL)

**Persistence: Postgres only.** The reference services run dual Mongo/Postgres, but a ledger needs:
- multi-row ACID transactions
- `SELECT … FOR UPDATE` row locks
- `CHECK` and unique constraints as the last line of defence for money.

Mongo would need replica-set transactions and gives none of these constraints. The persistence port is still defined in `domain`, so an adapter could be added later. **This needs your sign-off (§13 Q6).**

Flyway migrations live in `src/main/resources/db/migration/V{n}__*.sql`. The database is `rider_wallet`, added to `infra/postgres/init/01-create-service-databases.sql`.

### 5.1 `wallet_app`
Local registry of apps allowed to use the wallet. `app_code` is the PK and matches the UAM application code. Other columns: `display_name`, `enabled`, `can_issue` (agents and purchases can add credits from it), `can_consume`, `created_at`, `updated_at`, `version`.

### 5.2 `ledger_account`
| Column | Type | Notes |
|---|---|---|
| id | UUID PK | |
| account_no | VARCHAR(32) UNIQUE | Human-readable, e.g. `CW-<shortId>`, `SYS-REV-BESTRIDE` |
| owner_type | VARCHAR(16) | CUSTOMER / AGENT / SYSTEM |
| owner_id | VARCHAR(64) | UAM `sub`, or `SYSTEM` |
| account_type | VARCHAR(32) | §4 |
| app_code | VARCHAR(32) NULL | Set only for per-app SYSTEM accounts |
| tenant_id | VARCHAR(64) | From the token. All queries are tenant-scoped. |
| normal_side | VARCHAR(6) | DEBIT / CREDIT |
| balance | NUMERIC(18,2) | Cached, updated in the posting transaction |
| credit_limit | NUMERIC(18,2) DEFAULT 0 | Agents only (§13 Q2) |
| status | VARCHAR(16) | ACTIVE / FROZEN / CLOSED |
| version | BIGINT | `@Version` optimistic lock |
| created_at, updated_at | TIMESTAMPTZ | |

Unique key: `(tenant_id, owner_type, owner_id, account_type, COALESCE(app_code,''))`. Customer accounts are created lazily on the first credit or the first balance read.

### 5.3 `journal`
| Column | Notes |
|---|---|
| id UUID PK | |
| journal_type | AGENT_LOAD, ADMIN_GRANT, PURCHASE, CONSUME, HOLD, HOLD_CAPTURE, HOLD_RELEASE, REFUND, AGENT_FLOAT_TOPUP, AGENT_COMMISSION, AGENT_EARNINGS_PAYOUT, EXPIRY, ADJUSTMENT, REVERSAL |
| idempotency_key | UNIQUE per `(tenant_id, idempotency_key)`. Required on every write. |
| request_hash | SHA-256 of the canonical request. A replay with the same key but a different body returns `409 IDEMPOTENCY_CONFLICT`. |
| app_code | The app the action happened in |
| initiated_by_user_id, initiated_by_role | From the token (agent, admin, or `SERVICE:<name>`) |
| subject_user_id | The customer or agent whose wallet is affected |
| reference_type, reference_id | e.g. `RIDE`/rideId, `MATRIMONY_CONTACT_REVEAL`/profileId, `FOOD_ORDER`/orderId, `PAYMENT`/paymentId |
| status | POSTED / REVERSED |
| reversal_of_journal_id | For REVERSAL |
| correlation_id | From `X-Correlation-Id` |
| description, metadata JSONB | Metadata is never displayed raw and must hold no secrets |
| posted_at | Instant, from an injected `Clock` |

### 5.4 `ledger_entry` (append-only)
id, journal_id FK, account_id FK, direction (DEBIT/CREDIT), amount `NUMERIC(18,2) CHECK (amount > 0)`, app_code, balance_after, posted_at.

Indexes:
- `(account_id, posted_at DESC)`
- `(account_id, app_code, direction, posted_at DESC)` for the per-app debit/credit ledgers
- `(journal_id)`

There is no UPDATE or DELETE path. A DB trigger rejects UPDATE and DELETE, and corrections are made only through REVERSAL journals.

### 5.5 `credit_lot`
id, customer_account_id, source_journal_id, source_app_code, source_type (AGENT_LOAD / PURCHASE / ADMIN_GRANT / REFUND / PROMO), source_agent_id NULL, original_amount, remaining_amount `CHECK (>= 0)`, expires_at NULL, version, created_at.

Index: `(customer_account_id, remaining_amount > 0, created_at)` for FIFO.

### 5.6 `lot_allocation`
id, consume_journal_id, lot_id, amount, consuming_app_code, created_at. This answers "Ride consumed 500 of the credits that Matrimony agent A loaded", which is the basis of inter-app settlement (§7.3, §10).

### 5.7 `wallet_hold`
id, customer_account_id, app_code, reference_type, reference_id, amount, captured_amount, status (OPEN / CAPTURED / RELEASED / EXPIRED), expires_at, hold_journal_id, close_journal_id, version, created_at.

Holds expire by a scheduled job under `SchedulerLock`, which releases them.

### 5.8 `app_ledger_summary` (projection)
`(account_id, app_code)` PK, total_credit, total_debit, last_entry_at, version. It is updated in the same transaction as the posting and powers the per-app debit/credit view without scanning entries.

### 5.9 `agent_customer_link`
id, tenant_id, customer_user_id, agent_user_id, app_code (where the link was made), source (MATRIMONY_REFERRAL / AGENT_CREATED_CUSTOMER / AGENT_LOAD / ADMIN), status (ACTIVE / ENDED), linked_at, ended_at, ended_by.

There is at most one ACTIVE link per customer (partial unique index), so an attribution conflict cannot arise silently (§13 Q7).

### 5.10 `commission_rule_archive` (read-only since V22, 2026-11-10)
The wallet holds no commission logic: commission is computed by Rider_FranchiseService, which asks the wallet to book the result (sale journal, `/internal/franchise-commissions`, `/internal/franchise-agent-allocations`). The old agent-commission engine (`commission_rule`, its calculator and `/admin/commission-rules`) was removed; its rules are kept read-only in `commission_rule_archive` (a trigger refuses every write). AGENT_COMMISSION journals posted before then keep a snapshot of their rule in the journal metadata and stay readable and reversible.

### 5.11 Infrastructure tables
- `wallet_outbox`: domain events, relayed under `SchedulerLock`, same pattern as `Rider_ConfigService/outbox`.
- `scheduler_lock`: the reference `JdbcSchedulerLock`.
- `reconciliation_run`: id, started_at, finished_at, status, mismatches JSONB.

## 6. Posting rules (journals)

Notation: `Dr` = debit, `Cr` = credit. `app` = the journal's app.

| Journal | Entries | Lots |
|---|---|---|
| **AGENT_FLOAT_TOPUP** (admin gives agent credits to distribute) | Dr `SYS_ISSUANCE[app]` / Cr `AGENT_FLOAT` | |
| **AGENT_LOAD** (agent loads 10,000 into customer from Matrimony) | Dr `AGENT_FLOAT` 10,000 / Cr `CUSTOMER_WALLET` 10,000 (app=MATRIMONY) | New lot: source_app=MATRIMONY, agent=A |
| **ADMIN_GRANT** / promo | Dr `SYS_ISSUANCE[app]` / Cr `CUSTOMER_WALLET` | New lot |
| **PURCHASE** (customer buys credits with money, §9.2) | Dr `SYS_PURCHASE_CLEARING[app]` / Cr `CUSTOMER_WALLET` | New lot |
| **CONSUME** (customer spends 500 in Ride) | Dr `CUSTOMER_WALLET` 500 / Cr `SYS_APP_REVENUE[BESTRIDE]` 500 | FIFO draw → `lot_allocation` rows |
| **HOLD** | Dr `CUSTOMER_WALLET` / Cr `CUSTOMER_HELD` | Lots reserved (allocation status `HELD`) |
| **HOLD_CAPTURE** (amount ≤ held) | Dr `CUSTOMER_HELD` captured / Cr `SYS_APP_REVENUE[app]`; remainder Dr `CUSTOMER_HELD` / Cr `CUSTOMER_WALLET` | Captured part allocated, rest returned to its lots |
| **HOLD_RELEASE** | Dr `CUSTOMER_HELD` / Cr `CUSTOMER_WALLET` | Lots restored |
| **REFUND** (of a consume) | Dr `SYS_APP_REVENUE[app]` / Cr `CUSTOMER_WALLET` | Restores the original lots it drew from (by allocation), capped at the original amount |
| **AGENT_COMMISSION** (historic only: no longer posted since 2026-11-10) | Dr `SYS_COMMISSION_EXPENSE[app]` / Cr `AGENT_EARNINGS` | Old journals stay readable; reversing a CONSUME still reverses its old commission journal |
| **AGENT_EARNINGS_PAYOUT** | Dr `AGENT_EARNINGS` / Cr `SYS_PURCHASE_CLEARING` (cash out) or Cr `AGENT_FLOAT` (convert to float) | §13 Q4 |
| **EXPIRY** | Dr `CUSTOMER_WALLET` / Cr `SYS_EXPIRED[lot.source_app]` | Lot remaining → 0 |
| **ADJUSTMENT** | Dr/Cr `SYS_ADJUSTMENT` against the target account | Positive adds a lot; negative draws FIFO |
| **FRANCHISE_AGENT_ALLOCATION** (an agent joins a franchise: the amount Rider_FranchiseService computed, see its README) | Dr `SYS_FRANCHISE_ALLOCATION[app]` / Cr `CUSTOMER_WALLET` (the agent's one central wallet) | New lot (source FRANCHISE_AGENT_ALLOCATION); one per membership (V14) |
| **REVERSAL** | Mirror of the original entries. The original is marked REVERSED. | Lots and allocations restored |

The **app code on an old AGENT_COMMISSION journal** is the app where the customer spent (or bought).

## 7. API

Conventions follow the reference services:
- base `/api/v1/wallet`, `CommonResponseObject` envelope, `GlobalExceptionHandler`
- `X-Correlation-Id` forwarded
- identity from the UAM JWT (`sub`, `roles`, `apps`, `tenantId`) via `CurrentUser.require()`, never from the body
- list endpoints are paginated (default 20, max 100), stable sort `posted_at DESC, id DESC`
- every write needs an `Idempotency-Key` header
- money fields are strings in JSON (`"10000.00"`) to avoid float drift in clients.

### 7.1 Customer (self-service, any app; customer apps already have the UI)
| Method | Path | Purpose |
|---|---|---|
| GET | `/api/v1/wallet/me` | Balance, held amount, and per-app breakdown (credited from / consumed in each app) |
| GET | `/api/v1/wallet/me/transactions?app=&direction=&type=&from=&to=&page=&size=` | History. `app` filters the per-app ledger. |
| GET | `/api/v1/wallet/me/transactions/{journalId}` | One transaction with its lots and allocations ("paid from credits loaded by …") |

The caller's app (the `X-Application-Code` header, which must be present in the token's `apps` claim) is used only to default the `app` filter. It never limits the balance.

### 7.2 Agent
| Method | Path | Purpose |
|---|---|---|
| GET | `/api/v1/wallet/agent/me` | Float balance, credit limit, earnings balance, per-app totals |
| GET | `/api/v1/wallet/agent/me/transactions` | Float and earnings ledger |
| POST | `/api/v1/wallet/agent/loads` | Body `{customerUserId, amount, appCode, note}`. Loads credits from float into a customer. Validates: customer exists in UAM (ResilientCaller GET), agent holds `appCode` in `apps`, amount ≤ float + limit, per-load and daily caps (config). Creates an agent link if the customer has none (§13 Q7). |
| GET | `/api/v1/wallet/agent/me/customers` | Linked customers, with lifetime loaded/consumed and the commission they generated |
| GET | `/api/v1/wallet/agent/me/earnings?app=&from=&to=` | Commission entries per app |
| GET | `/api/v1/wallet/agent/customers/lookup?q=` | Find a customer by phone or email to load. Returns masked contact details and the userId only. |

### 7.3 Admin / ops
| Method | Path | Purpose |
|---|---|---|
| GET | `/api/v1/wallet/admin/overview` | System position: outstanding customer credits, agent float, earnings owed, per-app issued/consumed/revenue |
| GET | `/api/v1/wallet/admin/accounts?ownerType=&ownerId=&type=&status=` | Account search |
| GET | `/api/v1/wallet/admin/accounts/{accountId}/entries?app=&direction=` | Per-app debit/credit ledger for any account |
| GET | `/api/v1/wallet/admin/users/{userId}/wallet` | Customer or agent view by userId |
| GET | `/api/v1/wallet/admin/journals?type=&app=&user=&agent=&from=&to=` | Journal explorer |
| GET | `/api/v1/wallet/admin/journals/{journalId}` | Journal, entries, lots, allocations |
| POST | `/api/v1/wallet/admin/grants` | Grant credits to a customer (reason required) |
| POST | `/api/v1/wallet/admin/agents/{agentUserId}/float-topups` | Give an agent float |
| PUT | `/api/v1/wallet/admin/agents/{agentUserId}/credit-limit` | Set an agent's credit limit |
| POST | `/api/v1/wallet/admin/adjustments` | Manual adjustment (reason required; a second approver above a threshold, §13 Q8) |
| POST | `/api/v1/wallet/admin/journals/{journalId}/reverse` | Reverse a journal (reason required) |
| PUT | `/api/v1/wallet/admin/accounts/{accountId}/status` | Freeze or unfreeze |
| — | `/api/v1/wallet/admin/commission-rules` | Removed 2026-11-10 (no commission logic in the wallet) |
| GET/PUT | `/api/v1/wallet/admin/apps[/{appCode}]` | Enable or disable an app for issue/consume |
| GET/PUT | `/api/v1/wallet/admin/agent-links?customer=&agent=` / `/{linkId}` | View or reassign agent links |
| GET | `/api/v1/wallet/admin/reports/app-summary?from=&to=` | Per app: issued, purchased, consumed, refunded, commission |
| GET | `/api/v1/wallet/admin/reports/inter-app-settlement?from=&to=` | Matrix: source app (lot) × consuming app (allocation) |
| GET | `/api/v1/wallet/admin/reconciliation/runs` | Reconciliation results |

### 7.4 Internal (service token, `/api/v1/wallet/internal/**`; used by app backends)
| Method | Path | Caller |
|---|---|---|
| GET | `/internal/users/{userId}/balance` | Any app backend, before offering "pay with credits" |
| POST | `/internal/consume` | Matrimony (contact reveal / boost), Food (order) |
| POST | `/internal/holds` · `/internal/holds/{holdId}/capture` · `/release` | Ride (fare at booking, capture at trip end) |
| POST | `/internal/refunds` | Any app, referencing the original consume journal or hold |
| POST | `/internal/purchases` | PaymentService, after a verified gateway payment (§9.2) |
| POST | `/internal/agent-links` | Matrimony (referral, agent-created customer), Onboarding (`referralCode`) |
| POST | `/internal/agent-activations` | Kept for old callers: validates and answers null (no wallet commission) |
| POST | `/internal/grants` | App rewards, e.g. a matrimony referral reward (ADMIN_GRANT journal, initiated by SERVICE) |

Every internal write takes `appCode`, `userId`, `amount`, `referenceType`, `referenceId` and an `Idempotency-Key`. A retry with the same key returns the original journal, with `replayed: true`.

Errors (`errorCode`): `INSUFFICIENT_BALANCE`, `ACCOUNT_FROZEN`, `APP_NOT_ENABLED`, `APP_NOT_GRANTED`, `IDEMPOTENCY_CONFLICT`, `HOLD_NOT_OPEN`, `LIMIT_EXCEEDED`, `CUSTOMER_NOT_FOUND`, `BUSY` (409, see 8.1), `DOWNSTREAM_UNAVAILABLE` (503).

## 8. Correctness, concurrency, security

### 8.1 Posting algorithm
1. Validate the request at the edge (`@Valid`).
2. Look up the idempotency key. If it is found and the hash matches, return the stored journal. If the hash differs, return 409.
3. Short transaction:
   - `SELECT … FOR UPDATE` the affected accounts in **ascending id order** (no deadlocks)
   - check the balance or limit
   - insert the journal and entries
   - update the cached balances (`@Version`)
   - update lots and allocations, and the `app_ledger_summary`
   - run commission (if any)
   - write the outbox row.
4. No HTTP call inside the transaction. The UAM customer lookup happens before step 3.
5. Bounded lock wait: the transaction sets Postgres `lock_timeout` (transaction-local, `set_config('lock_timeout', ..., true)`, before each account lock) from `railcab.wallet.posting.lock-timeout` (env `WALLET_LOCK_TIMEOUT`, default `5s`, between 1ms and 5 minutes). If another request holds an account lock longer, Postgres raises SQLSTATE `55P03`, the transaction rolls back (nothing is posted) and the call fails with `409 BUSY` ("Another request for this account is being processed, please retry shortly"). The service never retries it; the caller retries with the same `Idempotency-Key`, which is safe because nothing was stored. BUSY is 409 (not 503) because it is a refusal of this one request, like `IDEMPOTENCY_CONFLICT`, and a 503 would count against the gateway circuit breaker (`rider-wallet-cb`) for what is only contention on one account. Deadlocks (40P01) are not lock timeouts and keep the generic concurrent-change answer.

### 8.2 Money and time
Use `BigDecimal` scale 2 with `RoundingMode.HALF_EVEN` (commission rounding) everywhere. Use `Instant` and an injected `Clock`. No `double`, no `LocalDateTime.now()`.

### 8.3 Authorization
- Privilege-based at the gateway (§11). The service also enforces ownership:
  - customer endpoints use only `sub`
  - agent endpoints require the `AGENT`/`ASSOCIATE` role. UAM resolves agents to userType=OPS, so check `roles`, not userType.
  - an agent can load only for an app in their `apps` claim.
- Tenant-scoped: every query filters on the token's `tenantId`.
- Internal endpoints accept only `X-Rider-Service-Token` or a `SERVICE`-role JWT (`ServiceAuthenticationFilter`, as in AuditService). The service token is rejected on user APIs.

### 8.4 Reconciliation job
A nightly job runs under `SchedulerLock`. It recomputes each account's balance from entries, checks journal balance and the platform-wide debit = credit total, and checks that lot remainders sum to the wallet balance. It writes a `reconciliation_run` and emits an alert event through NMS on any mismatch. It never auto-corrects.

### 8.5 Limits (`@ConfigurationProperties railcab.wallet.*`)
Max per load, max daily load per agent, max per consume, hold TTL, and expiry policy. These values are config, not constants.

### 8.6 Data protection
No secrets are stored here. Phone and email are masked in logs and in the agent lookup response.

## 9. Integrations

### 9.1 Rider_UAM
- Identity and app claims come from the shared `JWT_SECRET` (as in the other services).
- Customer existence and lookup go through UAM internal user lookup via `Rider_ResilientClient` (`ResilientCaller`, timeouts, circuit breaker, retry only on GET). If UAM is down, the result is `DownstreamUnavailableException` (503), never "customer not found".
- The `AGENT` role must exist and be granted in UAM. App access stays the existing `ApplicationAccess` grants.

### 9.2 Rider_PaymentService (real money)
- Credits bought with money: the customer app starts a gateway checkout through PaymentService (its top-up flow, extended with `purpose=WALLET_CREDITS`). After verification by webhook or poll, PaymentService calls `POST /internal/purchases` with idempotency key `PURCHASE:<paymentId>`. **The payment must not be lost**, so PaymentService writes this through its existing `DurableEventOutbox`.
- PaymentService keeps recording the gateway outcome, reference and failure reason against the payment (CLAUDE.md audit rule). The wallet service never calls a gateway.
- Ride paying with credits: either Ride calls the wallet holds directly, or PaymentService adds a `REALBOOM_CREDITS` payment method that calls the wallet. **Decision: §13 Q9.**
- The existing PaymentService INR wallet stays as it is until §13 Q1 decides whether it is merged or retired.

### 9.3 matrimonial-api (built: wallet only)
Matrimony no longer has credits of its own. The wallet is the only balance.
- **Charges:** contact reveal, extra interest and profile boost each call `POST /internal/consume` with `appCode=MATRIMONY` and the acting user's id (matrimony user id = UAM `sub`).
  - **Prices** come from config: `WALLET_PRICE_CONTACT_REVEAL`, `WALLET_PRICE_EXTRA_INTEREST` and `WALLET_PRICE_PROFILE_BOOST`. Each defaults to 10.00, because there were no seeded packs to derive prices from; confirm the real prices.
  - **Idempotency keys:**
    - contact reveal: `MATRIMONY:CONTACT_REVEAL:<userId>:<targetProfileId>`; "already revealed" and subscribers aren't charged;
    - extra interest: `MATRIMONY:EXTRA_INTEREST:<userId>:<receiverProfileId>:<UTC date>`;
    - profile boost: `MATRIMONY:PROFILE_BOOST:<userId>:<boost updatedAt ms>`.
  - **Order:** charge first, then write the benefit. If the write fails, refund best-effort with `/internal/refunds` (key `<key>:REFUND`).
  - **Errors:** wallet `INSUFFICIENT_BALANCE` becomes matrimony `INSUFFICIENT_CREDITS` (409). An outage becomes `WALLET_UNAVAILABLE` (503), never success.
- **Credit packs discontinued:** `GET /api/credit-packs`, `/api/credits/purchase/{packId}`, `/api/credits/confirm/{id}`, `/api/credits/me`, `/api/ops/credit-packs/**` and the ops manual grant `POST /api/ops/customers/{id}/credits` return **410 `CREDIT_PACKS_DISCONTINUED`**. The routes and privilege entries stay, so the catalog stays consistent. Old tables are kept for history, with no new writes.
- **Rewards:**
  - A referring customer gets a wallet grant (`/internal/grants`, key `MATRIMONY:REFERRAL:<referralId>`). The amount is `WALLET_REFERRAL_REWARD_AMOUNT` × the reward credits in Operational Settings.
  - For an agent referral, matrimony calls `/internal/agent-links` (MATRIMONY_REFERRAL), then `/internal/agent-activations` (key `MATRIMONY:ACTIVATION:<referredUserId>`). The wallet answers null: the activation commission is a franchise plan event.
  - An agent-created customer gets `/internal/agent-links` (AGENT_CREATED_CUSTOMER).
- **Client:** matrimony's own `RestClient`, with timeouts, retry with jitter (idempotent calls only) and the service token. It doesn't use `Rider_ResilientClient`, because that would break matrimony's standalone Docker build, so there's **no circuit breaker**.
- **Known gaps:**
  - Reward calls are synchronous (matrimony has no outbox). Failures are logged with the replay key but never retried automatically.
  - After a refund caused by a database failure, retrying the same action replays the original charge, so the benefit is granted free.
- **Existing matrimony credit balances are no longer usable.** Migrating them needs a one-time wallet grant script, not done yet (§16).

### 9.4 food-delivery-platform
It uses its own auth (subject = username) and is not behind the gateway. **It cannot use the shared wallet until it accepts UAM tokens and maps users to the UAM `sub`.** This is a prerequisite, listed under Phase 4.

### 9.5 Rider_NMS (notifications)
Customers are notified on credits received (from an agent or admin), large consumption, and hold expiry. Agents are notified on commission earned and low float. Each message is sent with its origin: `sourceService=rider-wallet`, template code, triggering user/entity id (journal id) and correlation id. Events are emitted from the outbox (best-effort, fire-and-forget).

### 9.6 Client apps (built)
- **BestRide customer app** (`Rider_CustomerApp`, Flutter):
  - A "RealBoom credits" card on the wallet screen, and a credits screen at route `/wallet-credits` (audit key `wallet.credits`) with the balance, per-app breakdown, paged history and detail.
  - Calls `/api/v1/wallet/me` and `/me/transactions`; no userId is sent and no `X-Application-Code`.
  - The PaymentService INR wallet still shows next to it, until §13 Q1 is decided.
- **Matrimony app** (`matrimonial-flutter`):
  - The balance comes only from the wallet: the home Credits tile, Settings, and the same credits screen.
  - The buy-credits screens are removed; `/credits` redirects to `/wallet-credits`.
  - `INSUFFICIENT_CREDITS` shows "Not enough RealBoom credits. Contact your agent to add credits."
  - Text is in the app's 7 languages (en, hi, ta, te, kn, ml, or).
  - Deployed builds need `--dart-define=PKM_GATEWAY_ORIGIN=<gateway origin>`.
- **Matrimony ops web** (`matrimonial-web-ops`): the credit-pack screens and the "grant credits on activation" option are removed. The Rider_Web menu item for matrimony credit packs is removed too.
- **Not connected yet:** Ride paying with credits (§13 Q9), Food (needs UAM login), Driver app (not applicable).

### 9.7 Events (outbox → Kafka, kebab-case like `ride-lifecycle`)
`wallet-journal-posted` (journalId, type, appCode, subjectUserId, amounts) is consumed by NMS and future analytics. Keys are by `subject_user_id` for ordering.

## 10. System-level ledger and reports

| Question | Answered by |
|---|---|
| How many credits are outstanding (platform liability)? | Sum of `CUSTOMER_WALLET` + `CUSTOMER_HELD` + `AGENT_FLOAT` + `AGENT_EARNINGS` balances |
| How much did each app issue or sell? | `SYS_ISSUANCE[app]`, `SYS_PURCHASE_CLEARING[app]` balances or entries |
| How much did each app consume (revenue in credits)? | `SYS_APP_REVENUE[app]` |
| Which app's credits were spent in which app? | `credit_lot.source_app_code` × `lot_allocation.consuming_app_code` (inter-app settlement matrix) |
| What does each agent hold and earn, per app? | `AGENT_FLOAT`, `AGENT_EARNINGS` entries grouped by `app_code`; `SYS_COMMISSION_EXPENSE[app]` |
| Customer X: per-app credits in and out? | `app_ledger_summary` for X's wallet account |
| Who loaded credits to customer X? | `journal` AGENT_LOAD where subject = X, plus the lots' `source_agent_id` |

## 11. Privileges (added: ids 850–880 in both catalogs)

- Service slug: `rider-wallet`.
- Next free id: **808**.
- The entries go into **both** `Rider_ApiGateway/src/main/resources/privilege.json` and `Rider_UAM/src/main/resources/privilege.json`, which must stay byte-identical (`cmp`).
- Operation matches the HTTP method.
- Module `WALLET`, submodules as shown.

Granting is still to do in UAM: until then only SUPER_ADMIN holds these. The "Grant to" column is the proposal for ops.

| Id | Name | Op | Method & path | Grant to (proposal) |
|---|---|---|---|---|
| 808 | WALLET_SELF_READ | READ | GET `/api/v1/wallet/me` | CUSTOMER, AGENT |
| 809 | WALLET_SELF_TRANSACTION_LIST | LIST | GET `/api/v1/wallet/me/transactions` | CUSTOMER, AGENT |
| 810 | WALLET_SELF_TRANSACTION_READ | READ | GET `/api/v1/wallet/me/transactions/{journalId}` | CUSTOMER, AGENT |
| 811 | WALLET_AGENT_SELF_READ | READ | GET `/api/v1/wallet/agent/me` | AGENT |
| 812 | WALLET_AGENT_TRANSACTION_LIST | LIST | GET `/api/v1/wallet/agent/me/transactions` | AGENT |
| 813 | WALLET_AGENT_LOAD_CREATE | CREATE | POST `/api/v1/wallet/agent/loads` | AGENT |
| 814 | WALLET_AGENT_CUSTOMER_LIST | LIST | GET `/api/v1/wallet/agent/me/customers` | AGENT |
| 815 | WALLET_AGENT_EARNINGS_LIST | LIST | GET `/api/v1/wallet/agent/me/earnings` | AGENT |
| 816 | WALLET_AGENT_CUSTOMER_LOOKUP | READ | GET `/api/v1/wallet/agent/customers/lookup` | AGENT |
| 817 | WALLET_ADMIN_OVERVIEW_READ | READ | GET `/api/v1/wallet/admin/overview` | ADMIN, FINANCE |
| 818 | WALLET_ADMIN_ACCOUNT_LIST | LIST | GET `/api/v1/wallet/admin/accounts` | ADMIN, FINANCE, OPS |
| 819 | WALLET_ADMIN_ACCOUNT_ENTRY_LIST | LIST | GET `/api/v1/wallet/admin/accounts/{accountId}/entries` | ADMIN, FINANCE, OPS |
| 820 | WALLET_ADMIN_USER_WALLET_READ | READ | GET `/api/v1/wallet/admin/users/{userId}/wallet` | ADMIN, FINANCE, OPS |
| 821 | WALLET_ADMIN_JOURNAL_LIST | LIST | GET `/api/v1/wallet/admin/journals` | ADMIN, FINANCE |
| 822 | WALLET_ADMIN_JOURNAL_READ | READ | GET `/api/v1/wallet/admin/journals/{journalId}` | ADMIN, FINANCE |
| 823 | WALLET_ADMIN_GRANT_CREATE | CREATE | POST `/api/v1/wallet/admin/grants` | ADMIN |
| 824 | WALLET_ADMIN_AGENT_FLOAT_TOPUP | CREATE | POST `/api/v1/wallet/admin/agents/{agentUserId}/float-topups` | ADMIN, FINANCE |
| 825 | WALLET_ADMIN_AGENT_CREDIT_LIMIT_UPDATE | UPDATE | PUT `/api/v1/wallet/admin/agents/{agentUserId}/credit-limit` | FINANCE |
| 826 | WALLET_ADMIN_ADJUSTMENT_CREATE | CREATE | POST `/api/v1/wallet/admin/adjustments` | FINANCE |
| 827 | WALLET_ADMIN_JOURNAL_REVERSE | CREATE | POST `/api/v1/wallet/admin/journals/{journalId}/reverse` | FINANCE |
| 828 | WALLET_ADMIN_ACCOUNT_STATUS_UPDATE | UPDATE | PUT `/api/v1/wallet/admin/accounts/{accountId}/status` | ADMIN |
| 871–873 | WALLET_ADMIN_COMMISSION_RULE_LIST / _CREATE / _UPDATE | — | removed 2026-11-10 with the endpoints | — |
| 832 | WALLET_ADMIN_APP_LIST | LIST | GET `/api/v1/wallet/admin/apps` | ADMIN |
| 833 | WALLET_ADMIN_APP_UPDATE | UPDATE | PUT `/api/v1/wallet/admin/apps/{appCode}` | ADMIN |
| 834 | WALLET_ADMIN_AGENT_LINK_LIST | LIST | GET `/api/v1/wallet/admin/agent-links` | ADMIN, OPS |
| 835 | WALLET_ADMIN_AGENT_LINK_UPDATE | UPDATE | PUT `/api/v1/wallet/admin/agent-links/{linkId}` | ADMIN |
| 836 | WALLET_ADMIN_REPORT_APP_SUMMARY | READ | GET `/api/v1/wallet/admin/reports/app-summary` | ADMIN, FINANCE |
| 837 | WALLET_ADMIN_REPORT_SETTLEMENT | READ | GET `/api/v1/wallet/admin/reports/inter-app-settlement` | FINANCE |
| 838 | WALLET_ADMIN_RECONCILIATION_LIST | LIST | GET `/api/v1/wallet/admin/reconciliation/runs` | FINANCE |

Notes:
- `/api/v1/wallet/internal/**` is service-token only and gets **no** user privilege. It follows the AuditService internal pattern, and the gateway does not expose it to end users (same as the other services' internal paths).
- The self-service paths (`/me`) sit under `/api/v1/wallet/`, **not** under any wildcard MANAGE entry, so no admin privilege is needed to read your own wallet.
- By rule, new privileges go to SUPER_ADMIN only. **CUSTOMER and AGENT roles must be granted 808–816 before the apps and agents can use the wallet.** The other grants above are a proposal for ops to apply.
- The role names `FINANCE` and `OPS` above are proposals. Map them to the actual UAM roles when granting.

## 12. Web: `realboom-wallet-web` (standalone, agents and admins)

The wallet web screens live in their own standalone Angular app, `realboom-wallet-web`. They are not in Rider_Web or Rider_AdminWeb, and the app is not a federated remote. The app signs users in against Rider_UAM itself and admits only users who can open at least one wallet screen (agent keys or `view_wallet_*` keys). Refused users have their token discarded locally, never revoked at UAM, because UAM logout ends all of a user's sessions. The full description is in [`realboom-wallet-web/README.md`](../realboom-wallet-web/README.md).

The app follows the same standards as the other web apps:
- i18n in all 7 languages, with namespaces `walletApp.*` (login and shell), `agentWallet.*` and `adminWallet.*`.
- The privilege map and `*rouHasPrivilege` come from `rou-shared-lib`. The permission keys below are in `ROU_PERMISSION_PRIVILEGES` and `ROU_PERMISSION_ROLES`.
- A permission key and an audit screen key on every route. Screen views are reported with audit channel `WALLET_WEB`.
- Its own idle sign-out and token refresh, ported from Rider_Web because it doesn't run inside the shell.
- Constants files, typed models, no `any`, and change detection that doesn't depend on zone.js.

### 12.1 Agent screens (`/agent`, i18n `agentWallet.*`)
| Screen | Route | Screen key | Permission key | Actions (`*rouHasPrivilege`) |
|---|---|---|---|---|
| My wallet (float, limit, earnings, per-app totals) | `/agent` | `agent_wallet.overview` | `view_agent_wallet` → [WALLET_AGENT_SELF_READ] | Load link: WALLET_AGENT_LOAD_CREATE |
| Load credits to customer (lookup → amount → app → confirm) | `/agent/load` | `agent_wallet.load` | `load_agent_wallet` → [WALLET_AGENT_LOAD_CREATE] | Lookup: WALLET_AGENT_CUSTOMER_LOOKUP; Submit: WALLET_AGENT_LOAD_CREATE |
| Transactions | `/agent/transactions` | `agent_wallet.transactions` | `view_agent_wallet` | |
| My customers | `/agent/customers` | `agent_wallet.customers` | `view_agent_customers` → [WALLET_AGENT_CUSTOMER_LIST] | "Load" row action: WALLET_AGENT_LOAD_CREATE |
| Earnings | `/agent/earnings` | `agent_wallet.earnings` | `view_agent_earnings` → [WALLET_AGENT_EARNINGS_LIST] | |

### 12.2 Admin screens (`/admin`, i18n `adminWallet.*`)
| Screen | Route | Screen key | Permission key | Main actions |
|---|---|---|---|---|
| Wallet overview (system position, per-app tiles) | `/admin` | `admin.wallet` | `view_wallet_overview` → [WALLET_ADMIN_OVERVIEW_READ] | |
| User wallet lookup (customer/agent, per-app debit/credit tabs) | `/admin/users` | `admin.wallet.users` | `view_wallet_users` → [WALLET_ADMIN_USER_WALLET_READ, WALLET_ADMIN_ACCOUNT_LIST] | Grant (823), Adjust (826), Freeze (828) |
| Agents (float, limit, earnings) | `/admin/agents` | `admin.wallet.agents` | `view_wallet_agents` → [WALLET_ADMIN_ACCOUNT_LIST] | Float top-up (824), Credit limit (825) |
| Journals explorer + detail | `/admin/journals` | `admin.wallet.journals` | `view_wallet_journals` → [WALLET_ADMIN_JOURNAL_LIST] | Reverse (827) |
| System accounts ledger | `/admin/system-accounts` | `admin.wallet.system-accounts` | `view_wallet_overview` | |
| Agent links | `/admin/agent-links` | `admin.wallet.agent-links` | `view_wallet_agent_links` → [WALLET_ADMIN_AGENT_LINK_LIST] | Reassign (835) |
| Apps | `/admin/apps` | `admin.wallet.apps` | `view_wallet_apps` → [WALLET_ADMIN_APP_LIST] | Enable/disable (833) |
| Reports (app summary, inter-app settlement) | `/admin/reports` | `admin.wallet.reports` | `view_wallet_reports` → [WALLET_ADMIN_REPORT_APP_SUMMARY, WALLET_ADMIN_REPORT_SETTLEMENT] | Tab per report, each gated |
| Reconciliation runs | `/admin/reconciliation` | `admin.wallet.reconciliation` | `view_wallet_reconciliation` → [WALLET_ADMIN_RECONCILIATION_LIST] | |

- A user lands on the first screen they can open, admin screens first. Landing on a screen rather than an area root avoids a redirect loop for someone who can use an area but not its overview.
- Journal types, account types and statuses are shown through translation key maps, falling back to the raw code. Amounts and app codes are not translated.
- Deployment: Docker/nginx with a strict CSP. The gateway's `CORS_ORIGINS` must include the app's origin; dev is `http://localhost:4300`.

## 13. Decisions

"Decided" means the business has chosen. "v1 default" means the build uses the design's default and the business can still change it.

| # | Question | Status |
|---|---|---|
| 1 | Credit = money, purchasable? Replaces the PaymentService INR wallet? | **Open (needs legal/compliance: RBI PPI).** v1 default: credits can't be bought (`WALLET_PURCHASE_ENABLED=false`). The INR wallet stays in the customer app. |
| 2 | Source of agent float | v1 default: an admin top-up (prepaid), with an optional per-agent credit limit (default 0) |
| 3 | Expiry | v1 default: no expiry |
| 4 | Agent earnings payout | v1 default: earnings accumulate; no payout endpoint |
| 5 | Food on UAM | Open: Food can't use the wallet until it accepts UAM login |
| 6 | Postgres only | Decided: Postgres only |
| 7 | Agent attribution | v1 default: the first ACTIVE link wins; an agent load creates a link if there is none; admins can reassign or end it |
| 8 | Maker-checker | v1 default: none |
| 9 | Ride payment path | Open: holds API ready; Ride not connected |
| 10 | Matrimony credits | **Decided 2026-10-13: wallet only.** Matrimony credit packs and counters are discontinued; every matrimony charge debits the wallet (§9.3). |
| 11 | Commission rules | Closed: removed from the wallet (2026-11-10); commission belongs to Rider_FranchiseService. |
| 12 | App codes | v1 default: `MATRIMONY`, `BESTRIDE`, `FOOD` (seeded; FOOD can't consume). Confirm against UAM. |
| 13 | Tenancy | v1 default: one tenant (`tenant_id` stored, default `default`) |

## 14. Service skeleton

Hexagonal layout, as in `Rider_AuditService`:

```
Rider_WalletService/
  build.gradle, settings.gradle (includeBuild('../Rider_ResilientClient')), Dockerfile
  src/main/java/com/railcab/wallet/
    domain/        Account, Journal, Entry, CreditLot, Hold, AgentLink, CommissionRule, Money,
                   AccountType, JournalType, Direction, OwnerType, WalletDomainException,
                   ports: AccountRepository, JournalRepository, LotRepository, HoldRepository,
                          AgentLinkRepository, CommissionRuleRepository, UserDirectory, SchedulerLock,
                   WalletDomainConstants
    application/   PostingService (the only writer), AgentLoadUseCase, ConsumeUseCase, HoldUseCase,
                   RefundUseCase, PurchaseUseCase, GrantUseCase, AdjustmentUseCase, ReversalUseCase,
                   WalletQueryService, ReportQueryService, ReconciliationService,
                   IdempotencyService, CallerIdentity, WalletApplicationConstants
    adapter/in/web/        CustomerWalletController, AgentWalletController, AdminWallet*Controllers,
                           InternalWalletController, dto/ (records), CurrentUser, WebConstants
    adapter/in/scheduler/  HoldExpiryJob, ReconciliationJob, OutboxRelayJob, LotExpiryJob
    adapter/out/persistence/jpa/  *Entity, *JpaAdapter, *JpaRepository
    adapter/out/uam/       UamUserDirectoryClient (ResilientCaller)
    adapter/out/outbox/    WalletOutboxPublisher (Kafka)
    adapter/out/lock/      JdbcSchedulerLock
    common/        CommonResponseObject, GlobalExceptionHandler
    config/        WalletProperties (@ConfigurationProperties railcab.wallet.*), ClockConfig,
                   CorrelationIdFilter, JacksonConfig
    config/security/ SecurityConfig, JwtAuthenticationFilter, ServiceAuthenticationFilter, SecurityConstants
  src/main/resources/ application.properties (+ -dev, -prod, -vault), db/migration/V1__wallet_schema.sql
```

- Stack: Java 21, Spring Boot 4.1.0, Gradle 9.2.1 (Groovy), `spring.threads.virtual.enabled=true`, springdoc, actuator at `/api/v1/wallet/actuator`, eureka, vault-config, resilience4j, flyway (+ `spring-boot-flyway`), kafka, embedded-postgres for tests.
- `spring.application.name=Rider-WalletService`, Eureka id `RIDER-WALLETSERVICE`, `WALLET_PORT` default **9121**.
- Gateway (`RouteConfig.java`):
  - route `rider-wallet-api` for `/api/v1/wallet/**`, circuit breaker `rider-wallet-cb`
  - `railcab.gateway.static.rider-wallet-api-url=${RIDER_WALLET_SERVICE_URL:}`
  - docs/javadoc routes at `/api/rider/wallet`
  - a prod Simple Discovery entry.
- There is no clash with the legacy `/api/v1/booking/wallet/*` catalog entries.

**Tests:**
- unit tests: posting rules, FIFO allocation, commission rounding, idempotency replay and conflict
- slice tests: controllers
- embedded-Postgres integration tests: concurrent consumes on one wallet (no overdraft, no lost update), duplicate keys, hold capture/release, reversal, reconciliation invariants, UAM down → 503.

## 15. Delivery phases

| Phase | Scope | Status |
|---|---|---|
| **1. Core ledger** | Service skeleton, schema, PostingService, accounts/journals/entries/lots, customer `/me` APIs, admin grant/float top-up/agent load, reconciliation, privileges 850–880, gateway route | **Done** |
| **2. Agents & web** | Agent links, commission rules and AGENT_COMMISSION (commission removed again 2026-11-10), the standalone `realboom-wallet-web` app with agent and admin screens (i18n ×7, screen keys, privilege map, `WALLET_WEB` audit channel), NMS notifications | **Done**, except NMS notifications (only the event is emitted) |
| **3. App consumption** | Internal consume/holds/refunds; matrimony integration (agent links + pay with credits); Ride integration (§13 Q9); inter-app settlement report | Matrimony **done** (wallet only); Ride not started |
| **4. Money & Food** | Purchases via PaymentService (after §13 Q1), agent earnings payout (§13 Q4), Food app once it is on UAM (§13 Q5), expiry if chosen | Not started |

## 16. Implementation status (2026-10-13)

Everything below is built in the working tree but **not committed or deployed**.

### 16.1 What was built
| Component | Where | Verified |
|---|---|---|
| Wallet service | `Rider_WalletService` (port 9121, DB `rider_wallet`) | 48 tests pass (unit, web security, embedded-Postgres flows, 20-thread concurrency, idempotency, reconciliation) |
| Gateway | `/api/v1/wallet/**` route, `rider-wallet-cb` fallback, `/internal/**` blocked for end users, CORS `http://localhost:4300` | 176 tests pass |
| Privilege catalog | ids 850–880 in both `privilege.json` files (byte-identical); UAM `ModuleCategory.WALLET` | UAM catalog seeding tests pass |
| Audit | New client channel `WALLET_WEB`; AdminWeb audit filter and label | Audit 81 and AdminWeb audit specs 23 pass |
| Wallet portal | `realboom-wallet-web` (standalone Angular, agents and admins, §12) | 139 tests pass; production and realboom builds pass |
| Shared web lib | `rou-shared-lib` wallet privilege map and role fallback | Rebuilt; lock hashes updated in Rider_Web, Rider_AdminWeb and realboom-wallet-web |
| Matrimony backend | `matrimonial-api`, wallet only (§9.3) | 768 tests pass |
| Customer app | `Rider_CustomerApp` credits card and screen (§9.6) | 34 new tests pass |
| Matrimony app | `matrimonial-flutter`, wallet only, packs removed (§9.6) | Targeted wallet tests pass. The full suite has 17 failures that were already there. |
| Matrimony ops web | `matrimonial-web-ops`, packs removed | Build and 62 tests pass |

The wallet screens briefly added to Rider_Web and Rider_AdminWeb were moved into `realboom-wallet-web` and removed from those apps.

### 16.2 Configuration
| Where | Setting |
|---|---|
| Rider_WalletService | `JWT_SECRET` (= UAM), `RIDER_INTERNAL_SERVICE_TOKEN`, `WALLET_DB_URL/USERNAME/PASSWORD`, `UAM_BASE_URL`, `KAFKA_BOOTSTRAP_SERVERS`; optional limits `WALLET_MAX_PER_LOAD`, `WALLET_MAX_DAILY_LOAD_PER_AGENT`, `WALLET_MAX_PER_CONSUME`; `WALLET_PURCHASE_ENABLED` (false) |
| Gateway | `RIDER_WALLET_SERVICE_URL`; wallet portal origin in `CORS_ORIGINS` |
| matrimonial-api | `WALLET_SERVICE_URL`, `RIDER_INTERNAL_SERVICE_TOKEN`; prices `WALLET_PRICE_CONTACT_REVEAL`, `WALLET_PRICE_EXTRA_INTEREST`, `WALLET_PRICE_PROFILE_BOOST`, `WALLET_REFERRAL_REWARD_AMOUNT` (each 10.00) |
| matrimonial-flutter | `--dart-define=PKM_GATEWAY_ORIGIN=<gateway origin>` |
| realboom-wallet-web | Gateway hosts in `src/environments/*`, and in `connect-src` of `security-headers.conf` |

### 16.3 Before go-live
1. **UAM grants:** CUSTOMER 808–810, AGENT/ASSOCIATE 808–816, staff roles 817–838 per §11. Without them, every non-SUPER_ADMIN call gets 403.
2. **Deployment order:** UAM (with `ModuleCategory.WALLET`) and the gateway with the new `privilege.json`, then Rider_AuditService (`WALLET_WEB`), then Rider_WalletService, then matrimonial-api, then the portal and the apps.
3. **Commission:** none in the wallet; agents earn through Rider_FranchiseService plans.
4. **Prices:** confirm the matrimony prices and the referral reward amount.
5. **Existing matrimony credit balances:** decide whether to migrate them (one-time `/internal/grants` per user) or retire them.
6. **Translations:** native-speaker review of all AI-written translations (portal, matrimony app, matrimony API messages, AdminWeb audit label).

### 16.4 Known gaps and follow-ups
- Matrimony reward calls aren't retried automatically, and the matrimony wallet client has no circuit breaker (§9.3).
- After a refund caused by a database failure, retrying the same matrimony action grants the benefit free (§9.3).
- No NMS notifications yet; only the `wallet-journal-posted` event is emitted.
- Connected verticals (checked 2026-11-09 against the callers' code): **Ride** (Rider_RideService `/internal/ride-settlements` for
  wallet-paid rides, and the ride sale through Rider_FranchiseService → `/internal/sales` when the sale journal is on),
  **matrimony** (`/internal/consume`, `/refunds`, `/grants`, `/offline-collections`, and its sales through Franchise),
  **Payment** (`/internal/purchases` behind `WALLET_PURCHASE_ENABLED`, `/refund-credits`, balance reads), **driver earnings**
  (Rider_DriverEarningsService `/internal/drivers/**` payouts), **Customer** (welcome `/internal/grants`) and **Franchise**
  (`/franchise-commissions`, `/franchise-agent-allocations`, `/sales`, `/sales/refunds`, `/sales/lookups`).
  **Food** posts its sales through Franchise (FOOD_ORDER_DELIVERED, behind `FOOD_SALES_JOURNAL_ENABLED`); it has no direct wallet
  client. Agent and franchise payouts: §16.5. Not connected: credit purchases.
- Tests not written yet: the outbox relay, the real UAM client, `JdbcSchedulerLock`, and the report endpoints' content.
- The portal carries its own copies of the auth, privilege, idle-timeout, screen-view and language services (ported from Rider_Web). Candidates to move into `rou-shared-lib`.
- The Flutter SDK on the dev machine (Dart 3.12.2) is older than matrimonial-flutter needs (^3.13.2).
- The GitNexus impact analysis CLAUDE.md asks for wasn't available in these sessions.

### 16.5 Franchise accounts, settlement and payouts (2026-11-09, docs/FRANCHISE_PLAN.md steps 7–9)
- **Sale request v2** (`POST /internal/sales`, WALLET_API_CONTRACT.md): optional `eventType`; each share names `partyType` + `partyId`
  (USER = spendable wallet, AGENT = `AGENT_EARNINGS`, FRANCHISE = `FRANCHISE_EARNINGS`, PROVIDER, PLATFORM, TAX, CUSTOMER_POOL). The
  v1 shape `{party, userId}` is still accepted and means what it always did (a person's role goes to their wallet).
- **Settlement (V19):** `journal.settlement_status` PENDING / SETTLED / CANCELLED and `settled_at` on SALE journals. Sources in
  `railcab.wallet.settlement.pending-sources` (default GATEWAY, CASH) credit every share that names someone to the pending twin (§4);
  WALLET and OFFLINE settle at once; a sale with nothing to park is SETTLED at once. `POST /internal/sales/{eventId}/settle` posts one
  `SALE_SETTLEMENT` (idempotent on the key and on the sale); `POST /internal/sales/{eventId}/cancel` reverses a PENDING sale whole.
  A PENDING sale is not refunded (cancel it); a settled one is refunded from the payable accounts and the settlement's lots; an admin
  reversal of a settled-after-pending sale is refused, of a PENDING one cancels it. Daily `SettlementReportJob` (lease
  `wallet-settlement-report`) raises one `STALE_SETTLEMENT` alert per organization, app and day for sales PENDING longer than
  `railcab.wallet.settlement.stale-after` (P3D). Reconciliation checks `PENDING_SETTLEMENT`.
- **Payouts (V20, `earnings_payout`):** agents (`/me/payouts`) and franchises (`/me/franchises/{franchiseId}/payouts`, the franchise
  must be in the token's `franchiseIds`) ask for at most settled earnings less what is reserved; at or above
  `railcab.wallet.payout.approval-threshold` (default 0 = always) the payout goes to Rider_WorkflowService as maker-checker (flow
  `wallet-payout-approval`, callback `/internal/payouts/approvals/apply`, signed like §9 approvals, approver ≠ requester). Approval posts
  `EARNINGS_PAYOUT` (Dr earnings / Cr `SYS_PAYOUT_CLEARING`); staff mark PAID, RETURNED (`EARNINGS_PAYOUT_RETURN`) or REJECTED.
- **Organization required** on `/internal/franchise-commissions` and `/internal/ride-settlements` (400 `TENANT_REQUIRED`, no default).
- Privileges 1247–1257 (both catalogs; first 1207–1217, renumbered at the merge with master). Granted to nobody but SUPER_ADMIN until an admin grants them.
