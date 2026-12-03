# Wallet API contract (binding for the wallet service, the wallet portal and every client app)

Design doc: C:\realboom\realboom-apps\docs\WALLET_LEDGER_SERVICE_DESIGN.md (read it fully).

## Decisions taken for v1 (open questions in §13 resolved with the doc's defaults)
- Q1: credits not purchasable yet. `/internal/purchases` exists but returns 409 `PURCHASE_DISABLED` unless `railcab.wallet.purchase-enabled=true`.
- Q2: agent float = prepaid by admin top-up; `credit_limit` supported (default 0), set by admin.
- Q3: no expiry in v1 (`expires_at` column kept, no expiry job).
- Q4: agent earnings payout NOT in v1. **Since 2026-11-09: agent and franchise payouts with maker-checker, see "Payouts" below.**
- Q5: Food not integrated. Q9: Ride settles wallet-paid rides through `/internal/ride-settlements` (RIDE_SETTLEMENT); it does not use holds.
- **Q10 (decided 2026-10-13): the wallet is the only source of credits and debits.** Matrimony credit packs and counters are discontinued (matrimonial-api returns 410 `CREDIT_PACKS_DISCONTINUED`). Matrimony charges use `/internal/consume`, and rewards use `/internal/grants`, `/internal/agent-links` and `/internal/agent-activations` (design §9.3).
- Q6: Postgres only (Flyway). Q7: first ACTIVE link wins; an agent load creates a link (source AGENT_LOAD) if the customer has none; admin can reassign/end. Q8: no maker-checker.
- Q12: `wallet_app` seeded by Flyway with MATRIMONY, BESTRIDE, FOOD (enabled, can_issue, can_consume = true; FOOD can_consume=false until on UAM). Q13: single tenant, `tenant_id` column kept and filled from token claim `tenantId` (fallback `default`).

## Conventions
- Base path `/api/v1/wallet`. Envelope `CommonResponseObject { success, message, responseObject, errorCode, timestamp }`.
- Amounts are JSON **strings** with 2 decimals, e.g. `"10000.00"`. Timestamps ISO-8601 UTC strings.
- Pages: `PageResult<T> { content: T[], page: number, size: number, totalElements: number, totalPages: number }`; query `page` (0-based, default 0), `size` (default 20, max 100).
- Every POST/PUT that moves value requires header `Idempotency-Key` (1–100 chars). Missing → 400 `IDEMPOTENCY_KEY_REQUIRED`. Non-value PUTs (status, limit, rules, apps, links) do not require it.
- Enums (strings): 
  - AccountType: CUSTOMER_WALLET, CUSTOMER_HELD, AGENT_FLOAT, AGENT_EARNINGS, SYS_ISSUANCE, SYS_PURCHASE_CLEARING, SYS_APP_REVENUE, SYS_COMMISSION_EXPENSE, SYS_EXPIRED, SYS_ADJUSTMENT, ... (full list: design §4), FRANCHISE_EARNINGS, CUSTOMER_WALLET_PENDING, AGENT_EARNINGS_PENDING, FRANCHISE_EARNINGS_PENDING, DRIVER_EARNINGS_PENDING
  - OwnerType: CUSTOMER, AGENT, SYSTEM, FRANCHISE (owner id = the franchise id)
  - Direction: DEBIT, CREDIT
  - JournalType: AGENT_LOAD, ADMIN_GRANT, PURCHASE, CONSUME, HOLD, HOLD_CAPTURE, HOLD_RELEASE, REFUND, AGENT_FLOAT_TOPUP, AGENT_COMMISSION, ADJUSTMENT, REVERSAL
  - JournalStatus: POSTED, REVERSED; SettlementStatus (SALE only): PENDING, SETTLED, CANCELLED
  - JournalType (added): SALE_SETTLEMENT, EARNINGS_PAYOUT, EARNINGS_PAYOUT_RETURN
  - PayoutStatus: PENDING_APPROVAL, APPROVED, PAID, RETURNED, REJECTED
  - AccountStatus: ACTIVE, FROZEN, CLOSED
  - HoldStatus: OPEN, CAPTURED, RELEASED
  - LinkStatus: ACTIVE, ENDED; LinkSource: MATRIMONY_REFERRAL, AGENT_CREATED_CUSTOMER, AGENT_LOAD, ADMIN
  - ReconciliationStatus: RUNNING, PASSED, FAILED
