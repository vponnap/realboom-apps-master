# Franchise core API contract (Rider_FranchiseService, shadow mode)

Source of truth for the franchise money-rule screens. Built from the code in `Rider_FranchiseService`; field names, enumerations and error texts below are exact. Nothing here moves money: ledger entries are a shadow calculation, payout approval records a decision only.

Base path (through the gateway): `/api/v1/franchise`. Every call needs a UAM bearer token; **the organization is the token's `tenantId` claim and is never sent**. The person is the token subject and is never sent either.

## 1. Conventions

### Envelope

Every answer is `CommonResponseObject`:

```json
{ "success": true, "message": "Success", "responseObject": { }, "errorCode": null, "timestamp": null }
```

`POST` and `PUT` bodies are `{ "requestObject": { ...fields below... } }`. `GET` uses query parameters. An **unknown field inside `requestObject` is refused with 400** (this is how a `tenantId` or `partyUserId` in a body is rejected). Enumerations are accepted in any case (`fixed`, `FIXED`) and are answered in upper case. Days are `yyyy-MM-dd` text (UTC days). Money is a JSON number with two decimals (`BigDecimal`, never floating point in the service): send `100000` or `100000.50`; at most two decimals.

### Errors

| HTTP | `errorCode` | When | `responseObject` |
|---|---|---|---|
| 400 | `VALIDATION_ERROR` | A field breaks its format rule (Bean Validation) | list of `{ "field": "terms.feeType", "message": "must be FIXED or PERCENTAGE" }`; `message` is "Validation failed" |
| 400 | `INVALID` | A rule of the domain is broken (values do not fit together, lines do not add up, bad enum text, bad day) | none; `message` says what |
| 400 | none | Body missing `requestObject`, unknown field, malformed JSON | none |
| 403 | `FORBIDDEN` | You decided your own payout request | none |
| 404 | `NOT_FOUND` | Unknown id, unknown franchise, or the row belongs to another organization (answered alike) | none |
| 409 | `CONFLICT` | Overlapping period, stale `version`, change to a rule in force, balance too low for a payout, payout already decided the other way | none |
| 503 | `DOWNSTREAM_UNAVAILABLE` | A dependency is down (only the older franchise endpoints) | none |

Gateway answers (401 not signed in, 403 no privilege) come before these and use the platform's own envelope.

### Paging

Lists take `page` (zero-based, default `0`) and `size` (default `20`, **capped at 100**). The answer is

```json
{ "items": [ ], "page": 0, "size": 20, "totalElements": 57 }
```

with a stable order given per list. A `size` above 100 is brought down to 100, a negative `page` to 0.

### Scope and precedence (all four rule kinds)

A money rule applies to a **scope**. In requests send `scopeLevel`, `franchiseId`, `cityCode`, `vertical`; in answers they appear as `scope: { "level", "franchiseId", "cityCode", "vertical", "planCode" }` (blank parts are `""`; `cityCode` and `vertical` are stored upper-case).

| `scopeLevel` | Needs | Must not have |
|---|---|---|
| `FRANCHISE` | `franchiseId` (a franchise of the organization -> 404 otherwise); `vertical` optional (blank = every vertical of that franchise) | `cityCode` |
| `CITY_VERTICAL` | `cityCode` and `vertical` | `franchiseId` |
| `PLAN` | `planCode` (or `planName` for a new plan) and `vertical`: a **named plan** that packages pick, section 23.1 (fee schedules, commission and referral plans only) | `franchiseId`, `cityCode` |
| `VERTICAL` | `vertical` | `franchiseId`, `cityCode` |
| `PLATFORM` | nothing | everything |

A broken combination is 400 `INVALID` ("A VERTICAL scope needs a vertical and nothing else", ...).

**Precedence (most specific wins), tested:** franchise + vertical, then franchise (any vertical), then the named plan the franchise's application is linked to (section 23), then city + vertical, then vertical, then platform. Inside one scope the row in force on the day with the highest version wins; periods of one scope never overlap, so at most one is in force.

### Effective dating, versions, and what may be edited

* Every rule row has `effectiveFrom` (required) and `effectiveTo` (optional, inclusive). **Two rows of the same scope may not overlap -> 409 `CONFLICT`** ("Another rule of the same scope is already in force during part of this period"). Adjacent rows (`...06-30`, `07-01...`) are fine.
* Each row has a per-scope version counter (`scheduleVersion` / `planVersion` / `ruleVersion`: 1, 2, ...) assigned when it is created, and a lock counter `version` (starts at 0, +1 on each change). **Send the lock `version` you last read when you `PUT`**; a stale value is 409 ("... was changed by someone else; reload it and try again"); a missing one is 400 ("The version of the row being changed is required").
* **A rule in force is never rewritten.** `PUT` rules, using the day of the call (UTC):
  * not started (`effectiveFrom` after today): everything may change, `effectiveFrom` may not move into the past;
  * in force (started, not ended): nothing may change except `effectiveTo` (it may not be set in the past) -> otherwise 409 "This rule is in force: only its end date can change; add a new rule for a new rate";
  * ended (`effectiveTo` before today): nothing -> 409 "This rule has ended and cannot be changed; add a new one".
  A new rate is a new row (`POST`) after closing the old one. The scope of a row never changes (scope fields in a `PUT` body are ignored but still validated).
* A posted ledger entry stores `planId` + `planVersion`; a payout request stores `ruleId` + `ruleVersion`. They keep what they were computed with when rules change later. A signed franchise keeps its own fee (the schedule is never read back into existing franchises).

### Money value (used by fees, plan lines, referral, payout fee)

Every value is `FIXED` (a money amount) or `PERCENTAGE` (basis points, 1 bp = 0.01%, 10000 = 100%). Rounding mode is the commission plan's (`HALF_UP` by default for fees and payouts: the `franchise.core.default-rounding` setting).

**Fee terms** (`terms` of a fee schedule row, `fee` of a payout rule):

| Field | Type | Rule |
|---|---|---|
| `feeType` | `FIXED` \| `PERCENTAGE` | required |
| `fixedAmount` | money | FIXED: required, above 0. PERCENTAGE: must be absent |
| `percentageBp` | int 1..10000 | PERCENTAGE: required. FIXED: must be absent |
| `percentageBase` | `GROSS_SUBSCRIPTION` \| `BASE_AFTER_GST` \| `MATRIMONY_SUCCESS_FEE` \| `FRANCHISE_FEE` \| `PAYOUT_AMOUNT` | PERCENTAGE: required (a payout fee must be `PAYOUT_AMOUNT`). FIXED: absent |
| `minAmount`, `maxAmount` | money >= 0 | PERCENTAGE only; `minAmount <= maxAmount`. Caps hold the stated value **before** GST is split |
| `gstTreatment` | `INCLUSIVE` \| `EXCLUSIVE` \| `NOT_APPLICABLE` | `NOT_APPLICABLE` when omitted |
| `gstRateBp` | int 1..10000 | INCLUSIVE/EXCLUSIVE: if omitted the platform default (setting `franchise.core.default-gst-rate-bp`, 1800 = 18%) is **written into the row** so a later setting change never alters it. NOT_APPLICABLE: must be absent |

GST maths (`FeeCalculator`): INCLUSIVE: gross = stated value, net = gross / (1 + rate), GST = gross - net. EXCLUSIVE: net = stated value, GST = net x rate, gross = net + GST. Example, Rs 1,00,000 at 18%: inclusive net 84,745.76 / GST 15,254.24 / gross 1,00,000.00; exclusive net 1,00,000.00 / GST 18,000.00 / gross 1,18,000.00.

## 2. Fee schedule

`FranchiseFeeSchedule` row (answer):

```json
{ "id": "…", "tenantId": "…", "scope": { "level": "CITY_VERTICAL", "franchiseId": "", "cityCode": "BLR", "vertical": "RIDE" },
  "terms": { "feeType": "FIXED", "fixedAmount": 100000.00, "percentageBp": null, "percentageBase": null, "minAmount": null, "maxAmount": null, "gstTreatment": "INCLUSIVE", "gstRateBp": 1800 },
  "currency": "INR", "maxAgents": 20, "maxMembers": null, "scheduleVersion": 1, "effectiveFrom": "2026-01-01", "effectiveTo": null, "version": 0 }
```

Request `FeeScheduleRequest` (inside `requestObject`):

| Field | Type | Rule |
|---|---|---|
| `scopeLevel` | enum | required; `franchiseId`, `cityCode`, `vertical` per the scope table |
| `terms` | fee terms | required |
| `currency` | 3-letter ISO | optional; the franchise currency setting (`INR`) when blank; unknown code -> 400 "Unknown currency: …" |
| `maxAgents` | int >= 1 | optional; **the agent-cap setting (`franchise.core.agent-cap-default`, 20) when omitted** |
| `maxMembers` | int >= 1 | optional |
| `effectiveFrom` | day | required |
| `effectiveTo` | day | optional, not before `effectiveFrom` |
| `version` | int >= 0 | required on `PUT` |

## 3. Commission plans

Answer `CommissionPlan`:

```json
{ "id": "…", "scope": { "level": "VERTICAL", "franchiseId": "", "cityCode": "", "vertical": "RIDE" }, "planVersion": 2,
  "effectiveFrom": "2026-01-01", "effectiveTo": null, "gstRateBp": 1800, "gstTreatment": "INCLUSIVE", "roundingMode": "HALF_UP",
  "remainderParty": "OWNER", "cashbackCondition": "ALWAYS", "unearnedCashbackParty": "PLATFORM", "agentMinBp": null, "agentMaxBp": null,
  "lines": [ { "party": "OWNER", "valueType": "PERCENTAGE", "basisPoints": 3500, "fixedAmount": null, "minAmount": null, "maxAmount": null, "active": true } ],
  "version": 0 }
```

