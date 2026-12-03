# Wallet partner float API

The prepaid float of a franchise partner (owner) or franchise agent/driver, with an optional credit limit, served by
Rider_WalletService. Design: `docs/FRANCHISE_NETWORK_DESIGN.md` section 6.1. A float is the user's `AGENT_FLOAT` account
(one per user per organization, created on first use). All responses use the usual envelope
`{success, responseObject, message, errorCode}`. Gateway base: `/api/v1/wallet`. The organization is always the `tenantId` of the
token; a screen never sends it.

## Concepts
- `balance` is the prepaid amount; it is negative while the credit limit is in use.
- `creditLimit` is how far below zero the balance may go (0.00 = no credit). `available = balance + creditLimit` is what can still be
  charged. `creditUsed = max(0, -balance)`.
- A charge (sale/fee debit, settlement debit) that would take the balance below `-creditLimit` is refused: **409
  `FLOAT_LIMIT_EXCEEDED`**, nothing is posted. The check runs under the account lock, so parallel charges cannot overdraw.
- `alertThreshold` (optional): when a posting takes the balance from at/above it to below it, the holder gets ONE notice (NMS
  template `WALLET_FLOAT_LOW_BALANCE`); a refused charge sends `WALLET_FLOAT_LIMIT_EXCEEDED`. The float also appears in the
  below-alert list while `balance < alertThreshold` and the status is ACTIVE.
- `status`: ACTIVE, FROZEN, CLOSED. Frozen or closed floats refuse charges AND credits (409 `ACCOUNT_FROZEN`). Freeze/unfreeze is the
  existing `PUT /admin/accounts/{accountId}/status` (`WALLET_ADMIN_ACCOUNT_STATUS_UPDATE`).
- Amounts are 2-decimal strings (`"1250.00"`); times are ISO-8601 UTC. Every posting needs an `Idempotency-Key` header (max 100
  characters): a retry with the same key and body returns the original journal with `replayed:true`; the same key with another
  body is 409 `IDEMPOTENCY_CONFLICT`.

## Float summary shape (`responseObject`)
```
userId, accountId|null, status, balance, creditLimit, available, creditUsed,
alertThreshold|null, belowAlert (boolean),
creditLimitSetBy|null, creditLimitSetAt|null, creditLimitReason|null, accountVersion
```
A holder without a float yet: `accountId:null`, zeros, `status:"ACTIVE"`.

## Journal shape (postings)
`{journalId, journalType, status, appCode, idempotencyKey, initiatedByUserId, initiatedByRole, subjectUserId, referenceType,
referenceId, reversalOfJournalId, description, correlationId, postedAt, totalAmount, replayed}`.
`journalType` is `PARTNER_FLOAT_DEBIT`, `PARTNER_FLOAT_CREDIT`, `PARTNER_FLOAT_SETTLEMENT` or `AGENT_FLOAT_TOPUP`.