- Error codes: VALIDATION_ERROR, INSUFFICIENT_BALANCE, ACCOUNT_FROZEN, APP_NOT_ENABLED, APP_NOT_GRANTED, IDEMPOTENCY_KEY_REQUIRED, IDEMPOTENCY_CONFLICT, HOLD_NOT_OPEN, LIMIT_EXCEEDED, CUSTOMER_NOT_FOUND, NOT_FOUND, FORBIDDEN, PURCHASE_DISABLED, BUSY (409, an account lock was not available within the lock timeout; nothing posted, retry with the same Idempotency-Key), DOWNSTREAM_UNAVAILABLE (503), TENANT_REQUIRED (400, an internal credit call named no organization), SALE_NOT_PENDING (409), PAYOUT_STATE (409), FOUR_EYES_REQUIRED (409).

## Shared DTOs (TypeScript notation)
```ts
AppTotals      { appCode: string; totalCredit: string; totalDebit: string; lastEntryAt: string|null }
WalletSummary  { userId: string; accountId: string|null; accountNo: string|null; status: AccountStatus;
                 balance: string; held: string; perApp: AppTotals[] }          // customer view; zero balances if no account yet
EntryView      { entryId: string; journalId: string; journalType: JournalType; direction: Direction;
                 amount: string; appCode: string; balanceAfter: string; postedAt: string;
                 description: string|null; referenceType: string|null; referenceId: string|null;
                 counterpartyUserId: string|null; journalStatus: JournalStatus }
LotView        { lotId: string; sourceAppCode: string; sourceType: string; sourceAgentId: string|null;
                 originalAmount: string; remainingAmount: string; createdAt: string }
AllocationView { lotId: string; sourceAppCode: string; sourceAgentId: string|null; amount: string; consumingAppCode: string }
JournalEntryLine { accountId: string; accountNo: string; accountType: AccountType; ownerType: OwnerType; ownerId: string;
                   direction: Direction; amount: string; appCode: string; balanceAfter: string }
JournalView    { journalId: string; journalType: JournalType; status: JournalStatus; appCode: string;
                 idempotencyKey: string; initiatedByUserId: string; initiatedByRole: string; subjectUserId: string|null;
                 referenceType: string|null; referenceId: string|null; reversalOfJournalId: string|null;
                 description: string|null; correlationId: string|null; postedAt: string; totalAmount: string; replayed: boolean }
JournalDetail  extends JournalView { entries: JournalEntryLine[]; lots: LotView[]; allocations: AllocationView[] }
AgentSummary   { userId: string; floatAccountId: string|null; floatBalance: string; creditLimit: string; available: string;
                 earningsAccountId: string|null; earningsBalance: string; status: AccountStatus;
                 floatPerApp: AppTotals[]; earningsPerApp: AppTotals[] }
AgentCustomer  { customerUserId: string; linkId: string; appCode: string; source: LinkSource; linkedAt: string;
                 totalLoadedByAgent: string; totalConsumed: string; commissionGenerated: string; currentBalance: string }
CustomerLookup { userId: string; displayName: string|null; maskedPhone: string|null; maskedEmail: string|null; apps: string[] }
AccountView    { accountId: string; accountNo: string; ownerType: OwnerType; ownerId: string; accountType: AccountType;
                 appCode: string|null; normalSide: Direction; balance: string; creditLimit: string; status: AccountStatus;
                 createdAt: string; updatedAt: string }
AdminUserWallet { userId: string; accounts: AccountView[]; perAppByAccount: { accountId: string; perApp: AppTotals[] }[];
                  agentLink: AgentLinkView|null }
Overview       { customerOutstanding: string; customerHeld: string; agentFloatOutstanding: string; agentEarningsOwed: string;
                 totalLiability: string; customerCount: number; agentCount: number;
                 perApp: { appCode: string; issued: string; purchased: string; consumed: string; refunded: string;
                           commission: string; expired: string }[];
                 lastReconciliation: ReconciliationRun|null }
WalletApp      { appCode: string; displayName: string; enabled: boolean; canIssue: boolean; canConsume: boolean; version: number }
AgentLinkView  { linkId: string; customerUserId: string; agentUserId: string; appCode: string; source: LinkSource;
                 status: LinkStatus; linkedAt: string; endedAt: string|null; endedBy: string|null }
AppSummaryRow  { appCode: string; issued: string; purchased: string; consumed: string; refunded: string; commission: string }
SettlementCell { sourceAppCode: string; consumingAppCode: string; amount: string }
ReconciliationRun { runId: string; startedAt: string; finishedAt: string|null; status: ReconciliationStatus;
                    accountsChecked: number; mismatchCount: number; mismatches: { kind: string; ref: string; expected: string; actual: string }[] }
HoldView       { holdId: string; userId: string; appCode: string; amount: string; capturedAmount: string; status: HoldStatus;
                 referenceType: string; referenceId: string; expiresAt: string; holdJournalId: string; closeJournalId: string|null }
```

