# Franchise network: design for a distribution-grade model

Status: proposal for review, nothing in this file is built unless it says "built". It extends `FRANCHISE_MODEL_SPEC.md`,
`FRANCHISE_CORE_API.md` and `FRANCHISE_SETUP_GUIDE.md`.

## 1. Target

A distribution network in the style of a telecom or consumer-goods distributor (Tata, Airtel): the platform sells through
partners who hold a territory, earn per product, and are managed with agreements, targets and settlements. Decision taken by
the product owner: **two tiers only** (a franchise partner and its agents), but **configuration as flexible as a production
distribution system**, so the commercial terms change by data, not by release.

## 2. The two tiers

| Tier | Who | Rights (all privilege based, no fixed role names in code) |
|---|---|---|
| Franchise partner | The owner of a franchise in a territory | Runs the territory, recruits and manages agents up to the agreed places, sees own and agent earnings, requests payouts |
| Agent | A person added by the partner for one application | Works the territory for that application, sees own earnings, requests own payouts |

Tier names, the recruiting right and the agent cap are settings (per organization), so "Distributor / Retailer" or
"Franchise / Agent" is a label change. A third tier is deliberately out of scope; the data model keeps a `tier` and a
`parent_member_id` so it can be added without a rewrite.

## 3. Capability map: built, in progress, proposed

| Area | What a distribution-grade system needs | State |
|---|---|---|
| Territory | State, district, city, municipality, town, ward/mandal/village; one plan per place; type defaults; inheritance | In progress (location reference, resolve) |
| Product terms | Per franchise and application: agent places, fee, currency | Built |
| Money rules | Fee, commission, referral and payout rules as admin-editable data: fixed or percentage, caps, GST inclusive/exclusive, effective dates, versions, scope precedence | Built |
| Fixed roles | Owner and agent role per application, created automatically | Built |
| Ledger and statements | Append-only ledger, GST booked separately, statements per party | Built (shadow mode: nothing is paid) |
| Payout requests | Request, approve or reject, self-approval refused | Built (approval records the decision only) |
| Agent deal | Per-agent rate within bounds, calculation transparency, protected earnings (future events only, notice period), agent payout terms, cash tracking | Agreed, not built |
| Partner lifecycle | Applied, KYC, agreement, fee paid, active, suspended, terminated, with documents and audit | Proposed (section 4.1) |
| Targets and incentives | Monthly/quarterly targets, slab bonuses, clawbacks, fully data driven | Decided: first release, flexible (4.2); not built |
| Float and credit | Partner/agent working balance, credit limit, low-balance alerts, settlement against float | Decided: yes, in Wallet (6.1); built (partner float, `docs/WALLET_FLOAT_API.md`), scoped limit rules not built |
| Settlements | Cycles (weekly, monthly), statement locking, TDS and tax invoice, payout batches, reconciliation with the payment gateway | Proposed (4.3) |
| Reporting | Network dashboards: sales, earnings, active agents, territory coverage, ageing, targets | Proposed (4.4) |
| Governance | Rate-change notice, dual approval for rule changes, dispute and query on a ledger line, complete audit | Partly built (audit, version pinning); rest proposed (4.5) |

## 4. Proposed additions (each is its own phase, in this order)

### 4.1 Partner lifecycle and compliance
- Status machine `APPLIED -> KYC -> AGREEMENT -> FEE_PAID -> ACTIVE -> SUSPENDED -> TERMINATED`, every transition audited with
  actor and reason; a suspended partner cannot recruit or earn new commission, existing entries stay.
- Documents (KYC, agreement, GST registration, bank proof) kept in DMS with the document id on the partner; the franchise
  service stores references only.
- Agreement terms captured as data (start, end, renewal, notice period, territory, exclusivity) and shown on the partner screen;
  expiry alerts through NMS.
- Exclusivity per territory and application is a setting (off by default, as in the spec); when on, a second active franchise for
  the same place and application is refused.

### 4.2 Targets and incentives
- A `target` rule is data like the money rules: scope (platform, vertical, place, franchise), metric (new agents, events, value),
  period, slabs (threshold -> bonus fixed or percentage, GST treatment), effective dates and versions.
- Achievement is computed from the ledger, never typed in; a bonus posts as its own ledger entry with the rule version.
- Clawback entries (reversing) for cancelled or refunded events, within a configurable window.

### 4.3 Settlements and payouts
- Settlement cycle per partner (weekly, monthly) as a setting; a period closes into an immutable statement (net, GST, TDS,
  payable), approved, then paid in a payout batch. TDS rate and threshold are rules, not constants.
- Payout goes through the Payment service (gateway traffic has one owner) and the Wallet service posts the money (balances have
  one writer); the franchise service records the request, the approval and the gateway reference and failure reason.
- Reconciliation report: ledger payable versus paid versus gateway, with exceptions.

### 4.4 Reporting
- Dashboards for platform staff: partners by status and territory, coverage map by level, earnings by party and period, ageing
  of unsettled amounts, top and bottom partners. For partners: own network (agents, activity), earnings, targets, statements.