## Endpoints for screens (signed-in users, gateway-enforced privileges)
| Method and path | Privilege | Notes |
|---|---|---|
| GET `/float/me` | WALLET_PARTNER_FLOAT_SELF_READ | the caller's own float summary |
| GET `/me/statement?account=FLOAT&month=&page=&size=` | WALLET_SELF_STATEMENT_READ | own float statement; see `WALLET_STATEMENTS_API.md` |
| GET `/admin/partner-floats/{userId}` | WALLET_ADMIN_PARTNER_FLOAT_READ | any holder of the organization |
| GET `/admin/partner-float-alerts?page=&size=` | WALLET_ADMIN_PARTNER_FLOAT_ALERT_LIST | paged `{content:[summary], page, size, totalElements, totalPages}`, lowest balance first, only ACTIVE floats below their threshold |
| PUT `/admin/partner-floats/{userId}/alert-threshold` | WALLET_ADMIN_PARTNER_FLOAT_ALERT_UPDATE | body `{threshold:"500.00"|null, reason}`; null clears; returns the summary |
| PUT `/admin/agents/{userId}/credit-limit` | WALLET_ADMIN_AGENT_CREDIT_LIMIT_UPDATE | body `{creditLimit:"5000.00", reason}` (reason mandatory); returns the account (`balance`, `creditLimit`, `status` ...); refused when the balance is already below minus the new limit; audited with before/after |
| POST `/admin/agents/{userId}/float-topups` | WALLET_ADMIN_AGENT_FLOAT_TOPUP | body `{amount, appCode, reason}`; Idempotency-Key; large amounts need the existing second-person approval (`WALLET_ADMIN_APPROVAL_FLOAT_TOPUP_CREATE`) |
| POST `/admin/partner-floats/{userId}/settlements` | WALLET_ADMIN_PARTNER_FLOAT_SETTLEMENT_CREATE | body `{appCode, amount, direction:"DEBIT"|"CREDIT", reason}`; Idempotency-Key; DEBIT draws the float down (limit applies), CREDIT builds it up |
| POST `/admin/adjustments` | WALLET_ADMIN_ADJUSTMENT_CREATE | body `{accountId, direction, amount, appCode, reason}`; accountId from the summary; the existing adjustment works on floats |
| GET `/admin/accounts/{accountId}/statement` | WALLET_ADMIN_STATEMENT_READ | admin view of a float statement |
| PUT `/admin/accounts/{accountId}/status` | WALLET_ADMIN_ACCOUNT_STATUS_UPDATE | body `{status:"ACTIVE"|"FROZEN", reason}` |

## Internal endpoints (franchise service and other services)
Service token only (blocked at the gateway). The organization MUST be named by the service JWT `tenantId` claim or the `X-Tenant-Id`
header; there is no default (missing or malformed = 400). Header `Idempotency-Key` required on every POST. Use a stable key per
business event (for example the sale id) so a retry never charges twice.

| Method and path | Body | Result |
|---|---|---|
| GET `/internal/partner-floats/{userId}` | | float summary |
| POST `/internal/partner-floats/debits` | `{userId, appCode, amount, referenceType, referenceId, description?}` | `PARTNER_FLOAT_DEBIT`: Dr float, Cr app revenue. 409 `FLOAT_LIMIT_EXCEEDED`, 409 `ACCOUNT_FROZEN` |
| POST `/internal/partner-floats/credits` | same | `PARTNER_FLOAT_CREDIT`: gives a fee or sale back |
| POST `/internal/partner-floats/top-ups` | same (`description` = reason) | `AGENT_FLOAT_TOPUP` for money received outside the wallet; the app must be allowed to issue credits |
| POST `/internal/partner-floats/settlements` | `{userId, appCode, amount, direction, referenceType, referenceId, description?}` | `PARTNER_FLOAT_SETTLEMENT`; `direction` is the float's side |

Commission earned by a franchise event is NOT posted here: it stays `POST /internal/franchise-commissions`, which credits the
person's wallet (`CUSTOMER_WALLET`).

## Errors (HTTP 409 unless noted; body has `errorCode`)
`FLOAT_LIMIT_EXCEEDED`, `ACCOUNT_FROZEN`, `IDEMPOTENCY_CONFLICT`, `APP_NOT_ENABLED`, `INSUFFICIENT_BALANCE` (adjustments and agent
loads), `CUSTOMER_NOT_FOUND` (404, holder is not a member of the organization, admin calls), `APPROVAL_REQUIRED`;
400 `VALIDATION_ERROR` / `IDEMPOTENCY_KEY_REQUIRED` (also: internal call without an organization); 403 from the gateway without the
privilege. Show `FLOAT_LIMIT_EXCEEDED` as "Not enough float and credit; top up or ask for a higher credit limit". Keep error codes
untranslated and map them to labels.

