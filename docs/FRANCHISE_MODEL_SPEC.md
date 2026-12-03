# Franchise model: technical spec (draft 1)

Status: draft for review. Nothing here is implemented. All rates and limits below are **settings**, not constants.
Assumption used where the owner has not yet decided: customer reward = option A (daily pool). See section 11.

## 1. Scope

Three verticals, each sold separately as a franchise per city:

| Vertical | Revenue event | Who earns |
|---|---|---|
| Matrimony | One-off success fee when a marriage is fixed | Agent (10-20%), platform (10%), franchise owner (rest) |
| Ride | Daily driver subscription, Rs 100 incl. GST | Driver cashback, customer reward, platform, owner (+ optional referrer) |
| Food | Daily restaurant subscription, Rs 100 incl. GST | Same split as ride |

Franchise fee: Rs 1,00,000 per vertical, varying by city and competition (fee schedule, section 3).

## 2. Roles (all privilege-based, built in UAM; no fixed role names in code)

| Role | Scope | Notes |
|---|---|---|
| Platform Franchise Admin | platform | create/suspend franchises, edit schedules and plans, approve payouts |
| Franchise Owner | one franchise (city + vertical) | manages members, sees own money |
| Matrimony Agent | one matrimony franchise | max 20 ACTIVE per franchise (setting); collects cash |
| Driver / Restaurant | member | may carry referrals when the referral plan is enabled |

Every franchise is a child tenant of the platform tenant. Tenant comes from the token (existing rule). A franchise owner can only grant roles inside their own tenant.

## 3. Data model (franchise service, Postgres)

All tables carry `tenant_id`, `version` (optimistic lock), `created_at`, `updated_at`.

- `franchise_fee_schedule(id, city_code, vertical, fee_amount, max_agents NULL, max_members NULL, effective_from, effective_to)` - versioned; changing a fee never affects signed franchises.
- `franchise(id, owner_user_id, city_code, vertical, fee_paid, fee_schedule_id, agreement_ref, status[APPLIED|KYC|AGREEMENT|PAID|ACTIVE|SUSPENDED|CLOSED], activated_at)`. Unique on (city_code, vertical) while exclusive; exclusivity is a setting.
- `franchise_member(id, franchise_id, user_id, member_type[AGENT|DRIVER|RESTAURANT], status, referred_by_member_id NULL, onboarded_at)`. Agent cap checked on insert for AGENT with status ACTIVE.
- `commission_plan(id, vertical, version, effective_from, effective_to, gst_rate, gst_inclusive, rounding_mode, remainder_party)` with child `commission_plan_line(plan_id, party[PLATFORM|OWNER|AGENT|REFERRER|CUSTOMER_POOL|MEMBER_CASHBACK], basis_points, min_amount NULL, max_amount NULL)`. Lines must sum to 10000 bp; OWNER is the remainder party.
- `referral_plan(id, franchise_id, vertical, basis_points default 0, levels fixed 1, effective_from, effective_to, max_referrals_per_member NULL)`.
- `ledger_entry(id, franchise_id, event_id, event_type, party, party_ref, amount, currency, plan_id, plan_version, posted_at, reverses_entry_id NULL)` - append-only; corrections are reversing entries. Unique (event_id, party, party_ref) for idempotency.
- `matrimony_case(id, franchise_id, agent_member_id, party_a_id, party_b_id, status, confirmed_by_a_at, confirmed_by_b_at, fee_amount, fee_collected_at)`.
- `cash_receipt(id, agent_member_id, case_id, amount, receipt_no, collected_at, deposited_at NULL, deposit_ref NULL)`.
- `customer_reward_pool(id, franchise_id, member_id, day, amount, distributed_at NULL)`.
- `payout_request(id, party_user_id, amount, status, approved_by, gateway_ref, failure_reason)`.

## 4. Commission calculation

Input: gross subscription Rs 100, GST 18% inclusive -> base = 100 / 1.18 = 84.75; GST = 15.25 (not split; booked to the tax account).

Default ride/food plan (basis points of base):

| Party | bp | Amount on 84.75 |
|---|---|---|
| MEMBER_CASHBACK | 5000 | 42.38 |
| CUSTOMER_POOL | 500 | 4.24 |
| PLATFORM | 1000 | 8.48 |
| REFERRER (from owner share, default 0) | 0 | 0.00 |
| OWNER (remainder) | 3500 | 29.65 |

Rules:
1. Compute every non-remainder line with the plan's rounding mode to 2 decimals (`BigDecimal`), the OWNER line is `base - sum(others)` so the lines always add to the base.
2. If a referrer exists and the referral plan is > 0, its amount is carved out of the OWNER line, never out of other lines.
3. Cashback is conditional (setting: minimum active condition per day). Unearned cashback goes to a configured party (default PLATFORM) - to be confirmed.
4. Matrimony: agent bp is per agent or per franchise within 1000-2000; platform 1000; owner remainder.
5. Refund or reversal posts reversing entries; never edit entries.
6. Time via injected `Clock`; money only `BigDecimal`.

## 5. Events

Published through the outbox, idempotent on `event_id`:

| Event | Producer | Effect |
|---|---|---|
| `MARRIAGE_CONFIRMED` | matrimonial-api (both parties confirm by OTP, or proof approved) | success fee ledger |
| `DRIVER_DAILY_SUBSCRIPTION` | scheduled job over active drivers | wallet debit + ledger |
| `RESTAURANT_DAILY_SUBSCRIPTION` | scheduled job over active restaurants | wallet debit + ledger |
| `FRANCHISE_FEE_PAID` | payment service | activate franchise |
| `RIDE_COMPLETED` | ride service | feeds customer reward pool (option A) |