- Built on the ledger and views owned by this service, exposed through the existing reports service where it is the owner of
  cross-service reporting.

### 4.5 Governance
- A rule change takes effect on a future date (notice period setting), shows to affected partners beforehand, and a rule in
  force is only ever closed, never edited (already true).
- Optional two-person approval for rule changes above a threshold.
- A dispute or query on a ledger line, with status and resolution, visible to the partner and the platform.

## 5. Flexibility principles (what "production grade" means here)

1. Every commercial value is data with an effective date and a version; nothing money-related is a constant or an environment
   variable. Posted entries keep the rule id and version they used.
2. Scope precedence is explicit and testable: own place, type default, parent place, general; franchise level over place level.
3. Tiers, labels, caps, cycles, notice periods and exclusivity are settings per organization with safe defaults.
4. One owner per fact: balances in Wallet, gateway traffic in Payment, documents in DMS, notifications in NMS, identity in UAM,
   franchise structure, terms, rules and ledger here.
5. Every change is audited with before and after; every list is paginated and capped; every table is tenant-scoped (locations are
   the one shared reference).
6. Nothing pays real money until the tax treatment is confirmed by the accountant and the payout switch is turned on.

## 6. Decisions (taken by the product owner)

1. **Earnings between partner and agent: fixed share per tier, the partner is the remainder.** Each tier gets its share of the
   event from the plan lines (fixed or percentage, with caps); the partner's line is whatever is left, so the lines always add up
   to the base. A margin cascade stays a possible plan option later, not built now.
2. **Float and credit: yes.** Partners and agents hold working money: a prepaid float and an optional credit limit. It lives in the
   Wallet service (which owns every balance), as a float account per partner or agent with a credit limit, top-up, low-balance
   alert and posting against sales and settlements. The franchise service never keeps a balance; it asks Wallet for postings with
   an idempotency key and records the reference. See 6.1.
3. **Targets and incentives: in the first production release, and flexible.** Targets are data (scope, metric, period, slabs,
   bonus fixed or percentage, effective dates, versions) so any scheme can be configured without a release. See 4.2.
4. **Tax: nothing applied for now, with a provision for later.** No GST-on-commission, TDS or invoice logic is switched on. The
   model keeps the extension points (6.2) so tax can be added by data and a new posting step, without reshaping the ledger. The
   existing fee GST fields stay as built.

### 6.1 Float and credit design (Wallet owns it)
- Wallet gets a partner float account type (one per partner and per agent, per organization), with: balance, credit limit,
  minimum balance alert threshold, status (active, frozen, closed).
- Postings (all idempotent by key): top-up, sale or fee debit, commission credit, settlement debit/credit, adjustment with a
  reason, and a limit change (audited). A debit that would take the balance below minus the credit limit is refused (409).
- Credit limit is a rule: scope (platform, tier, franchise, partner), amount, effective dates, versions, approved by a second
  person above a threshold; an over-limit or frozen account blocks new sales.
- The franchise service stores `float_account_ref` on the partner and agent and shows the balance by calling Wallet; it never
  copies the balance. Calls follow the service rules: ResilientCaller, service token, tenant from the token, no call cycle
  (Wallet does not call the franchise service).
- Low balance and credit-limit alerts go through NMS with an origin.
- **Built in Rider_WalletService:** see `docs/WALLET_FLOAT_API.md` (reuses the `AGENT_FLOAT` account; new `PARTNER_FLOAT_*` journals;
  credit limit with provenance, alert threshold, below-alert list, internal debit/credit/settlement/top-up endpoints, NMS notices).
  Not built yet: credit limit as a scoped rule (platform/tier/franchise/partner) with effective dates and second-person approval; the
  limit is a single amount per float today, set by an admin with a reason.

### 6.2 Tax extension points (not switched on)
- Each ledger entry already has a `party`, `plan_id` and `plan_version`; a `tax_treatment` and `tax_ref` column are added empty
  so a later release can post GST on commission, TDS and tax invoices as extra entries, never by editing old ones.
- Settlement statements have reserved lines for TDS and tax; they stay zero until a tax rule exists.
- Tax rules will be effective-dated data with the same scope and version model as the money rules (rate, threshold, who
  invoices); the accountant's answers become rule rows, not code.

## 7. Phasing (updated)

1. Finish the location model and plan resolution (in progress).
2. Agent deal: per-agent rate within bounds, calculation transparency, protected earnings, agent payout terms.
3. Float and credit in Wallet (6.1): float accounts, credit limits, postings, alerts, and the franchise service's references.
4. Targets and incentives (4.2), fully data driven, computed from the ledger, with bonus and clawback entries.
5. Partner lifecycle and compliance (4.1).
6. Settlements and payouts through Payment and Wallet (4.3), with the tax extension points empty.
7. Reporting (4.4) and governance (4.5).

Each phase ships with: privileges (granted to nobody but the super admin until you grant them), translations in all 7 languages,
screen audit keys, QA rows, tenant-isolation and idempotency tests, an update of the setup guide, and for cross-service work a
README and `SERVICE_BOUNDARIES.md` update.
