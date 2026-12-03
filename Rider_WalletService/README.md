# Rider_WalletService

A RealBoom credit wallet with a double-entry ledger, shared by all RealBoom apps (Matrimony, BestRide, Food, …). A user has one wallet, found by their UAM user id (`sub`). Agents load credits into it from any app, and the customer spends them in any app. Every ledger line records the app it happened in.

- Design: [`docs/WALLET_LEDGER_SERVICE_DESIGN.md`](../docs/WALLET_LEDGER_SERVICE_DESIGN.md)
- API contract: [`docs/WALLET_API_CONTRACT.md`](../docs/WALLET_API_CONTRACT.md). The contract includes the v1 decisions.
- **No commission logic here.** The wallet only books what other services computed: Rider_FranchiseService works out every commission and franchise/agent share and asks the wallet to post it (sale journal, `/internal/franchise-commissions`, `/internal/franchise-agent-allocations`). The old agent-commission engine (`commission_rule`, `/admin/commission-rules`, `railcab.wallet.agent-commission.*`) was removed on 2026-11-10; its rules are kept read-only in `commission_rule_archive` (Flyway V22), and `/internal/agent-links` and `/internal/agent-activations` remain only as no-ops for old callers.

## Apps

Wallet apps are registered automatically from the active UAM applications (same code, display name = UAM name). `WalletAppRegistrar` runs 30 s after startup and every 5 minutes (one instance at a time, `wallet-app-registration` lease) and, when a request names an unknown app code outside a transaction, once for that code. New apps are enabled and may issue and consume credits by default. An existing row is never changed; a UAM outage only skips the round. Settings `railcab.wallet.auto-register-apps.*` (env `WALLET_AUTO_APPS_ENABLED`, `_DEFAULT_ENABLED`, `_DEFAULT_CAN_ISSUE`, `_DEFAULT_CAN_CONSUME`, `_INTERVAL_MS`, `_INITIAL_DELAY_MS`, `_MAX_PER_RUN`, `_MISS_CACHE_SECONDS`).

## Run

```bash
./gradlew bootRun          # needs PostgreSQL (database rider_wallet), JWT_SECRET and RIDER_INTERNAL_SERVICE_TOKEN
./gradlew test             # embedded PostgreSQL, no network
```

- Port `9121`.
- Behind the gateway at `/api/v1/wallet/**`.
- Swagger at `/swagger-ui.html`.
- Actuator at `/api/v1/wallet/actuator`.
- The schema is owned by Flyway (`src/main/resources/db/migration`). Hibernate only validates it.
- Storage is PostgreSQL only. A ledger needs multi-row transactions, row locks and constraints; see design §5.

## Configuration

| Env var | Default | Purpose |
|---|---|---|
| `JWT_SECRET` | none (required) | Must equal Rider_UAM's JWT secret |
| `RIDER_INTERNAL_SERVICE_TOKEN` | none (required) | `X-Rider-Service-Token` for `/api/v1/wallet/internal/**` and for calls to UAM |
| `WALLET_DB_URL` / `WALLET_DB_USERNAME` / `WALLET_DB_PASSWORD` | `jdbc:postgresql://localhost:5432/rider_wallet` / `postgres` / empty | Database |
| `WALLET_PORT` | `9121` | HTTP port |
| `UAM_BASE_URL` | empty | Rider_UAM base URL. When empty, customer lookup and agent loads answer 503. |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Outbox relay target (topic `wallet-journal-posted`) |
| `WALLET_PURCHASE_ENABLED` | `false` | Buying credits with money. Off until the compliance decision (design §13 Q1). |
| `WALLET_MAX_PER_LOAD` / `WALLET_MAX_DAILY_LOAD_PER_AGENT` / `WALLET_MAX_PER_CONSUME` | `100000.00` / `500000.00` / `100000.00` | Limits |
| `WALLET_LOCK_TIMEOUT` | `5s` | Longest a posting waits for an account row lock; then `409 BUSY`, nothing posted, retry with the same key |
| `WALLET_OUTBOX_RELAY_ENABLED`, `WALLET_JOBS_ENABLED` | `true` | Outbox relay; hold-expiry and reconciliation jobs |
| `WALLET_EARNINGS_TRANSFER_ENABLED` | `false` | One-time job: moves drivers' unspent RIDE_EARNING credits from the spendable wallet into DRIVER_EARNINGS (dues recovered first) in every organization, under the `wallet-earnings-transfer` lease; same keys as `POST /internal/drivers/earnings-transfers`. Run it before `DRIVER_EARNINGS_WALLET_PAYOUTS`, switch it off after `wallet.earnings-transfer.complete` is logged |
| `WALLET_SETTLEMENT_HOLD_ENABLED` | `true` | `railcab.wallet.settlement.hold-enabled`: the only switch for holding sale earnings PENDING until the money arrives (D7). `false` settles every sale at once |
| `WALLET_SETTLEMENT_PENDING_SOURCES` | `GATEWAY,CASH` | While holding is on, the sale sources that wait (WALLET and OFFLINE never wait). An empty value binds as an empty list and is read as the default list; it does not switch holding off |
| `WALLET_CASH_SALE_SETTLEMENT_INTERVAL_MS` | `300000` | How often CASH sales are settled once the dues they charged the driver are recovered (rule in `CashSaleSettlementService` and docs/WALLET_API_CONTRACT.md, "Sales") |
| `WALLET_EARNINGS_TRANSFER_RUN_ID` / `_BATCH_SIZE` / `_INTERVAL_MS` | `initial` / `100` / `600000` | The job's run id (each driver moves once per run id; keep it fixed), page size, pause between passes |
| `SERVICE_DISCOVERY_ENABLED`, `EUREKA_URL`, `VAULT_ENABLED`, `CORS_ALLOWED_ORIGINS` | as other Rider services | Platform |