## Endpoints → request/response
Customer (any authenticated user; identity = JWT sub):
- GET `/me` → WalletSummary
- GET `/me/transactions?app&direction&type&from&to&page&size` → PageResult<EntryView> (entries of CUSTOMER_WALLET account)
- GET `/me/transactions/{journalId}` → JournalDetail (404 unless subject is caller)

Agent (role AGENT or ASSOCIATE, else 403 FORBIDDEN):
- GET `/agent/me` → AgentSummary
- GET `/agent/me/transactions?account=FLOAT|EARNINGS&app&direction&from&to&page&size` → PageResult<EntryView> (default FLOAT)
- POST `/agent/loads` body `{ customerUserId: string, amount: string, appCode: string, note?: string }` + Idempotency-Key → JournalView
- GET `/agent/me/customers?page&size` → PageResult<AgentCustomer>
- GET `/agent/me/customers/{customerUserId}/statement?month&app&page&size` → a linked customer's statement for the month (NOT_FOUND unless actively linked to the caller); privilege `WALLET_AGENT_CUSTOMER_STATEMENT_READ` (1225)
- GET `/agent/me/customers/{customerUserId}/statement/months` → months with activity, newest first; privilege `WALLET_AGENT_CUSTOMER_STATEMENT_MONTH_READ` (1226)
- GET `/agent/me/earnings?app&from&to&page&size` → PageResult<EntryView>
- GET `/agent/customers/lookup?q=` (phone or email, min 5 chars) → CustomerLookup[]

