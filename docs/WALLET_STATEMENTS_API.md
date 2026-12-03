# Wallet statements API

Bank-statement style history per account and calendar month, served by Rider_WalletService. All responses use the usual
envelope `{success, responseObject, ...}`; errors carry `errorCode`. Gateway base: `/api/v1/wallet`.

## Concepts
- "Credit" = a movement that INCREASES the account balance, "debit" = DECREASES it. `opening + credits - debits = closing`.
- Amounts are 2-decimal strings; instants are ISO-8601 UTC. Months are cut at midnight in the service zone
  (`railcab.wallet.statement.zone`, default `Asia/Kolkata`); `period.from` (inclusive) and `period.to` (exclusive) are UTC.
- `account` selector (own statements): `WALLET` (default), `HELD`, `FLOAT`, `EARNINGS`. A franchise owner/agent uses `WALLET`
  (commission is credited there). A person with no such account yet gets an empty statement (accountId null, zeros).
- `app` optional filter. With an app filter the balances are what that app's entries add up to (the real balance is pooled).
- Lines are ordered oldest first (posted_at, id); `balanceAfter` is the running balance.

## Endpoints
| Method and path | Privilege | Notes |
|---|---|---|
| GET `/me/statement?month=YYYY-MM&account=&app=&page=&size=` | WALLET_SELF_STATEMENT_READ | month default = current; size default 50, max 200 |
| GET `/me/statement/months?account=` | WALLET_SELF_STATEMENT_MONTH_LIST | months with activity, newest first |
| GET `/me/statement/summary?year=YYYY&account=&app=` | WALLET_SELF_STATEMENT_SUMMARY_READ | 12 rows |
| GET `/me/statement/export?format=csv\|pdf&month=&account=&app=` | WALLET_SELF_STATEMENT_EXPORT_READ | file download |
| GET `/admin/accounts/{accountId}/statement?month=&app=&page=&size=` | WALLET_ADMIN_STATEMENT_READ | own organization only |
| GET `/admin/accounts/{accountId}/statement/months` | WALLET_ADMIN_STATEMENT_MONTH_LIST | |
| GET `/admin/accounts/{accountId}/statement/summary?year=` | WALLET_ADMIN_STATEMENT_SUMMARY_READ | |
| GET `/admin/accounts/{accountId}/statement/export?format=&month=` | WALLET_ADMIN_STATEMENT_EXPORT_READ | |
| GET `/admin/users/{userId}/statement?account=&month=&page=&size=` | WALLET_ADMIN_USER_STATEMENT_READ | |

## Statement shape (`responseObject`)
```
account {accountId, accountNo, accountType, ownerId, appCode, currency:"INR", normalSide}
period {month, from, to, timezone}
openingBalance, closingBalance
totals {credits, debits, count}            // whole month, not the page
categories [{category, credits, debits, count}]   // whole month
reconciled                                 // false => show a warning; the server logged it at ERROR
lines [{entryId, postedAt, description,
        reference {journalId, referenceType, referenceId, reversalOfJournalId, journalStatus, correlationId},
        journalType, category, appCode, credit|null, debit|null, balanceAfter,
        franchise|null {eventId, franchiseId, shares [{party, partyRef, amount, planId, planVersion}]}}]
page, size, totalLines, totalPages, generatedAt
```
Categories: TOP_UP, ADMIN_GRANT, SPEND, HOLD, REFUND, COMMISSION, FRANCHISE_COMMISSION, PARTNER_FLOAT_DEBIT, PARTNER_FLOAT_CREDIT,
PARTNER_FLOAT_SETTLEMENT (see WALLET_FLOAT_API.md), TRANSFER, RIDE, OFFLINE_CASH,
ADJUSTMENT, REVERSAL, OPENING_BALANCE, OTHER (translate labels in the app; keep the codes).
A reversal is its own line (opposite side) with `reference.reversalOfJournalId`; the original has `journalStatus=REVERSED`.
Franchise trace: `reference.referenceType=FRANCHISE_EVENT`, `referenceId` and `franchise.eventId` = the franchise ledger event id;
match the franchise ledger entry by (eventId, party, partyRef = the person). Only the caller's own share is returned.

Months: `{account, timezone, months:[{month, count}]}`. Year summary: `{account, year, timezone, openingBalance, closingBalance,
months:[{month, openingBalance, credits, debits, closingBalance, count}], reconciled}`.

## Export
CSV: UTF-8, no BOM, CRLF, header + opening row + lines + closing row, formula-injection safe (text cells starting with
`= + - @ tab CR` get a leading `'`). PDF: A4, base-14 fonts, English labels only (non-Latin-1 characters print as `?`),
footer "Computer-generated statement". Cap `railcab.wallet.statement.max-export-lines` (20000) -> HTTP 413 `STATEMENT_TOO_LARGE`.
Download with an authenticated fetch (blob), not a plain link. Each export is audited (who, account, month, format).

## Errors
400 `VALIDATION_ERROR` (bad month/year/format/account/app), 404 `NOT_FOUND` (account not in the caller's organization),
413 `STATEMENT_TOO_LARGE`, 403 from the gateway without the privilege.

## Screens (suggested)
| Screen | Screen key | Permission key | Privileges (any one unlocks) |
|---|---|---|---|
| My wallet statement (customer, franchise owner, agent) | `wallet.my-statement` | `view_my_statement` | WALLET_SELF_STATEMENT_READ |
| Admin account statement | `wallet.account-statement` | `view_account_statement` | WALLET_ADMIN_STATEMENT_READ |
Actions: month picker -> `*_MONTH_LIST`; year tab -> `*_SUMMARY_READ`; CSV/PDF buttons wrapped in `*rouHasPrivilege` of the
`*_EXPORT_READ` code. Map the keys in `ROU_PERMISSION_PRIVILEGES`. Add `statement` handling to the role-builder area map is NOT
needed (`wallet` segment already mapped).

## Granting
New privileges are granted to SUPER_ADMIN only. Customers need the four `WALLET_SELF_STATEMENT_*` codes added to the customer
bootstrap role (`BootstrapRoleConstants` in Rider_UAM) or granted to their roles; franchise owner/agent roles likewise.