## API overview

| Area | Base | Who |
|---|---|---|
| Customer | `/api/v1/wallet/me`, `/me/transactions[/{journalId}]` | Any signed-in user; identity is the JWT `sub` |
| Agent | `/api/v1/wallet/agent/**` | Role `AGENT` or `ASSOCIATE` |
| Admin | `/api/v1/wallet/admin/**` | Staff; the gateway enforces privileges `WALLET_ADMIN_*` |
| Internal | `/api/v1/wallet/internal/**` | Service token only; the gateway blocks it for end users |

- Every value-moving POST needs an `Idempotency-Key` header. A retry with the same key returns the original journal; the same key with a different body returns 409.
- Amounts are JSON strings with 2 decimals.
- Privileges are ids 850–880 in `privilege.json`.

## How it works

- **`PostingService` is the only writer.** For each posting it:
  - locks the affected accounts in ascending id order;
  - checks balances and limits;
  - writes the journal and its entries (debits = credits);
  - updates the cached balances and the per-app summary;
  - draws credit lots oldest-first, so the ledger records whose credits were spent in which app;
  - writes the outbox event, all in one short transaction.
- **Ledger entries are append-only**: a DB trigger rejects UPDATE and DELETE. Corrections are reversal journals.
- **Sales and their refunds** (docs/OPERATING_MODEL_DESIGN.md, section 6): `POST /internal/sales` books one `SALE` with every
  party's share (key `sale:<eventId>`); `POST /internal/sales/refunds` `{appCode, saleEventId, refundEventId, amount, shares}`
  (key `sale-refund:<refundEventId>`) books one `SALE_REFUND` that gives back all or part of a POSTED sale: each part is debited
  from the account the sale credited for that party (a person's `SALE_SHARE` lot is reduced; already spent → 409
  `INSUFFICIENT_BALANCE`, nothing written) and credited to the sale's source (gateway clearing, offline sales cash, or the payer's
  wallet as a new lot). Never more than the sale or a share has left; a CASH sale or a provider share is refused; the sale stays
  POSTED, and an admin can no longer reverse a sale that has refunds. Offline sale refunds lower the cash the collector holds.
  Called by Rider_FranchiseService (which shares the refund in proportion); no migration (journal types are free text).
- **Nightly reconciliation**: the job checks each account against its entries, each journal's balance, platform-wide debits = credits, and lots against wallet balances. It records a run and never auto-corrects.
- **UAM lookups** (`adapter/out/uam`) go through `ResilientCaller`, before any transaction opens. They use UAM's user endpoints with a short-lived service-signed JWT (same approach as Rider_TrainService). An outage gives 503 `DOWNSTREAM_UNAVAILABLE`, never "not found".

## Not in v1

These are the design §13 defaults:
- buying credits with money (`WALLET_PURCHASE_ENABLED`)
- agent earnings payout
- credit expiry
- maker-checker approval
- NMS notifications for ordinary journals (only the `wallet-journal-posted` event is emitted). Partner float notices and the org-wide alerts below are the exceptions.
- Ride, Matrimony and Food calling the internal API. Food also needs UAM login first.