(`planVersion` = the plan's version in its scope, which ledger entries record; `version` = the lock counter to send back. `version` is `null` when the plan came from `rules/resolve`.)

Request `CommissionPlanRequest`:

| Field | Type | Rule / default |
|---|---|---|
| `scopeLevel`, `franchiseId`, `cityCode`, `vertical` | | as scope table |
| `effectiveFrom`, `effectiveTo` | day | as above |
| `gstTreatment` | enum | `NOT_APPLICABLE` when omitted |
| `gstRateBp` | int 1..10000 | default rate written in when GST applies and this is omitted; absent for NOT_APPLICABLE |
| `roundingMode` | `UP` `DOWN` `CEILING` `FLOOR` `HALF_UP` `HALF_DOWN` `HALF_EVEN` | `HALF_UP` default (setting); `UNNECESSARY` refused |
| `remainderParty` | party | `OWNER` when omitted; needs an **active PERCENTAGE** line; may not be `TAX` |
| `cashbackCondition` | `ALWAYS` \| `ACTIVE_DAY` | `ALWAYS` when omitted. `ACTIVE_DAY`: cashback is earned only when the posting says the member was active; otherwise it goes to `unearnedCashbackParty` |
| `unearnedCashbackParty` | party | setting default `PLATFORM`; not `TAX` |
| `agentMinBp`, `agentMaxBp` | int 0..10000 | inclusive bounds of an active PERCENTAGE `AGENT` line. When both are omitted and the plan has such a line, the defaults 1000 / 2000 (settings `agent-share-min-bp` / `agent-share-max-bp`) are stored |
| `lines` | 1..20 lines | required |
| `version` | int | required on `PUT` |

Line: `party` (required; one of `PLATFORM` `OWNER` `AGENT` `REFERRER` `CUSTOMER_POOL` `MEMBER_CASHBACK`; `TAX` is refused, it is booked by the system), `valueType` (`PERCENTAGE` default \| `FIXED`), `basisPoints` (PERCENTAGE: 0..10000), `fixedAmount` (FIXED: above 0), `minAmount`/`maxAmount` (PERCENTAGE only, `min <= max`), `active` (default `true`; inactive lines are kept but ignored). A party appears once.

**Sum rule (400 `INVALID`, "The percentage lines of a plan must add up to 10000 basis points (of what is left after the fixed lines), they add up to N"):** active PERCENTAGE lines (the remainder party's own line included) add up to exactly 10000 bp. FIXED lines are taken off the base first; the percentage lines share what is left; the remainder party gets whatever the others leave, so all shares add to the base to the paisa. A payment too small for the fixed lines fails when posting ("The fixed lines of the plan take more than the amount to share"). A `REFERRER` line must be a PERCENTAGE of 0 (the referrer is paid from the referral plan, carved out of the remainder party's share). Worked example (default ride plan, Rs 100 incl. 18% GST, `INCLUSIVE`, 1800): base 84.75; MEMBER_CASHBACK 5000 = 42.38, CUSTOMER_POOL 500 = 4.24, PLATFORM 1000 = 8.48, OWNER remainder 29.65; GST 15.25 goes to the TAX party.

Creating a plan (`POST`) always makes the **next `planVersion` of its scope**; there is no in-place edit of a plan in force.

## 4. Referral plans

Answer `ReferralPlan`: `{ id, tenantId, scope, rate: { valueType, basisPoints, fixedAmount, minAmount, maxAmount }, levels (always 1), maxReferralsPerMember, ruleVersion, effectiveFrom, effectiveTo, version }`.

Request `ReferralPlanRequest`: scope fields, `valueType` (required `FIXED` \| `PERCENTAGE`), `basisPoints` (PERCENTAGE 0..10000; FIXED must be 0/absent), `fixedAmount` (FIXED, above 0; PERCENTAGE absent), `minAmount`/`maxAmount` (PERCENTAGE only), `maxReferralsPerMember` (int >= 1, optional), `effectiveFrom`, `effectiveTo`, `version`.

Where no referral plan applies, a referrer earns the setting `franchise.core.referral-default-basis-points` (0). The referral amount is carved out of the remainder party's share and never exceeds it.

## 5. Payout rules (minimum payout and payout fee)

Answer `PayoutRule`: `{ id, tenantId, scope, minimumAmount, fee (fee terms or null), currency, ruleVersion, effectiveFrom, effectiveTo, version }`.

Request `PayoutRuleRequest`: scope fields, `minimumAmount` (money >= 0, optional), `fee` (fee terms, optional; a PERCENTAGE fee must use `percentageBase: "PAYOUT_AMOUNT"`), `currency` (default `INR`), `effectiveFrom`, `effectiveTo`, `version`. A rule needs a minimum, a fee, or both (400 otherwise). A payout request uses the rule of its franchise (franchise scope, then platform) **only when the rule currency equals the request currency**.

## 6. Which rule applies

`GET /rules/resolve?kind=FEE_SCHEDULE|COMMISSION_PLAN|REFERRAL_PLAN|PAYOUT_RULE&franchiseId=&cityCode=&vertical=&date=yyyy-MM-dd` (all but `kind` optional; `date` defaults to today UTC). Answer:

```json
{ "kind": "FEE_SCHEDULE", "date": "2026-10-31", "scope": { "level": "VERTICAL", "franchiseId": "", "cityCode": "", "vertical": "RIDE" }, "rule": { } }
```

`scope` is the scope the rule was **found in** (not the one asked for); `rule` has the shape of the kind above. 404 "No FEE_SCHEDULE is in force on 2026-10-31 for this franchise, city and vertical" when no scope has a rule that day; 400 for an unknown `kind`.

## 7. Members

`GET /{franchiseId}/members?applicationCode=&page=&size=` (owner only: anyone else, or an unknown franchise, gets 404). Members that use a place (ACTIVE), by name then id.

```json
{ "franchiseId": "…", "totalAgentLimit": 25, "totalAgentCount": 3,
  "applications": [ { "applicationCode": "MATRIMONY", "agentLimit": 20, "agentCount": 2, "fee": 1000.00, "currency": "INR" } ],
  "members": { "items": [ { "memberId": "…", "userId": "…", "fullName": "Asha", "email": "…", "phone": null, "applicationCode": "MATRIMONY",
    "memberType": "AGENT", "status": "ACTIVE", "roleCode": null, "onboardedAt": "2026-10-31T10:00:00Z" } ], "page": 0, "size": 20, "totalElements": 3 } }
```

Show "N of M" from `applications[].agentCount` of `agentLimit` (or the totals).

## 8. Ledger and commission statement

Entry (`LedgerEntry`): `{ id, tenantId, franchiseId, eventId, eventType, party, partyRef, amount, currency, planId, planVersion, postedAt (instant), reversesEntryId }`. `party` is one of the six parties or `TAX` (the GST part of a payment, never shared; `partyRef` is `"TAX"`). `partyRef` is the user id for OWNER/AGENT/REFERRER/MEMBER_CASHBACK entries when the posting named one, else the party name. A correction is a reversing entry with a **negative** `amount` and `reversesEntryId` set; nothing is edited or deleted.

| Endpoint | Query parameters |
|---|---|
| `GET /ledger/entries` | `franchiseId`, `party`, `partyRef`, `eventType`, `from`, `to` (UTC days, both included), `page`, `size`. Newest first (`postedAt` desc, then `id`) |
| `GET /ledger/mine/entries` | as above without `partyRef` (forced to the signed-in person; a `partyRef` parameter is ignored) |
| `GET /ledger/statement` | `franchiseId`, `party`, `partyRef`, `from`, `to` |
| `GET /ledger/mine/statement` | `franchiseId`, `party`, `from`, `to` |

`from` after `to` -> 400. Statement answer:

```json
{ "franchiseId": "f1", "fromDay": "2026-10-01", "toDay": "2026-10-31",
  "lines": [ { "currency": "INR", "party": "OWNER", "amount": 677.96, "entries": 2 } ],
  "summaries": [ { "currency": "INR", "net": 1694.92, "gst": 305.08, "gross": 2000.00 } ] }
```

`lines` are ordered by currency then party name. Per currency: `net` = everything booked to the parties, `gst` = the TAX party, `gross = net + gst`. Reversals are included, so a reversed payment nets to zero. Amounts of different currencies are never added.

## 9. Payout requests

Answer `PayoutRequest`:

```json
{ "id": "…", "tenantId": "…", "franchiseId": "f1", "party": "OWNER", "partyUserId": "u1", "amount": 200.00, "currency": "INR",
  "feeNet": 4.00, "feeGst": 0.72, "feeGross": 4.72, "payable": 195.28, "status": "REQUESTED", "requestedBy": "u1", "approvedBy": null,
  "decidedAt": null, "decisionNote": null, "ruleId": "…", "ruleVersion": 1, "gatewayRef": null, "failureReason": null,
  "createdAt": "2026-10-31T10:00:00Z", "version": 0 }
```

(`approvedBy` / `decidedAt` / `decisionNote` are also set on a rejection. `gatewayRef` and `failureReason` stay `null` until gateway payouts exist.)

| Endpoint | Request / query | Answer |
|---|---|---|
| `POST /payouts` | `{ franchiseId, party, amount, currency }` (all required; `party` one of `OWNER` `AGENT` `REFERRER` `MEMBER_CASHBACK`; `amount` above 0, two decimals; `currency` 3 letters). **The person is the caller.** | 201 `PayoutRequest` |
| `GET /payouts` | `status` (`REQUESTED` `APPROVED` `REJECTED`), `franchiseId`, `partyUserId`, `page`, `size`; newest first | page of `PayoutRequest` |
| `GET /payouts/mine` | `status`, `franchiseId`, `page`, `size`; person forced to the caller | page of `PayoutRequest` |
| `PUT /payouts/{id}/decision` | `{ decision: "APPROVE" \| "REJECT", note? (max 500) }` | the `PayoutRequest` |

Create rules: the amount must be at most **balance - open requests**, where balance is the ledger sum for that caller + franchise + party + currency and open requests are their `REQUESTED` and `APPROVED` ones -> otherwise 409 "The amount is above the balance available for payout (X INR)"; at least the rule's minimum -> 400 "The smallest payout is N INR"; the fee is worked out on the amount (percentage base `PAYOUT_AMOUNT`) with its GST treatment and taken from it (`payable = amount - feeGross`; 400 when nothing is left). Two simultaneous requests cannot both spend the same money.

Decision rules: status machine `REQUESTED -> APPROVED | REJECTED`, both final. The same decision again returns the request unchanged (200, idempotent); the opposite decision on a decided request is 409 ("The payout request was already approved/rejected"); the decider is the token subject and **cannot be the person the payout is for or the one who asked -> 403** "You cannot decide your own payout request". A rejection releases the held money, an approval keeps it held. **Approval pays nothing**: the `PayoutDisburser` port has only a "not enabled" adapter and the setting `franchise.payout.disbursement-enabled` is `false`.

## 10. Endpoint table

| Method | Path | Privilege name (id) | Operation | Request body (`requestObject`) | Success | Errors |
|---|---|---|---|---|---|---|
| GET | `/fee-schedules` | `FRANCHISE_FEE_SCHEDULE_LIST` (1069) | LIST | query: `scopeLevel`, `franchiseId`, `cityCode`, `vertical`, `activeOn`, `page`, `size` | 200 page of fee rows; order scope level, franchise, city, vertical, `scheduleVersion` desc | 400 |
| POST | `/fee-schedules` | `FRANCHISE_FEE_SCHEDULE_CREATE` (1070) | CREATE | `FeeScheduleRequest` | 201 fee row | 400 `VALIDATION_ERROR`/`INVALID`, 404 franchise, 409 overlap |
| PUT | `/fee-schedules/{id}` | `FRANCHISE_FEE_SCHEDULE_UPDATE` (1071) | UPDATE | `FeeScheduleRequest` + `version` | 200 fee row | 400, 404, 409 stale/in force/overlap |
| GET | `/commission-plans` | `COMMISSION_PLAN_LIST` (1072) | LIST | query as fee list | 200 page of plans | 400 |
| GET | `/commission-plans/{id}` | `COMMISSION_PLAN_READ` (1073) | READ | | 200 plan | 404 |
| POST | `/commission-plans` | `COMMISSION_PLAN_CREATE` (1074) | CREATE | `CommissionPlanRequest` | 201 plan (next `planVersion`) | 400 (lines do not add up, bounds, TAX), 404, 409 overlap |
| PUT | `/commission-plans/{id}` | `COMMISSION_PLAN_UPDATE` (1075) | UPDATE | `CommissionPlanRequest` + `version` | 200 plan | 400, 404, 409 |
| GET | `/referral-plans` | `REFERRAL_PLAN_LIST` (1076) | LIST | query as fee list | 200 page | 400 |
| POST | `/referral-plans` | `REFERRAL_PLAN_CREATE` (1077) | CREATE | `ReferralPlanRequest` | 201 | 400, 404, 409 |
| PUT | `/referral-plans/{id}` | `REFERRAL_PLAN_UPDATE` (1078) | UPDATE | `ReferralPlanRequest` + `version` | 200 | 400, 404, 409 |
| GET | `/payout-rules` | `PAYOUT_RULE_LIST` (1079) | LIST | query as fee list | 200 page | 400 |
| POST | `/payout-rules` | `PAYOUT_RULE_CREATE` (1080) | CREATE | `PayoutRuleRequest` | 201 | 400, 404, 409 |
| PUT | `/payout-rules/{id}` | `PAYOUT_RULE_UPDATE` (1081) | UPDATE | `PayoutRuleRequest` + `version` | 200 | 400, 404, 409 |
| GET | `/rules/resolve` | `FRANCHISE_RULE_RESOLVE_READ` (1082) | READ | query: `kind`, `franchiseId`, `cityCode`, `vertical`, `date` | 200 resolution | 400, 404 |
| GET | `/{franchiseId}/members` | `FRANCHISE_MEMBER_LIST` (1083) | LIST | query: `applicationCode`, `page`, `size` | 200 member list | 404 |
| GET | `/ledger/entries` | `LEDGER_ENTRY_LIST` (1084) | LIST | query above | 200 page of entries | 400 |
| GET | `/ledger/statement` | `COMMISSION_STATEMENT_READ` (1085) | READ | query above | 200 statement | 400 |
| GET | `/ledger/mine/entries` | `LEDGER_ENTRY_MINE_LIST` (1086) | LIST | query above | 200 page | 400 |
| GET | `/ledger/mine/statement` | `COMMISSION_STATEMENT_MINE_READ` (1087) | READ | query above | 200 statement | 400 |
| GET | `/payouts` | `PAYOUT_REQUEST_LIST` (1088) | LIST | query above | 200 page | 400 |
| POST | `/payouts` | `PAYOUT_REQUEST_CREATE` (1089) | CREATE | `{ franchiseId, party, amount, currency }` | 201 | 400, 404 franchise, 409 balance |
| GET | `/payouts/mine` | `PAYOUT_REQUEST_MINE_LIST` (1090) | LIST | query above | 200 page | 400 |
| PUT | `/payouts/{id}/decision` | `PAYOUT_APPROVE_UPDATE` (1091) | UPDATE | `{ decision, note? }` | 200 | 400, 403 own request, 404, 409 |

All privileges are new, in service `franchise`, module `ADMINISTRATION`, submodule `MASTER`, and **granted to SUPER_ADMIN only** until an administrator puts them on a role. Suggested role split: platform franchise admin = every `*_LIST/_CREATE/_UPDATE/_READ` of fee schedule, commission plan, referral plan, payout rule, `FRANCHISE_RULE_RESOLVE_READ`, `LEDGER_ENTRY_LIST`, `COMMISSION_STATEMENT_READ`, `PAYOUT_REQUEST_LIST`, `PAYOUT_APPROVE_UPDATE`; franchise owner / agent = `FRANCHISE_MEMBER_LIST`, `LEDGER_ENTRY_MINE_LIST`, `COMMISSION_STATEMENT_MINE_READ`, `PAYOUT_REQUEST_CREATE`, `PAYOUT_REQUEST_MINE_LIST`. In the role builder every `_LIST`/`_READ` is "View", every `_CREATE`/`_UPDATE` is "Manage".

## 11. Screens, keys and the privileges that unlock them

Screen audit keys are stable (never translated or renamed once released); permission keys go in `nav-items.constants.ts`, the route `data.permission`, and `ROU_PERMISSION_PRIVILEGES` (any one privilege of the list opens the screen). A button, row action or tab is wrapped in `*rouHasPrivilege` with the code in the last column.

| Screen (app) | Screen key | Permission key | Opens with (any one) | Actions and their privilege |
|---|---|---|---|---|
| Fee schedule (AdminWeb) | `franchise.fee_schedule` | `view_franchise_fee_schedule` | `FRANCHISE_FEE_SCHEDULE_LIST` | Add row `FRANCHISE_FEE_SCHEDULE_CREATE`; Edit / Close `FRANCHISE_FEE_SCHEDULE_UPDATE` |
| Commission plans (AdminWeb) | `franchise.commission_plans` | `view_commission_plans` | `COMMISSION_PLAN_LIST`, `COMMISSION_PLAN_READ` | New plan / new version `COMMISSION_PLAN_CREATE`; Edit not-started / Close `COMMISSION_PLAN_UPDATE`; detail view `COMMISSION_PLAN_READ` |
| Referral plans (AdminWeb) | `franchise.referral_plans` | `view_referral_plans` | `REFERRAL_PLAN_LIST` | Add `REFERRAL_PLAN_CREATE`; Edit / Close `REFERRAL_PLAN_UPDATE` |
| Payout rules (AdminWeb) | `franchise.payout_rules` | `view_payout_rules` | `PAYOUT_RULE_LIST` | Add `PAYOUT_RULE_CREATE`; Edit / Close `PAYOUT_RULE_UPDATE` |
| Rule resolver, "what applies" (AdminWeb) | `franchise.rule_resolver` | `view_franchise_rule_resolver` | `FRANCHISE_RULE_RESOLVE_READ` | none (read only) |
| Payout approvals (AdminWeb) | `franchise.payout_approvals` | `view_payout_approvals` | `PAYOUT_REQUEST_LIST` | Approve / Reject `PAYOUT_APPROVE_UPDATE` |
| Franchise ledger and statements (AdminWeb) | `franchise.ledger` | `view_franchise_ledger` | `LEDGER_ENTRY_LIST`, `COMMISSION_STATEMENT_READ` | Statement tab `COMMISSION_STATEMENT_READ`; Entries tab `LEDGER_ENTRY_LIST` |
| Members and agents (Rider_Web portal) | `franchise.members` | `view_franchise_members` | `FRANCHISE_MEMBER_LIST` | Add agent `FRANCHISE_AGENT_CREATE` (existing); show "N of M" places |
| Earnings and statements (Rider_Web portal) | `franchise.earnings` | `view_franchise_earnings` | `LEDGER_ENTRY_MINE_LIST`, `COMMISSION_STATEMENT_MINE_READ` | Statement tab `COMMISSION_STATEMENT_MINE_READ`; Entries tab `LEDGER_ENTRY_MINE_LIST` |
| Payout requests (Rider_Web portal) | `franchise.payout_requests` | `view_payout_requests` | `PAYOUT_REQUEST_MINE_LIST` | Request payout `PAYOUT_REQUEST_CREATE` |

UI notes the contract implies: show `409` texts as given; reload the row and retry on a stale-version 409; offer "Close" (set `effectiveTo`) instead of "Edit" for a row in force; offer "Add new version" for a row in force; show `scope.level` as the "applies to" badge; the resolver screen should show `scope` ("came from") next to the rule; money is shown with two decimals and its `currency`; do not translate enums or codes sent to the backend, translate their labels through a key map; the role builder already lists the `franchise` path segment under a Franchises area.

## 12. Settings that shape defaults (not rates)

Read-only to the UI; see the service README. `franchise.core.default-gst-rate-bp` (1800), `agent-cap-default` (20), `agent-share-min-bp` / `-max-bp` (1000 / 2000), `default-rounding` (HALF_UP), `unearned-cashback-party` (PLATFORM), `referral-default-basis-points` (0), `reward-option` (A_DAILY_POOL), `exclusive-territory` (false), `insufficient-balance` (BLOCK_GO_ONLINE), `franchise.payout.disbursement-enabled` (false). **No fee, rate, commission or payout amount is seeded by the service**: a fresh environment has no rule at all, so posting a payment fails with 404 "No commission plan for RIDE on …" until an administrator adds one (an optional example is in `Rider_FranchiseService/ops/example-money-rules.sql`).

## 13. Not built in this slice

No wallet debit, no event consumer, no scheduled daily job, no gateway payout, no per-agent commission override (an agent's share is per plan, so per franchise by giving a franchise its own plan), no `simulate` endpoint. Franchise creation does not yet read the fee schedule (the older `franchise_plan` / `POST /` flow still sets a new franchise's fee).

---

# Part 2. Locations and franchise plans by place

Everything below is exact for the code in `Rider_FranchiseService` (migration `V4__franchise_locations.sql`). It replaces the first release's free-typed "country + state + city" franchise plan with plans for **places** chosen from a shared **locations reference**. The first release's request and response fields still work for one release (section 18). All paths are under `/api/v1/franchise`; conventions (envelope, errors, paging, unknown fields refused with 400) are those of section 1.

## 14. The model in one page

### Three levels, eight place types (closed set)

| Level (`level`, `levelNumber`) | Types (`type`) | May sit directly under (parent type) |
|---|---|---|
| `REGION` (1) | `STATE` | nothing: a state sits directly under its country |
| `REGION` (1) | `DISTRICT` | `STATE` |
| `URBAN` (2) | `CITY`, `MUNICIPALITY`, `TOWN` | `DISTRICT`, `STATE` |
| `LOCAL` (3) | `MANDAL` (taluk / block) | `DISTRICT` |
| `LOCAL` (3) | `WARD` | `CITY`, `MUNICIPALITY`, `TOWN`, `DISTRICT` |
| `LOCAL` (3) | `VILLAGE` | `MANDAL`, `CITY`, `MUNICIPALITY`, `TOWN`, `DISTRICT` |

* The type list and the type-to-level map are fixed in the service (`LocationType`); a client may hard-code this table for labels and pickers (translate the labels, never the codes sent to the backend).
* A parent is optional (it can be unknown), but when given it must be a type from the table and in the **same country**. The deepest chain is state > district > mandal > village (4 places).
* A **place** is unique by `(countryCode, type, code)`. `code` is free text of at most 40 characters (use the LGD / Census / ISO code); `name` at most 200. The same code may exist under another type or country.

### Locations are platform-wide shared data; plans stay per organization

* `location` has **no organization column**: every organization sees and picks from the same places. They are readable with the read privileges and writable only with the manage privileges (section 20). Grant the manage privileges to platform administrators only.
* A **plan** is organization data (`tenant_id` from the token). Another organization's plans are never listed, resolved, changed or deleted (404), even for the same place. A place's answers never contain any plan or organization data.
* One consequence: a place that **any** organization's plan uses cannot be deactivated. The refusal (409) says only "The location is used by franchise plans and cannot be deactivated", never whose plan.

### A plan has one of four scopes (`scope`)

| `scope` | Meaning | Uniqueness (per organization) |
|---|---|---|
| `GENERAL` | The application's last-resort plan: no country, no place | one per application |
| `COUNTRY` | A whole country (`countryCode`) | one per application and country |
| `PLACE` | One place (`locationId`): the place's **own** plan, with its own price and agent places | **one per place per application** (409 on a duplicate) |
| `TYPE_DEFAULT` | Every place of one type (`scopeType`) under a parent place (`scopeLocationId`: a state or district) or, with no parent, in the whole country: "all TOWNs under district X", "all CITYs in state Y", "all MUNICIPALITYs in IN" | one per application, type and parent place (or country) |

Each plan carries its own `agentLimit`, `fee` and `currency`. City, town and municipality plans under one district can therefore differ in price: either give each place its own plan, or set one type default per type and override single places with an own plan.

### Which plan applies to a place (resolution order, most specific first)

1. the place's **own** plan (`rule` = `OWN`);
2. a **type default** for the place's own type, under the nearest parent first (district), then the next parent up (state), then the whole country (`rule` = `TYPE_DEFAULT`);
3. the **own plan of the nearest parent place** that has one (district, then state), then the country's `COUNTRY` plan (`rule` = `PARENT`);
4. the application's `GENERAL` plan (`rule` = `GENERAL`).

A type default for another type never applies (a `TOWN` default does not price a `CITY`). `GET /plans/resolve` (section 17) returns the plan and the rule. Use it wherever a franchise is opened for a place (suggest the agent places and fee).

### Active and hidden places

A place has `active`. A deactivated place, and everything below it, is **hidden from pickers** (`usable`: active and every ancestor active). A plan cannot be created for, and resolve refuses, a place that is not usable. A place that a plan uses cannot be deactivated (409).

## 15. Locations API

All answers use the envelope. A place (`LocationResponse`):

```json
{ "id": "...", "countryCode": "IN", "type": "TOWN", "level": "URBAN", "levelNumber": 2, "code": "NUZVID", "name": "Nuzvid",
  "parentId": "...", "parent": { "id": "...", "type": "DISTRICT", "level": "REGION", "code": "AP-KR", "name": "Krishna" },
  "active": true, "sortOrder": 0, "version": 3, "createdAt": "2026-10-31T10:00:00Z", "updatedAt": "2026-10-31T10:00:00Z" }
```

`parentId` / `parent` are `null` for a place without a parent. `version` must be sent back on an update.

| Method | Path | Privilege (id) | Body / query | Success | Errors |
|---|---|---|---|---|---|
| GET | `/locations` | `LOCATION_LIST` (1100) | query (all optional): `countryCode` (2 letters), `type`, `level` (`REGION`/`URBAN`/`LOCAL`), `parentId` (direct children), `active` (true/false), `usable` (true: only active places under active parents; default false), `q` (part of name or code, any case), `page`, `size` | 200 page of places, ordered by `sortOrder`, `name`, `id` | 400 bad `type`/`level`/`countryCode` |
| GET | `/locations/{id}` | `LOCATION_READ` (1101) | | 200 place | 404 |
| GET | `/locations/{id}/children` | `LOCATION_CHILDREN_LIST` (1102) | query: `includeInactive` (default false: only usable children), `q`, `page`, `size` | 200 page of the places directly under `{id}`; empty when `{id}` is itself hidden and `includeInactive` is false | 404 unknown `{id}` |
| POST | `/locations` | `LOCATION_CREATE` (1103) | `LocationRequest` (below) | 201 place | 400 `VALIDATION_ERROR`/`INVALID`, 409 `(countryCode, type, code)` taken |
| PUT | `/locations/{id}` | `LOCATION_UPDATE` (1104) | `LocationRequest` incl. **`version`** | 200 place | 400, 404, 409 stale version / code taken / in use when deactivating |
| PUT | `/locations/{id}/status` | `LOCATION_STATUS_UPDATE` (1105) | `{ "active": true, "version": 3 }` (`version` optional) | 200 place (unchanged, no audit event, when already in that state) | 400, 404, 409 used by plans / stale version |
| POST | `/locations/imports` | `LOCATION_IMPORT_CREATE` (1106) | `LocationImportRequest` (section 19) | 200 import result | 400 unreadable file / too big / both or neither of `csv` and `rows` |

`LocationRequest` (`requestObject`; the only fields are `countryCode`, `type`, `code`, `name`, `parentId`, `active`, `sortOrder`, `version`):

| Field | Create | Update |
|---|---|---|
| `countryCode` | required, 2 letters, stored upper-case | ignored (fixed) |
| `type` | required, one of the 8 types, any case | ignored (fixed) |
| `code` | required, 1-40 chars, no control characters | optional; omitted keeps it; 409 if another place of the same country and type has it |
| `name` | required, 1-200 chars | optional; omitted keeps it |
| `parentId` | optional; a place of a type the table in section 14 allows, in the same country, and **active** | optional; omitted keeps the parent (the parent cannot be cleared through the API); a new parent must be allowed for the type, in the same country, active, and not the place itself or below it (400) |
| `active` | optional, default true; `false` creates a hidden place | optional; omitted keeps it; `false` is refused (409) when plans use the place |
| `sortOrder` | optional, 0 to 1,000,000, default 0 | optional; omitted keeps it |
| `version` | not used | **required** (400 "The version is required: send the version you read"); 409 when the place changed since it was read |

Error texts you will meet (shown to the admin as given): "A CITY cannot be under a VILLAGE; allowed parents: DISTRICT, STATE", "The parent must be in the same country", "The parent place is not active", "The parent place does not exist", "A place with this country, type and code already exists", "The location is used by franchise plans and cannot be deactivated", "The location was changed by someone else; reload it and try again".

**Picker recipe (cascading, State > District > City/Town):** `GET /locations?type=STATE&countryCode=IN&usable=true&size=100`; after a state is chosen `GET /locations/{stateId}/children?size=100` (districts and any city / town directly under the state; add `&q=` for type-ahead); after a district is chosen `GET /locations/{districtId}/children`. To list only one type call `GET /locations?parentId={id}&type=TOWN&usable=true`. Send the chosen place's `id` as `locationId` when saving a plan.

## 16. Plans API (changed)

A plan as the API shows it (`FranchisePlan`; the first release's fields are first, all still filled):

```json
{ "id": "...", "applicationCode": "MATRIMONY",
  "countryCode": "IN", "countryName": "India", "stateCode": "AP", "stateName": "Andhra Pradesh",
  "city": "Nuzvid", "districtCode": "KR", "districtName": "Krishna",
  "agentLimit": 20, "fee": 20000.00, "currency": "INR",
  "scope": "PLACE", "locationId": "...", "locationType": "TOWN", "locationLevel": "URBAN",
  "scopeType": null, "scopeLocationId": null,
  "chain": [ { "id": "...", "type": "STATE", "level": "REGION", "code": "AP", "name": "Andhra Pradesh" },
             { "id": "...", "type": "DISTRICT", "level": "REGION", "code": "AP-KR", "name": "Krishna" },
             { "id": "...", "type": "TOWN", "level": "URBAN", "code": "NUZVID", "name": "Nuzvid" } ] }
```

* `chain` is the path of the plan's place from the top (state > district > city). For a `TYPE_DEFAULT` it is the path of the parent it is under (empty for a country-wide default) and `scopeType` says which type it covers. For `GENERAL` and `COUNTRY` it is empty. Names always come from the current places (a renamed place shows its new name on every plan).
* `districtCode` is the district's own code (the part after `"<state>-"`), `city` is the place's name for every type except `STATE`.
* Display suggestions: `chain.map(c => c.name).join(' > ')` plus the type as a badge; for `TYPE_DEFAULT`: "All {scopeType}s under {last chain name}" or "All {scopeType}s in {countryName or countryCode}".

| Method | Path | Privilege (id) | Notes |
|---|---|---|---|
| GET | `/plans` | `FRANCHISE_PLAN_LIST` (1060) | Without any query parameter: every plan of the organization (first-release shape, `FranchisePlans`). With `page`, `size` or any filter: one capped page. |
| POST | `/plans` | `FRANCHISE_PLAN_CREATE` (1061) | 201 the plan |
| PUT | `/plans/{planId}` | `FRANCHISE_PLAN_UPDATE` (1062) | 200 the plan; the whole plan is replaced, including its scope (a plan can be moved from a place to a type default) |
| DELETE | `/plans/{planId}` | `FRANCHISE_PLAN_DELETE` (1063) | franchises already opened keep their terms |
| GET | `/plans/resolve` | `FRANCHISE_PLAN_RESOLVE_READ` (1107) | section 17 |

`GET /plans` answer (`FranchisePlans`): `{ "defaultCurrency": "INR", "plans": [ ... ], "countries": ["IN"], "page": 0, "size": 20, "totalElements": 57 }`. `countries` is the list of countries plans may be set for (empty: any). For the unpaged form `page` is 0 and `size` / `totalElements` are the number of plans.

Filters for `GET /plans` (all optional, combined with AND): `applicationCode`, `scope` (`GENERAL`/`COUNTRY`/`PLACE`/`TYPE_DEFAULT`), `locationType` (the type of the plan's place, or the type a type default covers), `level` (`REGION`/`URBAN`/`LOCAL`), `stateId` (plans for that state or for places below it, including type defaults under it), `districtId` (likewise for a district), `q` (part of the application, country, state, city, place or parent name, any case), `page` (from 0), `size` (default 20, capped at 100). Order: application, country, state, city, id (stable).

`PlanRequest` (`requestObject`) for POST and PUT:

| Field | Meaning |
|---|---|
| `applicationCode` | required, an application that exists (400 "Unknown application") |
| `agentLimit` | required, 1 to 100,000 |
| `fee` | required, 0 or more, at most 2 decimals |
| `currency` | optional 3 letters; blank = the platform default |
| `locationId` | **the place this plan is for** (the plan's own price). Must be a usable place (active, ancestors active) |
| `scopeType` | makes the plan a **type default** for that place type (any case). Then give `scopeLocationId` (the state or district it is under) **or**, for the whole country, `countryCode` and no `scopeLocationId`. `locationId` must be empty |
| `scopeLocationId` | the parent place of a type default; its type must be an ancestor type of `scopeType` per section 14 (a `TOWN` default can be under a district or state, a `STATE` default cannot be under anything) |
| `countryCode` | for a type default without a parent; for any other scope it must match the place's country when sent |
| `countryName` | display text only, cut to 100 characters |
| `stateCode`, `stateName`, `city`, `districtCode` | **deprecated** first-release fields (section 18); ignored when `locationId` or `scopeType` is sent |

Rules and errors (shown as given): 400 "Unknown application: X"; 400 "The agent limit must be between 1 and 100000"; 400 "The franchise fee must be zero or more"; 400 "Unknown place: {id}"; 400 "The place {name} is not active"; 400 "Unknown place type: X"; 400 "A type default has no place of its own: give the place it is under as scopeLocationId"; 400 "A type default for a whole country needs the country"; 400 "A TOWN type default cannot be under a VILLAGE"; 400 "The country US does not match the place's country IN"; 400 "Franchise plans can be set for these countries only: IN"; **409 "A plan for this application and area already exists"** (the place, the type default or the country / general plan already has a plan for the application); 404 unknown `planId` or another organization's plan.

A plan with neither `locationId` nor `scopeType` follows the old rules: no country = `GENERAL`; only a country = `COUNTRY`; otherwise the place is found or made from the area text (section 18).

## 17. Resolve the plan for a place

`GET /plans/resolve?applicationCode=MATRIMONY&locationId={placeId}` (`FRANCHISE_PLAN_RESOLVE_READ`). `locationId` is optional: without it only the application's `GENERAL` plan can match.

```json
{ "plan": { "...": "a FranchisePlan as in section 16" },
  "rule": "TYPE_DEFAULT",
  "inherited": true,
  "source": { "id": "...", "type": "DISTRICT", "level": "REGION", "code": "AP-KR", "name": "Krishna" },
  "place": [ { "type": "STATE" }, { "type": "DISTRICT" }, { "type": "TOWN" } ] }
```

(`place` items are full place references like `source`; shortened here.)

* `rule`: `OWN` (the place's own plan), `TYPE_DEFAULT`, `PARENT` (the nearest parent's own plan, or the country's plan), `GENERAL`. `inherited` is false only for `OWN`.
* `source`: the place the plan belongs to: the place itself (`OWN`); the parent a type default is under (`TYPE_DEFAULT`; `null` for a country-wide default); the parent whose plan is inherited (`PARENT`; `null` for the country plan); `null` for `GENERAL`. Show it as "Price inherited from {source.name}" and `rule` as the badge.
* `place`: the path of the place asked about, top first.
* Errors: 404 "No franchise plan applies to this place for MATRIMONY" (nothing matched and there is no general plan); 404 "Location not found: {id}"; 400 "The place is not active, so no plan is suggested for it"; 400 when `applicationCode` is missing.
* Use it on the "Open franchise" form: when the admin picks an application and a place, call resolve and prefill `agentLimit`, `fee` and `currency` from `plan`; they remain editable.

## 18. The first release's fields (deprecated, still working)

For one release `PlanRequest` still accepts `countryCode`, `stateCode`, `stateName`, `city`, `districtCode` **when neither `locationId` nor `scopeType` is sent**, and every plan response still carries them, filled from the place. Behaviour:

| Old request | Result |
|---|---|
| no country | `GENERAL` plan (a state or city without a country is 400 "A state or city needs a country") |
| country only | `COUNTRY` plan |
| country + state | `PLACE` plan for the state (found by code, created if missing) |
| country + state + `city` (no `districtCode`) | `PLACE` plan for a `CITY` under that state (code = the name in capitals + "-" + state code, e.g. `PORT-BLAIR-AN`; found or created) |
| country + state + `city` (= the district's name) + `districtCode` | `PLACE` plan for a `DISTRICT` coded `"<state>-<districtCode>"` under the state (found or created) |

A place made this way is a normal shared place (audited as `LOCATION_CREATED`), also visible in the locations list. Naming a place that is deactivated is refused (400). The same text twice is a 409 duplicate. **Migrating a client:** replace the free-typed fields by the cascading picker and send `locationId`; stop sending the old fields. The old fields will be removed in a later release.

Migration of existing data (V4, automatic): the states, districts and typed cities named by existing plans become places (district code `101` in state `AP` becomes district `AP-101`; a typed city becomes a `CITY`), each plan gets its `scope` (`GENERAL` for a blank country, `COUNTRY`, otherwise `PLACE`) and `locationId`, and all old columns are kept unchanged.

## 19. Importing places from CSV (or JSON rows)

`POST /locations/imports` (`LOCATION_IMPORT_CREATE`), body `{ "requestObject": { "csv": "...text...", "dryRun": true } }` **or** `{ "requestObject": { "rows": [ {...}, ... ], "dryRun": false } }` (exactly one of `csv` and `rows`; `dryRun` defaults to false). A JSON row has the fields `countryCode`, `type`, `code`, `name`, `parentType`, `parentCode`, `active` (all text, `active` as "true" / "false"). A multipart upload is not offered: read the file in the browser (`FileReader.readAsText`) and send its text.

**CSV format** (UTF-8, comma separated, first line is the header, values with a comma, quote or line break are wrapped in double quotes with `""` for a quote inside, blank lines ignored, a leading BOM is fine):

```
country_code,type,code,name,parent_type,parent_code,active
IN,STATE,AP,Andhra Pradesh,,,true
IN,DISTRICT,AP-553,Anantapur,STATE,AP,true
IN,TOWN,SAMPLE-TOWN-1,Sample Town,DISTRICT,AP-553,true
```

* Required columns: `country_code`, `type`, `code`, `name`. Optional: `parent_type`, `parent_code` (give both or neither), `active`. Column order is free; names match ignoring case, spaces, `_` and `-`; an unknown or repeated column is refused.
* `type` and `parent_type` are the 8 types (any case). `active`: `true/false/yes/no/1/0/y/n/t/f`; blank = active for a new place and **unchanged** for an existing one. A blank parent leaves an existing place's parent unchanged.
* **Upsert by `(country_code, type, code)`:** a new key creates the place, an existing one is updated (name, parent, active) and a row identical to what is stored is **skipped**, so running the same file twice changes nothing.
* A parent is found by `(parent_type, parent_code)` in the same country, **in the file (before or after the row) or already in the reference**, so a big list can be loaded in several imports as long as parents were loaded first. Parents are always written before children.
* **Caps:** at most **5000 rows** and **2,000,000 characters** per import (400 "Too many rows..." / "The CSV is too big..."); split bigger files. `ops/seed-locations-from-geo.mjs --chunk 5000` does it for the shipped geography.
* **Validation first, all or nothing:** every row is checked before anything is written. With any error nothing is written (`applied: false`), even without `dryRun`. A write is one transaction.

Rules checked per row: valid country, type, code, name; both parent columns or neither; the parent exists; the parent's type is allowed for the type and in the same country; an **active** place cannot go under an inactive parent; the same `(country, type, code)` appears once in the file; a place used by plans is not deactivated; `active` is a boolean.

**Answer** (HTTP 200 whether or not there are row errors; read `applied`):

```json
{ "dryRun": true, "applied": false, "totalRows": 120, "created": 100, "updated": 5, "skipped": 15,
  "errorCount": 2, "errorsTruncated": false,
  "errors": [ { "row": 7, "line": 8, "field": "parent_code", "message": "The parent DISTRICT AP-999 is not in the file and not in the reference" } ] }
```

* `row` is the data row counted from 1 (the header is not counted); `line` is the line of the file where it starts (header = line 1); for JSON rows both are the position in `rows`. `field` is the column name (`country_code`, `type`, `code`, `name`, `parent_type`, `parent_code`, `active`) or null.
* At most 200 errors are listed; `errorCount` is the full count and `errorsTruncated` says the list is cut. `created` / `updated` / `skipped` count the rows that passed.
* `applied` is true only when rows were written (never with `dryRun`, never with errors). A real import records one `LOCATION_IMPORTED` audit event with the counts.
* UI flow: choose a file, run with `dryRun: true`, show counts and the error table (row, line, field, message), enable "Import" only when `errorCount` is 0, then run with `dryRun: false`.

Tooling: `node Rider_FranchiseService/ops/seed-locations-from-geo.mjs --countries IN --chunk 5000 --out build/locations-IN` turns the geography shipped with Rider_Web (states and districts) into import files (load them in numeric order); `Rider_FranchiseService/ops/sample-locations-urban.csv` is a tiny, clearly labelled **sample** of a city, municipality, towns, ward, mandal and village (invented names, no real data) showing the format.

## 20. New privileges (ids 1100-1107, SUPER_ADMIN only until granted)

All in service `franchise`, module `ADMINISTRATION`, submodule `MASTER`. In the role builder `_LIST` / `_READ` are "View", `_CREATE` / `_UPDATE` are "Manage".

| Id | Name | Operation | Method and path |
|---|---|---|---|
| 1100 | `LOCATION_LIST` | LIST | GET `/locations` |
| 1101 | `LOCATION_READ` | READ | GET `/locations/{id}` |
| 1102 | `LOCATION_CHILDREN_LIST` | LIST | GET `/locations/{id}/children` |
| 1103 | `LOCATION_CREATE` | CREATE | POST `/locations` |
| 1104 | `LOCATION_UPDATE` | UPDATE | PUT `/locations/{id}` |
| 1105 | `LOCATION_STATUS_UPDATE` | UPDATE | PUT `/locations/{id}/status` |
| 1106 | `LOCATION_IMPORT_CREATE` | CREATE | POST `/locations/imports` (also the dry run) |
| 1107 | `FRANCHISE_PLAN_RESOLVE_READ` | READ | GET `/plans/resolve` |

Suggested roles: **platform administrator** (manages places): all eight. **Plans administrator** (edits plans only): `LOCATION_LIST`, `LOCATION_READ`, `LOCATION_CHILDREN_LIST` (needed by the picker), `FRANCHISE_PLAN_RESOLVE_READ` plus the existing `FRANCHISE_PLAN_*`. **Admin who opens franchises**: `LOCATION_CHILDREN_LIST`, `LOCATION_LIST`, `FRANCHISE_PLAN_RESOLVE_READ`. The existing `FRANCHISE_PLAN_LIST/_CREATE/_UPDATE/_DELETE` (1060-1063) are unchanged. The role builder already maps the `franchise` path segment to the Franchises area, so no map change is needed.

## 21. Screens for the web agent

Screen keys are stable audit keys (never translated or renamed); permission keys go in `nav-items.constants.ts`, the route `data.permission` and `ROU_PERMISSION_PRIVILEGES`. i18n: new namespace `adminFranchiseLocations.*` (AdminWeb) in all 7 language files; place types, levels, plan scopes and resolution rules are shown through key maps kept in a `*.constants.ts`, falling back to the raw code; never translate place names or codes.

| Screen (app) | Screen key | Permission key | Opens with (any one) | Actions and their privilege |
|---|---|---|---|---|
| **Locations** (AdminWeb, Access · Configuration) | `franchise.locations` | `view_franchise_locations` | `LOCATION_LIST` | Add place `LOCATION_CREATE`; Edit (name, code, parent, order) `LOCATION_UPDATE`; Activate / Deactivate switch `LOCATION_STATUS_UPDATE`; Import CSV (dialog with dry run) `LOCATION_IMPORT_CREATE`; drill-down into children `LOCATION_CHILDREN_LIST` |
| **Franchise plans** (existing screen, extended) | the existing key of the plans screen | existing | `FRANCHISE_PLAN_LIST` | New / Edit `FRANCHISE_PLAN_CREATE` / `FRANCHISE_PLAN_UPDATE`; Delete `FRANCHISE_PLAN_DELETE`; the cascading place picker needs `LOCATION_LIST` + `LOCATION_CHILDREN_LIST` (when the user lacks them, hide the place fields or fall back to the deprecated text fields); "What applies here?" panel `FRANCHISE_PLAN_RESOLVE_READ` |

**Locations screen:** a filter bar (country, type, level, active, text `q`), a paged table (name, type + level badge, code, parent, active, order), a state > district drill-down using `/children?includeInactive=true`, an add / edit dialog sending `LocationRequest` (create: country, type, code, name, parent picker limited to the allowed parent types of the chosen type, order; edit: send the row's `version`; on 409 "changed by someone else" reload and retry), an activate / deactivate switch (show the 409 text when plans use the place), and an **Import** dialog (file picker, "Check file" = dry run, results table, "Import" enabled at zero errors; remind that the same file may be re-run safely and that big files go in chunks of 5000 rows).

**Franchise plans screen:** list columns: application, scope badge, place path (`chain` joined with " > ") or the type-default description, type / level badge, agent places, fee + currency; filters: application, scope, place type, level, state picker, district picker, text; server paging (`page`, `size`). The add / edit dialog: application; scope choice **"A place" / "All places of a type" / "A whole country" / "General (everywhere)"**; for "A place": State picker, then District picker, then the place picker (any type below: city / municipality / town / ward / mandal / village via `/children`), sending `locationId` (the deepest chosen place); for "All places of a type": place type (8 types), "under" picker (state or district, optional) or the country, sending `scopeType` + `scopeLocationId` or `countryCode`; for "A whole country" send only `countryCode`; for "General" send neither; then agent places, fee, currency. Show the 409 text for a duplicate ("A plan for this application and area already exists").

**Open franchise form:** after picking application and place call `GET /plans/resolve`; show the badge for `rule` and "inherited from {source.name}" and prefill places and fee.

## 22. Audit events (before / after, redacted, through the central-audit outbox)

`LOCATION_CREATED`, `LOCATION_UPDATED`, `LOCATION_ACTIVATED`, `LOCATION_DEACTIVATED` (subject `LOCATION`), `LOCATION_IMPORTED` (subject `LOCATION_IMPORT`, one event with `rows`, `created`, `updated`, `skipped`), `FRANCHISE_PLAN_CREATED`, `FRANCHISE_PLAN_UPDATED`, `FRANCHISE_PLAN_DELETED` (subject `FRANCHISE_PLAN`). The event's organization is the caller's; the actor is the token subject. Register the new screen key `franchise.locations` in the audit screen's filters.

## 23. Package templates, and the money rules a franchise gets when it is opened

This section is the contract for the package screens and for the changed open-franchise and add-application requests. Everything above (envelope, errors, paging, `requestObject`, unknown fields refused with 400, enumerations case-insensitive) applies unchanged.

### 23.1 Named plans and package templates

A **named plan** is a fee schedule, commission plan or referral plan with scope level **`PLAN`**: instead of a franchise, city or place it has a **plan code** and a vertical (the application), and an administrator gives it a **name** ("Gold commission"). It is made in the usual screens and endpoints of sections 2, 3 and 4 (scope "Named plan"); its versions and periods work like every other scope (a new rate is a new version of the same plan; periods of one plan never overlap). Payout rules cannot be named plans. Plan names are unique per organization and kind, ignoring case; another organization never sees them.

A **package template** is a reusable set of starting terms of a franchise for **one application**, kept per organization. It holds the agent places a franchise starts with and **picks** up to three named plans of the same application: a fee plan, a commission plan and a referral plan (each optional; no pick = the rules that apply anyway). Opening a franchise from a template **links** the franchise's application to those plans; nothing is copied. A new version of a named plan therefore reaches every linked franchise from the version's start date. Changing a template later never changes the links of a franchise already opened. A fresh environment has no named plan and no template (an optional ops SQL, `ops/example-package-templates.sql`, loads example plans and four packages named `EXAMPLE - ...`, for test environments only; the figures are examples to be confirmed by the owner, not recommendations).

**Saving a named plan** (sections 2, 3, 4): send `"scopeLevel": "PLAN"`, `vertical` (required, an application UAM knows) and no franchise, city or place type, plus:

| Field | Rule |
|---|---|
| `planCode` | optional; picks an existing named plan of the kind (upper-case letters, digits and underscores, at most 60). Use it for a new version of a plan |
| `planName` | optional, at most 120 characters. Without `planCode` it names a **new** plan, whose code is made from it ("Gold commission" becomes `GOLD_COMMISSION`); with the code of an existing plan it renames that plan. A new plan without a name is 400 "A new named plan needs a name"; a name another plan of the kind already has is 409 |

A plan code used with another application than its own is 400 "The plan X is for A, not for B". Every fee schedule, commission plan and referral plan answer now has `scope.planCode` (empty for every other level) and a top-level **`planName`** (null for every rule that is not a named plan). To list the named plans of an application for a picker: `GET /fee-schedules?scopeLevel=PLAN&vertical=MATRIMONY` (and the same on `/commission-plans`, `/referral-plans`); group the rows by `scope.planCode`.

### 23.2 Package templates API (`/api/v1/franchise/package-templates`)

| Method and path | Privilege | Purpose |
|---|---|---|
| GET `/package-templates` | `FRANCHISE_PACKAGE_TEMPLATE_LIST` | Page of templates ordered by name (case-insensitive), then id. Query: `applicationCode` (exact, any case), `active` (`true` / `false`), `q` (part of the name, ignoring case), `page`, `size` |
| GET `/package-templates/{id}` | `FRANCHISE_PACKAGE_TEMPLATE_READ` | One template; 404 for an unknown id or another organization's |
| POST `/package-templates` | `FRANCHISE_PACKAGE_TEMPLATE_CREATE` | Add one; answers **201** |
| PUT `/package-templates/{id}` | `FRANCHISE_PACKAGE_TEMPLATE_UPDATE` | Replace one (also how a template is **switched on or off**: send `active`); `version` is required |

Request `PackageTemplateRequest` (POST and PUT; the whole template is sent every time):

```json
{ "requestObject": {
  "name": "Matrimony, agent 15%", "applicationCode": "MATRIMONY", "description": "Standard matrimony franchise",
  "feePlanCode": "STARTER_FEE", "commissionPlanCode": "GOLD_COMMISSION", "referralPlanCode": null,
  "active": true, "version": 0 } }
```

| Field | Rule |
|---|---|
| `name` | required, at most 120 characters, **unique per organization ignoring case** (409 `CONFLICT` "A package named X already exists") |
| `applicationCode` | required, must be an application UAM knows (400 "Unknown application: X"); stored upper-case |
| `description` | optional, at most 500 characters |
| `placeType` | optional; a place type (`STATE`, `DISTRICT`, `CITY`, …): a franchise opened from the package must cover a place of that type. Missing = any place |
| `feePlanCode`, `commissionPlanCode`, `referralPlanCode` | optional; **the agent places come from the fee plan's "most agents"** (a package has no agent places of its own); the code of a named plan of that kind **of this organization and this application**. Blank or missing = no pick (the rules that apply). An unknown code is 400 "Unknown commission plan: X"; a plan of another application is 400 "The plan X is for A, not for B" |
| `active` | optional; a new template starts active; on PUT a missing value keeps the current state |
| `version` | PUT only, required: the `version` the screen last read. Stale = 409 "The package template was changed by someone else; reload it and try again" |

Answer `PackageTemplate` (the same shape for GET one, the items of GET list, POST and PUT):

```json
{ "id": "…", "tenantId": "…", "name": "Matrimony, agent 15%", "applicationCode": "MATRIMONY", "description": "Standard matrimony franchise",
  "active": true, "placeType": null,
  "feePlanCode": "STARTER_FEE", "feePlanName": "Starter fee",
  "commissionPlanCode": "GOLD_COMMISSION", "commissionPlanName": "Gold commission",
  "referralPlanCode": null, "referralPlanName": null, "version": 0 }
```

### 23.3 Open a franchise / add an application: what changed

`POST /api/v1/franchise` (`CreateFranchiseRequest`) and `POST /api/v1/franchise/{franchiseId}/applications` (`ApplicationTermsRequest`) take, **for each application**, these fields:

| Field | Rule |
|---|---|
| `applicationCode` | required |
| `agentLimit` | 1 to 100000; **optional when a `templateId` is given**: the "most agents" of the template's fee plan is used, else the agent limit of the franchise plan for the place, else the "most agents" of the fee schedule that applies, else the platform's agent cap default (20) |
| `fee` | amount 0 or more; optional. Missing: the template's fee plan in force today, else the **fee schedule that applies** to the application (vertical, then platform). A `PERCENTAGE` fee needs the amount here (400 "The fee that applies to X is a percentage, so give the franchise fee amount") |
| `currency` | optional; else the fee plan's or fee schedule's, else the platform's |
| `templateId` | optional: id of an **active** package template of this organization **for the same application** (404 unknown / other organization's; 400 "The package X is switched off"; 400 "The package X is for A, not for B") |
| `commission` | optional `{ "lines": [ ...commission-plan line objects of section 3, at least one ] }`: the franchise's **own** commission plan |
| `referral` | optional `{ "valueType", "basisPoints", "fixedAmount", "minAmount", "maxAmount", "maxReferralsPerMember" }`: the franchise's **own** referral plan |

**What is created.** The template's picks become **links** of the application (`franchise_plan_link`): the franchise follows those named plans. An explicit `commission` or `referral` becomes a plan of scope `FRANCHISE` with this franchise's id and the application as vertical, version 1, from today, as before. Everything is created **in the same database transaction** as the franchise (or the added application), and everything is validated first, so a refusal creates **nothing**.

**Which rule applies** (section 6, for fee schedules, commission plans and referral plans): the franchise's own rule (for the vertical, then for any vertical), then the **named plan its application is linked to**, then the city, the place type (commission plans), the vertical and the platform. Payout rules are unchanged (no links).

**Who may do this.** The gateway checks `FRANCHISE_CREATE` (open) or `FRANCHISE_APPLICATION_CREATE` (add application). An explicit `commission` additionally needs **`COMMISSION_PLAN_CREATE`** and an explicit `referral` **`REFERRAL_PLAN_CREATE`** (403 `FORBIDDEN` otherwise; nothing is created). **Linking to the named plans of a template needs neither**: the plans were made by someone who held those privileges.

The answer is unchanged (`FranchiseView`, **201**). Opening or attaching no longer subscribes the organization or gives anyone access:

### 23.4 Attach without subscription: 409

Opening a franchise, adding an application and adding an agent **require the organization to be already subscribed** to the application (Access management > Organizations). Otherwise **409** `CONFLICT`, nothing is created, and the `message` is plain text to show as is:

`Subscribe Acme Matrimonials to Matrimony first in Access management > Organizations`

(organization name and application name; if UAM cannot name them the message says "this organization" and the application code). The screen should show this message and a link to the organization's applications. Nobody is given access to the application automatically either: an administrator grants it in Access management > Applications > Application access (see `FRANCHISE_SETUP_GUIDE.md`, step 6).

### 23.5 Errors of this section

| HTTP | When |
|---|---|
| 400 `VALIDATION_ERROR` | A field breaks its format rule, for example `agentLimit` 0, `referral.valueType` not `FIXED` / `PERCENTAGE`, `commission.lines` empty, a bad currency |
| 400 `INVALID` | Lines that do not add up or break a commission-plan rule, unknown application, unknown party, template off or for another application, percentage template fee without an amount, `version` missing on PUT |
| 403 `FORBIDDEN` | Commission or referral set without `COMMISSION_PLAN_CREATE` / `REFERRAL_PLAN_CREATE` |
| 404 `NOT_FOUND` | Template (or franchise) unknown or of another organization |
| 409 `CONFLICT` | Name taken, stale `version`, organization not subscribed to the application, application already on the franchise |

### 23.6 New privileges (ids 1122-1125, SUPER_ADMIN only until granted)

All in service `franchise`, module `ADMINISTRATION`, submodule `MASTER`. In the role builder `_LIST` / `_READ` are "View", `_CREATE` / `_UPDATE` are "Manage".

| Id | Name | Operation | Method and path |
|---|---|---|---|
| 1122 | `FRANCHISE_PACKAGE_TEMPLATE_LIST` | LIST | GET `/package-templates` |
| 1123 | `FRANCHISE_PACKAGE_TEMPLATE_READ` | READ | GET `/package-templates/{id}` |
| 1124 | `FRANCHISE_PACKAGE_TEMPLATE_CREATE` | CREATE | POST `/package-templates` |
| 1125 | `FRANCHISE_PACKAGE_TEMPLATE_UPDATE` | UPDATE | PUT `/package-templates/{id}` |

Suggested roles: **platform franchise admin** (manages packages and opens franchises): all four, plus `COMMISSION_PLAN_CREATE` and `REFERRAL_PLAN_CREATE` so the commission can be set while opening. A person who may only open franchises from the existing templates needs `FRANCHISE_PACKAGE_TEMPLATE_LIST` / `_READ` for the picker and, if the template carries commission, `COMMISSION_PLAN_CREATE`.

### 23.7 Screen for the web agent

| Screen (app) | Screen key | Permission key | Opens with (any one) | Actions and their privilege |
|---|---|---|---|---|
| **Franchise packages** (AdminWeb, Access · Configuration, next to Franchise plans) | `franchise.package_templates` | `view_franchise_package_templates` | `FRANCHISE_PACKAGE_TEMPLATE_LIST` | New `FRANCHISE_PACKAGE_TEMPLATE_CREATE`; Edit and Switch on / off `FRANCHISE_PACKAGE_TEMPLATE_UPDATE`; open a row `FRANCHISE_PACKAGE_TEMPLATE_READ` |

Add the permission key to `nav-items.constants.ts`, the route (`permissionGuard`, `data.permission`) and `ROU_PERMISSION_PRIVILEGES` (`view_franchise_package_templates` -> `FRANCHISE_PACKAGE_TEMPLATE_LIST`). i18n namespace `adminFranchise.packages.*` in all seven languages. A new screen also needs a line in `realboom-qa` `screens-*.csv`.

* **List:** a filter bar (application, active, name text `q`), a paged table: name, application, agent places, fee (+ currency, GST badge), a commission summary (for example "Agent 15% / Platform 10% / Owner 75%" from `lines`), referral, active switch. Empty state: "No packages yet. Add one."
* **Form:** name, application (picker of the organization's subscribed applications), description, agent places, fee (the same fee editor as the fee-schedule screen), currency, a **commission lines editor** (rows of party / type / value / min / max / active; show the running total of the percentage lines and the remainder the `OWNER` line takes; submit disabled while the total is not 10000 bp; the 400 message is shown as is), a referral editor (type, value, optional range, optional limit per member) and the active switch. Send `version` back on save; on 409 offer "Reload".
* **Open franchise form** (existing screen): for each application row add a package picker (`GET /package-templates?applicationCode=...&active=true`); choosing one prefills places, fee and shows the commission summary; the administrator may override places, fee, commission lines and referral (sent as explicit `commission` / `referral`). Show the picker and the commission / referral editors only with `COMMISSION_PLAN_CREATE` / `REFERRAL_PLAN_CREATE` (the template picker itself needs `FRANCHISE_PACKAGE_TEMPLATE_LIST`). When the call answers 409 "Subscribe ... first", show the message with a link to Organizations.

### 23.8 Audit events

`FRANCHISE_PACKAGE_TEMPLATE_CREATED`, `FRANCHISE_PACKAGE_TEMPLATE_UPDATED`, `FRANCHISE_PACKAGE_TEMPLATE_ACTIVATED`, `FRANCHISE_PACKAGE_TEMPLATE_DEACTIVATED` (subject `FRANCHISE_PACKAGE_TEMPLATE`, with before / after). The plans created while opening a franchise are audited as `COMMISSION_PLAN_CREATED` and `REFERRAL_PLAN_CREATED` like any plan.

### 23.9 Own wallet statement for owners and agents

The fixed roles `FRANCHISE_OWNER_<APP>` and `FRANCHISE_AGENT_<APP>` now also carry `WALLET_SELF_STATEMENT_READ`, `WALLET_SELF_STATEMENT_MONTH_LIST`, `WALLET_SELF_STATEMENT_SUMMARY_READ` and `WALLET_SELF_STATEMENT_EXPORT_READ`, so an owner or agent can open the statement of their own wallet (the wallet service answers for the signed-in person only). Existing roles gain them the next time the franchise service starts (additive repair). UAM's franchise-access allow-list was extended with exactly these four names, and the structural `CUSTOMER` role carries them too.

## 24. Agent deal: per-agent commission rate and payout terms (V6)

Contract for the web screens (owner: "Agent deal" on the agent row; agent: "My deal"). Envelope, errors, `requestObject` and case-insensitive enumerations as in the rest of this document. Rates are in basis points (1500 = 15%). Backend only so far: no screen exists yet.

### 24.1 Rules
* The **franchise owner** sets a rate per agent and application. The rate must be within the **platform bounds** (settings `franchise.agent-deal.min-rate-bp` / `max-rate-bp`, default 1000 to 2000); outside them: 400 `The agent's rate must be between 10% and 20% (platform limits)`. Read the bounds from `GET /deals/mine` (`rules`) or show them from the 400.
* A deal is a list of **versions**, append-only and effective-dated (`effectiveFrom`, a UTC day). A version applies to events posted on or after its day. Earnings already accrued are never repriced: the rate for an earning is always the version in effect on the event's day (`AgentDealRules.inEffectOn`).
* **Notice period** (`franchise.agent-deal.notice-days`, default 7): the first deal may start today or later; every later change must start at least `noticeDays` from today (400 `A change needs 7 days' notice: it can start on <date> at the earliest`). Omit `effectiveFrom` to start at the earliest allowed day.
* An announced change that has **not started yet** is replaced by the next one (same transaction; the replaced version is kept in the audit `before`). A started version is never changed or deleted.
* **Payout terms** per version: `minimumPayoutAmount` (default 0), `payoutFeeAmount` (default 0), `payoutCycle` `DAILY|WEEKLY|FORTNIGHTLY|MONTHLY` (default MONTHLY); defaults from `franchise.agent-deal.default-*`. Currency is the franchise application's.
* Only the owner of the franchise, for a person who is an active agent of it for that application. Anything else is 404 (ids cannot be probed). Organization and caller always come from the token.

### 24.2 Endpoints (`/api/v1/franchise`)
| Method and path | Body / query | Answer |
|---|---|---|
| `PUT /{franchiseId}/agents/{agentUserId}/deal` | `{applicationCode, rateBp, effectiveFrom?, minimumPayoutAmount?, payoutFeeAmount?, payoutCycle?}` | `DealSheet` (also on first set) |
| `GET /{franchiseId}/agents/{agentUserId}/deal?applicationCode=` | | `DealSheet` |
| `GET /deals/mine` | | `{deals: DealSheet[], rules, recentEarnings}` |

`DealSheet` = `{franchiseId, applicationCode, agentUserId, current, upcoming[], history[]}`; each version = `{id, dealVersion, rateBp, minimumPayoutAmount, payoutFeeAmount, payoutCycle, currency, effectiveFrom, noticeDays, announcedBy, announcedAt}`. `current` is null before the first deal starts. `rules` = `{minRateBp, maxRateBp, noticeDays, defaultMinimumPayout, defaultPayoutFee, defaultPayoutCycle}`. `recentEarnings` = the agent's latest 20 ledger entries (AGENT party), each with `planId` and `planVersion` (the commission plan version it was computed from) so the agent can see how an earning arose.

### 24.3 Privileges (ids 1126-1128, SUPER_ADMIN only in the role builder; the fixed franchise roles carry them)
| Id | Name | Operation | Method and path |
|---|---|---|---|
| 1126 | `FRANCHISE_AGENT_DEAL_UPDATE` | UPDATE | PUT `/{franchiseId}/agents/{agentUserId}/deal` (owner role) |
| 1127 | `FRANCHISE_AGENT_DEAL_READ` | READ | GET `/{franchiseId}/agents/{agentUserId}/deal` (owner role) |
| 1128 | `FRANCHISE_AGENT_DEAL_MINE_READ` | READ | GET `/deals/mine` (agent role) |

Screen keys: `franchise.agent_deal` (owner), `franchise.my_deal` (agent). Wrap "Set deal" in `*rouHasPrivilege="'FRANCHISE_AGENT_DEAL_UPDATE'"`. UI: a form with rate (percent, show bounds), start date (default and minimum from `noticeDays`), payout terms, a banner for an announced change ("Rate changes to 12% on 7 Nov. Earnings before that stay at 18%"), and the version history.

### 24.4 Audit events
`AGENT_DEAL_CREATED`, `AGENT_DEAL_CHANGED` (subject `AGENT_DEAL`; `before` = `{inEffect, replacedUpcoming}`, `after` = the new version).

### 24.5 Not built yet
The ledger accrual does not yet read the agent's rate from the deal (the commission plan's agent line still decides amounts); `AgentDealRules.inEffectOn(history, eventDay)` is the lookup to use. The payout request flow does not yet apply the deal's minimum, fee or cycle. The owner is not notified (NMS) of an announced change.