The daily job is safe on several instances (ShedLock), idempotent per member per day, skips inactive members, and handles insufficient balance by a setting: block going online, or allow a capped due amount.

## 6. Service-by-service changes

- **Rider_UAM:** parent-child tenant, franchise roles and privileges, member attribution field, agent cap hook.
- **Rider_ApiGateway:** catalog entries for new endpoints (both `privilege.json` copies byte-identical).
- **New Rider_FranchiseService:** sections 3-5, clean-architecture layout as Rider_UAM. Built as the extraction described in docs/FRANCHISE_SERVICE_EXTRACTION.md (the franchise feature of Rider_UAM moves there first; the commercial engine follows in shadow mode).
- **Rider_WalletService / Rider_PaymentService:** owner, agent, driver and restaurant wallets; daily debit; payout flow; gateway outcome recorded per payout.
- **Rider_RideService, Rider_DispatchService, Rider_PricingService:** tag ride with franchise; territory fence; emit `RIDE_COMPLETED`.
- **food-delivery-platform:** tag restaurant and order with franchise; subscription state; territory fence.
- **matrimonial-api:** case lifecycle, two-sided confirmation, agent attribution, `MARRIAGE_CONFIRMED`.
- **Rider_OnboardingService / Rider_DMS:** member onboarding with KYC, referrer capture.
- **Rider_DriverEarningsService:** show cashback credit separately from trip earnings.
- **Rider_CustomerService:** reward balance.
- **Rider_NMS:** templates (payout, commission credited, agent cap reached, cash overdue) with origin metadata.
- **Rider_ConfigService:** feature flags per franchise.
- **Rider_WorkflowService:** franchise onboarding and payout approval flows.
- **Rider_AuditService / Rider_ReportService:** audit of plan, fee, referral and attribution changes with before/after; franchise dashboards.

## 7. Privileges (proposed, to be confirmed before adding to privilege.json)

Last word gives the operation. Next ids come from the current highest id.

- `FRANCHISE_LIST`, `FRANCHISE_READ`, `FRANCHISE_CREATE`, `FRANCHISE_UPDATE`, `FRANCHISE_SUSPEND_UPDATE`
- `FRANCHISE_FEE_SCHEDULE_LIST`, `..._CREATE`, `..._UPDATE`
- `COMMISSION_PLAN_LIST`, `..._READ`, `..._CREATE`, `..._UPDATE`
- `REFERRAL_PLAN_READ`, `REFERRAL_PLAN_UPDATE`
- `FRANCHISE_MEMBER_LIST`, `..._CREATE`, `..._UPDATE`, `..._DELETE`
- `MATRIMONY_CASE_LIST`, `..._READ`, `..._CREATE`, `..._UPDATE`
- `CASH_RECEIPT_LIST`, `..._CREATE`, `CASH_DEPOSIT_UPDATE`
- `LEDGER_ENTRY_LIST`, `COMMISSION_STATEMENT_READ`
- `PAYOUT_REQUEST_LIST`, `..._CREATE`, `PAYOUT_APPROVE_UPDATE`

Note: the 16 existing UAM franchise endpoints moved from /api/v1/uam/franchises to /api/v1/franchise (privilege ids and names unchanged, catalog service slug now franchise; see docs/FRANCHISE_SERVICE_EXTRACTION.md). The role builder already lists them under a Franchises area.

New privileges go to SUPER_ADMIN only until an admin grants them. Add `franchise` to `ROLE_ACCESS_AREA_BY_SEGMENT` and its area name in all 7 language files.

## 8. Screens (each: 7 languages, screen audit key, permission key, `rouHasPrivilege` on actions, QA row in `realboom-qa`)

AdminWeb: Franchises, Fee schedule, Commission plans, Referral plans, Payout approvals, Franchise reports.
Franchise portal (Rider_Web, tenant-scoped): Dashboard, Members/Agents (with N of 20 shown), Matrimony cases, Cash receipts, Earnings and statements, Payout requests.
Apps: referral/agent code field at sign-up in driver, customer and matrimony apps; reward balance in customer app.

## 9. Test requirements

- Tenant isolation: franchise A cannot see franchise B (ledger, members, cases).
- Calculation: golden cases (84.75 split sums exactly, rounding, referrer carve-out, zero-referral, reversal).
- Idempotency: duplicate event and duplicate daily job run post once.
- Agent cap: 21st active agent rejected; removing one frees a seat.
- Cash: deposit overdue flags; receipt numbering unique.
- Coverage 70% floor, 90% target for new code.

## 10. Phases

1. Legal and tax sign-off (CA: GST on cashback, owner GST, TDS); fee schedule and plan data.
2. Franchise service, UAM hierarchy, privileges, attribution.
3. Commission engine in shadow mode (compute, do not pay), compared with manual figures.
4. Wallet, daily debit, payouts.
5. Portals and screens.
6. Single-city pilot, matrimony first.

## 11. Open items

1. Customer reward: option A (daily pool among that day's ride customers) is assumed. Option B (percent of each fare, funded by platform or owner) needs a decision.
2. Where unearned cashback goes, and the "active day" definition.
3. Insufficient-balance behaviour for the daily debit.
4. Exclusive vs non-exclusive territory.
5. Whether a referral commission on drivers/restaurants will be switched on, and at what percent.
6. Tax: CA confirmation on cashback treatment, owner invoicing and TDS.
7. Matrimony success fee amount and the proof-of-marriage rule.