Admin:
- GET `/admin/overview` → Overview
- GET `/admin/accounts?ownerType&ownerId&type&status&appCode&page&size` → PageResult<AccountView>
- GET `/admin/accounts/{accountId}/entries?app&direction&from&to&page&size` → PageResult<EntryView>
- GET `/admin/users/{userId}/wallet` → AdminUserWallet
- GET `/admin/journals?type&app&user&agent&status&from&to&page&size` → PageResult<JournalView>
- GET `/admin/journals/{journalId}` → JournalDetail
- POST `/admin/grants` `{ userId, amount, appCode, reason }` + key → JournalView
- POST `/admin/agents/{agentUserId}/float-topups` `{ amount, appCode, reason }` + key → JournalView
- PUT `/admin/agents/{agentUserId}/credit-limit` `{ creditLimit, reason }` → AccountView
- POST `/admin/adjustments` `{ accountId, direction: 'CREDIT'|'DEBIT' (CREDIT = increase holder balance), amount, appCode, reason }` + key → JournalView
- POST `/admin/journals/{journalId}/reverse` `{ reason }` + key → JournalView
- PUT `/admin/accounts/{accountId}/status` `{ status: 'ACTIVE'|'FROZEN', reason }` → AccountView
- **Removed 2026-11-10:** `/admin/commission-rules` (GET, POST, PUT) and privileges 871–873. The wallet holds no commission logic; the old rules are kept read-only in `commission_rule_archive` (V22). AGENT_COMMISSION journals posted before then stay readable and reversible.
- **Wallet apps come from UAM applications automatically**: the app code is the UAM application code everywhere. The wallet registers every active UAM application that has no `wallet_app` row (at startup, every 5 minutes, and once when a request names an unknown code), with display name = the UAM application name and the flags from `railcab.wallet.auto-register-apps.*` (default enabled, may issue, may consume). An existing row, even one an admin switched off, is never changed. A UAM outage skips the round (existing apps keep working). The admin screen is gone; `GET /admin/apps`, `GET /admin/apps/available`, `POST /admin/apps` and `PUT /admin/apps/{appCode}` remain for API use. The readiness check `WALLET_APP_REGISTERED` carries no `fixPath` any more.
- GET `/admin/apps` → WalletApp[]
- PUT `/admin/apps/{appCode}` `{ displayName, enabled, canIssue, canConsume, version }` → WalletApp
- GET `/admin/agent-links?customer&agent&status&page&size` → PageResult<AgentLinkView>
- PUT `/admin/agent-links/{linkId}` `{ action: 'REASSIGN'|'END', newAgentUserId?, reason }` → AgentLinkView
- GET `/admin/reports/app-summary?from&to` → AppSummaryRow[]
- GET `/admin/reports/inter-app-settlement?from&to` → SettlementCell[]
- GET `/admin/reconciliation/runs?page&size` → PageResult<ReconciliationRun>