## Account statements
Monthly bank-statement style history of an account (opening/closing balance, lines with running balance, category summary,
reconciled flag), year summary, CSV/PDF export. API, shapes and privileges: `docs/WALLET_STATEMENTS_API.md`. Settings:
`railcab.wallet.statement.zone` (Asia/Kolkata), `.max-page-size` (200), `.max-export-lines` (20000), `.title`. Reads run in one
REPEATABLE READ read-only snapshot. Franchise credits keep event id, franchise id, party, plan id/version in the journal
metadata (`shares`); the franchise client sends optional `planId`/`planVersion` per share (backward compatible). No migration.

## Partner float and credit limit

Partners (franchise owners) and franchise agents/drivers hold a prepaid float with an optional credit limit (decided in `docs/FRANCHISE_NETWORK_DESIGN.md` 6.1). Full API for web screens: `docs/WALLET_FLOAT_API.md`.

- **Owns:** the float balance, credit limit (amount, who set it, when, why), minimum-balance alert threshold, status (reuses the freeze), every posting against it, and the float notices.
- **Does not own:** who the partner or agent is, their plan, tiers or franchise structure (UAM and the franchise service). The franchise service keeps only a reference to the float and calls Wallet; Wallet never calls the franchise service.
- **Design decision:** no new account type. A partner float is the existing `AGENT_FLOAT` account (one per user per organization, created on first use), because it already has the balance, the `balance >= -creditLimit` floor (also a DB check), the freeze, the top-up, the adjustment, the statement and the org-wide `LOW_FLOAT` alert. New journal types: `PARTNER_FLOAT_DEBIT` (Dr float / Cr app revenue), `PARTNER_FLOAT_CREDIT` (Dr app revenue / Cr float), `PARTNER_FLOAT_SETTLEMENT` (against `SYS_PURCHASE_CLEARING`, either direction). Top-up is the existing `AGENT_FLOAT_TOPUP`; commission credits stay `FRANCHISE_COMMISSION` (to the wallet).
- **Refusal:** a partner float debit that would pass the limit is `409 FLOAT_LIMIT_EXCEEDED`; the check runs under the account row lock, so parallel debits cannot overdraw. A frozen or closed float refuses debits and credits (`409 ACCOUNT_FROZEN`).
- **Terms table:** `float_terms` (migration `V12`) holds the alert threshold and who set the credit limit, when and why. The limit amount stays on `ledger_account`. Limit changes are audited (`AGENT_CREDIT_LIMIT_SET`, with before/after and reason), as are threshold changes (`PARTNER_FLOAT_ALERT_THRESHOLD_SET`).
- **API:** `GET /float/me`; admin `GET /admin/partner-floats/{userId}`, `GET /admin/partner-float-alerts`, `PUT /admin/partner-floats/{userId}/alert-threshold`, `POST /admin/partner-floats/{userId}/settlements`, plus the existing `POST /admin/agents/{id}/float-topups`, `PUT /admin/agents/{id}/credit-limit`, `POST /admin/adjustments`. Internal (service token, organization required, never the default): `GET /internal/partner-floats/{userId}`, `POST /internal/partner-floats/{debits,credits,top-ups,settlements}`.
- **Notifications (NMS, best effort):** `NmsFloatNotifier` sends through `ResilientCaller` on a small bounded executor after the posting commits; a failure or full queue is logged and dropped and never fails the posting. Origin: source service `rider-wallet`, event code, triggering user, entity (the float account), correlation id, organization. One low-balance notice per crossing of the threshold (balance before at or above, after below), none for replays; one limit-exceeded notice per refused debit. NMS templates the owner must create: `WALLET_FLOAT_LOW_BALANCE` and `WALLET_FLOAT_LIMIT_EXCEEDED` (variables `balance`, `threshold`, `creditLimit`, `attemptedAmount`). Uses the existing `railcab.nms.base-url`, `railcab.nms.internal-api-key` and `railcab.wallet.nms.timeout-ms` settings.
- **Calls:** Wallet calls UAM (member check on admin actions) and NMS. Called by the franchise service and other services.
- **Deploy order:** unchanged (registry, UAM, Rider_FranchiseService, gateway, NMS, matrimony API, web). Run migration `V12` with the service.