## Statement categories
Float lines use `PARTNER_FLOAT_DEBIT`, `PARTNER_FLOAT_CREDIT`, `PARTNER_FLOAT_SETTLEMENT` (plus `TOP_UP`, `ADJUSTMENT`, `REVERSAL` as before).

## Suggested screens (Rider_Web / Rider_AdminWeb)
Follow the CLAUDE.md rules: translate every string in all 7 languages (namespaces `wallet.float.*` in Rider_Web,
`adminWalletFloat.*` in Rider_AdminWeb), report a screen-view audit event, add a QA screen line, wrap every action in
`*rouHasPrivilege`.

| Screen | Screen key (audit) | Permission key | Privileges that unlock it (any one) | Content |
|---|---|---|---|---|
| My float (Rider_Web, partner and franchise agent) | `wallet.my-float` | `view_my_float` | `WALLET_PARTNER_FLOAT_SELF_READ` | cards: balance, credit limit, available, credit used; status badge; low-balance banner when `belowAlert`; link to the float statement (`/me/statement?account=FLOAT`) |
| Partner floats (Rider_AdminWeb, admin) | `adminWallet.partner-floats` | `view_partner_floats` | `WALLET_ADMIN_PARTNER_FLOAT_ALERT_LIST`, `WALLET_ADMIN_PARTNER_FLOAT_READ` | table of floats below their threshold (alerts list), lookup of any partner by user id |
| Partner float detail (admin) | `adminWallet.partner-float-detail` | `view_partner_floats` | `WALLET_ADMIN_PARTNER_FLOAT_READ` | summary; actions each in `*rouHasPrivilege`: Top up (`WALLET_ADMIN_AGENT_FLOAT_TOPUP`), Set credit limit with reason (`WALLET_ADMIN_AGENT_CREDIT_LIMIT_UPDATE`), Set alert threshold (`WALLET_ADMIN_PARTNER_FLOAT_ALERT_UPDATE`), Settle (`WALLET_ADMIN_PARTNER_FLOAT_SETTLEMENT_CREATE`), Adjust (`WALLET_ADMIN_ADJUSTMENT_CREATE`), Freeze/unfreeze (`WALLET_ADMIN_ACCOUNT_STATUS_UPDATE`), Statement (`WALLET_ADMIN_STATEMENT_READ`) |

Map the permission keys in `ROU_PERMISSION_PRIVILEGES` (`rou-privilege-map.ts`) to the privilege names above. Generate an
Idempotency-Key (uuid) once per form submit and reuse it on a retry.

## Privileges added (catalog ids 1117-1121, granted to SUPER_ADMIN only)
| Id | Name | Operation | Needed by |
|---|---|---|---|
| 1117 | WALLET_PARTNER_FLOAT_SELF_READ | READ | partners and franchise agents (the role that signs in to Rider_Web to see their float) |
| 1118 | WALLET_ADMIN_PARTNER_FLOAT_READ | READ | finance / franchise managers (View) |
| 1119 | WALLET_ADMIN_PARTNER_FLOAT_ALERT_LIST | LIST | finance / franchise managers (View) |
| 1120 | WALLET_ADMIN_PARTNER_FLOAT_ALERT_UPDATE | UPDATE | finance (Manage) |
| 1121 | WALLET_ADMIN_PARTNER_FLOAT_SETTLEMENT_CREATE | CREATE | finance (Manage) |

Credit limit, top-up, adjustment, status and statements reuse the existing wallet privileges listed in the tables above.

## NMS templates the owner must create
`WALLET_FLOAT_LOW_BALANCE` and `WALLET_FLOAT_LIMIT_EXCEEDED`, addressed by user id (`userIds`), variables `balance`, `threshold`,
`creditLimit`, `attemptedAmount` (empty text when not applicable). Origin on every message: source service `rider-wallet`, event code,
triggering user = the holder, entity `WALLET_FLOAT_ACCOUNT` + account id, correlation id, organization.