Internal (service token only):
- GET `/internal/users/{userId}/balance` → WalletSummary
- GET `/internal/earnings/{AGENT|FRANCHISE}/{ownerId}/balance` → PayoutBalanceView; `…/entries?state=AVAILABLE|PENDING&app&from&to&page&size` → PageResult<EntryView> of the earnings account or its `*_PENDING` twin; `…/payouts?page&size` → PageResult<PayoutView>. Organization required (400 `TENANT_REQUIRED`). Read-only; used by Rider_FranchiseService "my earnings" / "my payouts", which checks who may see the owner (since 2026-11-10).
- POST `/internal/consume` `{ userId, appCode, amount, referenceType, referenceId, description? }` + key → JournalView
- POST `/internal/holds` `{ userId, appCode, amount, referenceType, referenceId, ttlSeconds? }` + key → HoldView
- POST `/internal/holds/{holdId}/capture` `{ amount }` + key → HoldView ; POST `/internal/holds/{holdId}/release` + key → HoldView
- POST `/internal/refunds` `{ originalJournalId, amount, reason }` + key → JournalView
- POST `/internal/grants` `{ userId, appCode, amount, reason, referenceType, referenceId }` + key → JournalView (ADMIN_GRANT journal: Dr SYS_ISSUANCE[app] / Cr CUSTOMER_WALLET, new lot, initiatedBy SERVICE; app must be enabled + canIssue; used for app rewards such as `MATRIMONY_REFERRAL`)
- POST `/internal/ride-settlements` `{ payerUserId, payeeUserId, appCode, amount, platformFee, referenceType, referenceId, description? }` + key + **organization required** (400 `TENANT_REQUIRED`; since 2026-11-09) → JournalView (RIDE_SETTLEMENT journal: Dr payer's CUSTOMER_WALLET `amount` / Cr payee's CUSTOMER_WALLET `amount - platformFee` with a new RIDE_EARNING lot / Cr SYS_APP_REVENUE[app] `platformFee`; all or nothing; app must be enabled + canConsume; capped like a consume; no agent commission; corrected by admin reversal, not `/internal/refunds`)
- POST `/internal/purchases` `{ userId, appCode, amount, paymentId }` + key → JournalView (PURCHASE_DISABLED by default)
- POST `/internal/opening-balances` `{ userId, appCode, amount, sourceSystem, sourceRef }` + key → JournalView (OPENING_BALANCE journal: Dr SYS_OPENING_BALANCE[app] / Cr CUSTOMER_WALLET, new lot (source OPENING_BALANCE), initiated by SERVICE, tenant from `X-Tenant-Id`; amount > 0; app must be enabled (no canIssue needed, nothing is issued); posts to a frozen account too; at most one POSTED opening balance per user and app, a second one under another key is 409 `IDEMPOTENCY_CONFLICT`; reversible only through an admin reversal, which frees the slot. Used once by Payment's `ops/reconcile-wallet-balances.sh`, with the Payment wallet account id as key and `sourceRef`)
- POST `/internal/refund-credits` `{ userId, appCode, amount, paymentId, refundId }` + key (use `REFUND:<refundId>`) → JournalView (REFUND_CREDIT journal: Dr SYS_REFUND_CLEARING[app] / Cr CUSTOMER_WALLET, new lot (source REFUND_CREDIT), initiated by SERVICE; for a refund of a payment taken outside the wallet whose destination is the wallet, so unlike `/internal/refunds` it needs no original wallet journal; not gated by `purchase-enabled`; app must be enabled; reference = the refund id; reversible by an admin reversal). Used by Payment's `PaymentRefundService`
- POST `/internal/franchise-commissions` `{ appCode, franchiseId, eventId, shares: [{ userId, party, amount }] }` + key + **organization required** (token claim or `X-Tenant-Id`, else 400 `TENANT_REQUIRED`; since 2026-11-09) (use the franchise ledger's event id, e.g. `MARRIAGE_CONFIRMED:<proposalId>`) → JournalView (FRANCHISE_COMMISSION journal: Dr SYS_COMMISSION_EXPENSE[app] (the total) / Cr each recipient's CUSTOMER_WALLET, a new lot each (source FRANCHISE_COMMISSION), initiated by SERVICE; 1 to 20 shares, a recipient named twice is summed into one credit, `party` (OWNER, AGENT, REFERRER ...) is kept for the record; the platform's share and the tax are not moved and stay in the app's revenue; not gated by `purchase-enabled`; app must be enabled; reference type `FRANCHISE_EVENT`, reference = the event id, one journal per event per organization (unique index, V11); posts to a frozen wallet too; reversible by an admin reversal). Used by Rider_FranchiseService when `franchise.wallet.enabled` is on.
- POST `/internal/franchise-agent-allocations` `{ userId, appCode, franchiseId, memberId, amount }` + key (use `FRANCHISE_AGENT:<memberId>`) → JournalView (FRANCHISE_AGENT_ALLOCATION journal: Dr SYS_FRANCHISE_ALLOCATION[app] / Cr the agent's CUSTOMER_WALLET (their one central wallet), a new lot (source FRANCHISE_AGENT_ALLOCATION), initiated by SERVICE; the amount Rider_FranchiseService computed for the agent (how it is computed is described in Rider_FranchiseService/README.md; the wallet only books it), credited when they join; tenant must be named (token claim or `X-Tenant-Id`, never the default); amount > 0; app must be enabled (no canIssue, not gated by `purchase-enabled`); reference type `FRANCHISE_AGENT`, reference = the membership id, one allocation per membership per organization (unique index, V14; another key for the same membership is 409 `IDEMPOTENCY_CONFLICT`); posts to a frozen wallet too; reversible by an admin reversal). Used by Rider_FranchiseService when an agent is added to a franchise.
- POST `/internal/sales`, `/internal/sales/refunds`, `/internal/sales/lookups` and `/internal/sales/offline-handovers` exist (SALE / SALE_REFUND journals booked by Rider_FranchiseService). They are not repeated here: the request and answer shapes, including the v2 sale body (`eventType`, `partyType` + `partyId` per share), are in Rider_WalletService/README.md ("Sales and their refunds") and docs/FRANCHISE_PLAN.md ("Wallet sale request v2").
- POST `/internal/agent-links` `{ customerUserId, agentUserId, appCode, source }` → AgentLinkView (idempotent: returns existing ACTIVE link). **Kept for old callers as a no-op (the switch `railcab.wallet.agent-commission.enabled` was removed 2026-11-10): nothing is stored and it still answers success (the existing ACTIVE link, else the requested link with status ENDED, not stored).**
- POST `/internal/agent-activations` `{ customerUserId, appCode, referenceId }` + key → null. **Kept for old callers; it validates the input and always answers `null` (the commission engine was removed 2026-11-10): the agent's activation commission is a franchise plan event (`MATRIMONY_ACTIVATION`, see docs/OPERATING_MODEL_DESIGN.md), and matrimony no longer calls this endpoint.**

## Sales: `/internal/sales` (v2, 2026-11-09; docs/FRANCHISE_PLAN.md "Build contract")
Service token; organization required (token claim or `X-Tenant-Id`, else 400 `TENANT_REQUIRED`). Booked by Rider_FranchiseService.
```ts
SaleShare  { party?: 'PLATFORM'|'OWNER'|'AGENT'|'REFERRER'|'CUSTOMER_POOL'|'MEMBER_CASHBACK'|'PROVIDER'|'TAX';   // the role, kept for the record
             userId?: string;                                                                                // v1: the person
             partyType?: 'USER'|'AGENT'|'FRANCHISE'|'PROVIDER'|'PLATFORM'|'TAX'|'CUSTOMER_POOL';            // v2: decides the account
             partyId?: string;                                                                               // v2: user, agent or franchise id
             amount: string }
SaleRequest { appCode: string; requestType: string; eventId: string; gross: string;
              source: 'WALLET'|'GATEWAY'|'CASH'|'OFFLINE'; payerUserId?: string; shares: SaleShare[] /* 1..16, add up to gross */;
              eventType?: string /* v2, e.g. RIDE_COMPLETED, kept in the journal metadata */ }
```
- **v1 shape** (`party` + `userId`, no `partyType`): unchanged meaning. PLATFORM → `SYS_APP_REVENUE`, TAX → `SYS_TAX_PAYABLE`,
  CUSTOMER_POOL → `SYS_CUSTOMER_POOL`, PROVIDER → `DRIVER_EARNINGS` (dues first), every person's role (OWNER, AGENT, REFERRER,
  MEMBER_CASHBACK) → that person's `CUSTOMER_WALLET` (a `SALE_SHARE` lot). No `userId` → `SYS_UNASSIGNED_SHARES`.
- **v2 shape** (`partyType` + `partyId`; `party` optional, derived: FRANCHISE → OWNER, AGENT → AGENT, others → same name; a USER share must
  name its role): USER → `CUSTOMER_WALLET`, AGENT → `AGENT_EARNINGS` (payable), **FRANCHISE → `FRANCHISE_EARNINGS`** (owner type
  FRANCHISE, created on first use), PROVIDER → `DRIVER_EARNINGS`, system types as above (no `partyId` allowed). No `partyId` →
  unassigned. A role that contradicts the type (e.g. PLATFORM with FRANCHISE) is 400 `VALIDATION_ERROR`. If both `partyId` and
  `userId` are sent, `partyId` wins.
- **Settlement:** the answer is the SALE `JournalView`; the journal's settlement is PENDING when the source is in
  `railcab.wallet.settlement.pending-sources` (default GATEWAY, CASH) and a share names someone: those shares sit in the
  `*_PENDING` twin of their account (not spendable, not payable). WALLET and OFFLINE are SETTLED at once.
- POST `/internal/sales/{eventId}/settle` + key (use `sale-settle:<eventId>`) → JournalView (SALE_SETTLEMENT: Dr each pending twin / Cr
  its payable account; a wallet share gets its lot now, a provider's share recovers dues first). Idempotent on the key **and** on
  the sale: a settled sale (or one booked settled) answers its settlement (or the sale) with `replayed=true`. 404 no sale for the
  event; 409 `SALE_NOT_PENDING` when it was cancelled. **Callers (wave 2):** Rider_PaymentService on gateway capture; the cash
  handover for CASH sales.
- POST `/internal/sales/{eventId}/cancel` `{ reason }` + key (use `sale-cancel:<eventId>`) → JournalView (REVERSAL of the whole sale;
  settlement CANCELLED; the event id is free again). Idempotent on the key and on the sale; 409 `SALE_NOT_PENDING` for a settled sale.
- POST `/internal/sales/refunds`: 400 `VALIDATION_ERROR` for a PENDING sale (cancel it instead); after settlement it takes each part
  back from the payable account the settlement credited.
- A sale PENDING longer than `railcab.wallet.settlement.stale-after` (default P3D) raises a daily `STALE_SETTLEMENT` wallet alert.
- Holding is switched by `railcab.wallet.settlement.hold-enabled` (default true; false = every sale SETTLED at once). An empty
  `pending-sources` binds as an empty list and is read as the default (GATEWAY, CASH); it no longer switches holding off.
- **Gateway sales** are settled by Rider_PaymentService: on capture it calls `/settle` (key `sale-settle:<eventId>`), on
  FAILED/EXPIRED `/cancel` (key `sale-cancel:<eventId>`, skipped when the same ride/reference was captured after all), from a
  durable request table with backoff; a 404 on settle (sale booked after the capture) is retried. Event id of a payment:
  ride `ride-completed:<rideId>`, matrimony (`sourceService=matrimonial-api`) `MATRIMONY:SALE:<sourceReference>`, food
  (`sourceService=food-delivery-platform`, reserved) `food-order-delivered:<sourceReference>`.
- **Cash sales** settle inside the wallet (`CashSaleSettlementJob`, every `railcab.wallet.settlement.cash-interval-ms`, default 5 min):
  the driver kept the fare; the company's part was taken from their DRIVER_EARNINGS (in hand at once) or booked to DRIVER_DUES.
  Per driver, oldest first, a PENDING cash sale settles once the dues it charged are recovered
  (`recovered = max(0, dues charged by the pending cash sales - DRIVER_DUES balance)`); a sale that charged no dues settles at
  the next run. There is no separate driver cash handover today (`/agent/cash-handovers` is staff COLLECTOR_CASH); unpaid dues
  leave the sale PENDING and the STALE_SETTLEMENT alert reports it.

## Payouts (agents and franchises, 2026-11-09)
```ts
PayoutRequest     { appCode: string; amount: string; note?: string }      // + Idempotency-Key
PayoutView        { payoutId: string; ownerType: 'AGENT'|'FRANCHISE'; ownerId: string; accountType: 'AGENT_EARNINGS'|'FRANCHISE_EARNINGS';
                    appCode: string; amount: Money; status: PayoutStatus; note: string|null; requestedBy: string;
                    changeRequestId: string|null; approvedBy: string|null; payoutJournalId: string|null; returnJournalId: string|null;
                    bankReference: string|null; statusReason: string|null; createdAt: string; updatedAt: string; replayed: boolean }
PayoutBalanceView { ownerType; ownerId; settled: Money; pending: Money; reserved: Money; available: Money }
```
- POST `/me/payouts` (WALLET_AGENT_PAYOUT_CREATE) → PayoutView: the caller's AGENT_EARNINGS. GET `/me/payouts?page&size` (…_LIST) →
  PageResult<PayoutView>; GET `/me/payouts/balance` (…_BALANCE_READ) → PayoutBalanceView.
- POST/GET `/me/franchises/{franchiseId}/payouts`, GET `…/balance` (WALLET_FRANCHISE_PAYOUT_*): the franchise must be in the token's
  `franchiseIds` claim, else 403.
- Amount ≤ settled earnings − reserved (payouts waiting for approval), else 409 `INSUFFICIENT_BALANCE`; pending earnings never count.
  A repeat under the same key answers the same payout (`replayed=true`); another body under it is 409 `IDEMPOTENCY_CONFLICT`.
- At or above `railcab.wallet.payout.approval-threshold` (default 0 = every payout) the payout is sent to Rider_WorkflowService with
  the caller's token (maker), subject type `WALLET_EARNINGS_PAYOUT`, flow `wallet-payout-approval`; the approval process calls
  POST `/internal/payouts/approvals/apply` (service token) with the signed request: the wallet posts EARNINGS_PAYOUT once (Dr earnings
  / Cr `SYS_PAYOUT_CLEARING[app]`); the requester can not approve (409 `FOUR_EYES_REQUIRED`). Below the threshold it is APPROVED at once.
  If Workflow can not be reached nothing is kept (503) and the same key can be retried.
  The flow is bundled in Rider_WorkflowService (`processes/wallet-payout-approval.bpmn20.xml`): one "Review payout" step offered
  to the `WALLET_APPROVER` role (as `wallet-approval`), four eyes, no engine callback (ChangeRequestService calls the apply URL,
  which must be in `workflow.change-requests.callback-allowed-hosts`). Submitting needs no privilege inside Workflow (the wallet
  calls it directly with the requester's token; any signed-in staff account may be a maker), but Workflow refuses tokens carrying
  CUSTOMER, DRIVER or VENDOR roles: an agent or franchise owner whose account also holds one of those can not submit until that
  rule changes. Reviewers need the `WALLET_APPROVER` role plus the change-request approve/reject privileges at the gateway.
- Staff (caller's organization only): GET `/admin/payouts?ownerType&ownerId&status&page&size`, GET `/admin/payouts/{payoutId}`,
  PUT `…/paid` `{ bankReference }` (APPROVED → PAID), PUT `…/returned` `{ reason }` + key (APPROVED|PAID → RETURNED, EARNINGS_PAYOUT_RETURN
  puts the money back once), PUT `…/rejection` `{ reason }` (PENDING_APPROVAL → REJECTED, e.g. refused in Change Requests). Wrong state:
  409 `PAYOUT_STATE`.

## Privileges (ids 850–880, names exactly as in design doc §11; payouts 1247–1257, first 1207–1217 and renumbered at the merge with master)
## Web
- One standalone app, `realboom-wallet-web` (agents and admins only; it signs in against UAM itself). Agent screens are under `/agent` (i18n `agentWallet.*`) and admin screens under `/admin` (i18n `adminWallet.*`). Login and shell text is under `walletApp.*`.
- Screen keys and permission keys are exactly as in design doc §12. The audit channel is `WALLET_WEB`.
- API base: `environment.walletApiUrl` (`<gateway host>/api/v1/wallet`).

## Clients (built)
| Client | Calls | Notes |
|---|---|---|
| realboom-wallet-web (agents, admins) | `/agent/**`, `/admin/**` | User JWT; audit channel `WALLET_WEB` |
| Rider_CustomerApp (Flutter) | `/me`, `/me/transactions`, `/me/transactions/{journalId}` | User JWT; no userId; no `X-Application-Code` |
| matrimonial-flutter | same as the customer app | Only balance source in the app |
| matrimonial-api | `/internal/consume`, `/internal/refunds`, `/internal/grants`, `/internal/agent-links`, `/internal/agent-activations` | Service token; idempotency keys per design §9.3; `INSUFFICIENT_BALANCE` → `INSUFFICIENT_CREDITS` (409) |
| Rider_RideService | `/internal/ride-settlements` | Service token; key `ride-settlement:<rideId>`; organization in `X-Tenant-Id`; `INSUFFICIENT_BALANCE` → the ride moves to PAYMENT_FAILED |
| Rider_CustomerService | `/internal/grants` | Service token; key `welcome-credits:<customerId>`; organization in `X-Tenant-Id`; reference type `WELCOME_CREDITS` |
