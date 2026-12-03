# Franchise and company-run model: rollout tracker

The step-by-step list of what is left to bring the franchise / company-run (DIRECT) operating model to production, for every
organization. The design is in [OPERATING_MODEL_DESIGN.md](OPERATING_MODEL_DESIGN.md); this file only tracks status.

**How to use it:** every row has one owner. When an item is finished, change its status to **Done**, add the date and the branch
or commit, and move it to the *Done* table in the same commit that finishes it. Add new items at the end of the right section with
the next free id; never renumber.

Development is on hold since 2026-11-09; what is left, including what is built but not committed, is in
[BACKLOG_FEATURES.md](BACKLOG_FEATURES.md).

Status values: **Not started**, **In progress**, **Blocked** (say on what), **Waiting** (on a decision or on setup), **Done**.
Owners: **Dev** (development), **Owner** (product owner decision or action), **Ops** (environment set-up), **Other** (work
another team member has in progress).

Last updated: 2026-11-08.

## 1. Do first: get the trial running

| Id | Item | Owner | Depends on | Status | Notes |
|---|---|---|---|---|---|
| R-01 | Set up a test environment: mark franchise organizations FRANCHISE (others stay DIRECT), link Config cities to places, create each organization's ride commission plans (PLATFORM line, PROVIDER as remainder) | Owner / Ops | — | Not started | Starts the 2-4 week trial (R-12) |
| R-02 | Turn the switches on in this order: `RIDE_OPERATOR_ENABLED`, `FRANCHISE_SALESJOURNAL_ENABLED`, `RIDE_SALES_LEDGER_ENABLED`, `RIDE_SALES_JOURNAL_ENABLED`, then `DRIVER_EARNINGS_WALLET_PAYOUTS` (after R-04); for the demand alert `FRANCHISE_DEMANDALERT_ENABLED`, and `FRANCHISE_CONFIG_LIVE_ENABLED` (+ `FRANCHISE_CONFIG_URL`) so each organization's own alert settings apply | Ops | R-01, R-04 | Not started | All default to off |
| R-03 | Grant the new privileges to roles (Access management → Roles): 1153/1154 operating model to platform admins, 1158 demand summary to franchise admins, 1162 `WALLET_OFFLINE_HANDOVER_CREATE` to branch/cash staff, 1163 `DRIVER_PAYOUT_LIST` and 1164 `DRIVER_PAYOUT_UPDATE` to finance, 1182 `FRANCHISE_SALE_CHECK_LIST` to finance, 1188 `FRANCHISE_SETUP_CHECKLIST_READ` to platform and organization admins, 1189 `WALLET_OFFLINE_SALES_HELD_LIST` to branch/cash staff and finance | Owner | — | Not started | Only SUPER_ADMIN has them now |
| R-04 | One-time move of drivers' unspent wallet-ride earnings into the payout balance: **run it** per organization (`POST /api/v1/wallet/internal/drivers/earnings-transfers {runId}`, repeat until `more` is false) before `DRIVER_EARNINGS_WALLET_PAYOUTS` | Ops | — | Not started | Built (see D-14); only RIDE_EARNING credits move, grants and cashback stay spendable. Or switch on the one-time job `WALLET_EARNINGS_TRANSFER_ENABLED` (off by default, every organization, same keys) and switch it off after `wallet.earnings-transfer.complete` is logged |
| R-05 | Rebuild rou-shared-lib (`build.sh`), `npm install` in the web apps, update the lock-file integrity | Dev | — | Done | See D-18 |
| R-06 | Fix the failing Rider_Web menu tests on master (`nav-items.constants.spec.ts`, header and sidebar specs) | Dev | — | Done | See D-19 |

## 2. During the trial

| Id | Item | Owner | Depends on | Status | Notes |
|---|---|---|---|---|---|
| R-07 | Staff screen for the ledger-versus-Wallet comparison | Dev | — | Done | See D-15 |
| R-08 | Sign-in `franchiseIds` lookup reads the operating model instead of role prefixes | Dev | R-01 (organizations marked) | Waiting | The check must be "FRANCHISE or HYBRID today" (design doc, section 10) |
| R-09 | Check the comparison daily for every organization (Rider app → Finance → Ledger check) and follow up every "different" sale | Ops | R-02, R-05 | Not started | Grant 1182 `FRANCHISE_SALE_CHECK_LIST` to finance |

## 3. Later

| Id | Item | Owner | Depends on | Status | Notes |
|---|---|---|---|---|---|
| R-10 | Demand votes: threshold alert | Dev | — | Done | See D-16; the app prompts moved to R-19 |
| R-11 | Organization setup templates (DIRECT, FRANCHISE): phase 5 | Dev | — | Done | Built as a checklist only (owner decision); see D-17 |
| R-12 | Retire the franchise ledger: stop writing it, point its screens at Wallet | Dev | R-09 shows no differences for 2-4 weeks | Waiting | |
| R-13 | Driver subscription fee: new feature (fee setup, charging the driver, posting the sale to Wallet) | Owner / Dev | Decision to build | Not started | Does not exist anywhere yet |
| R-14 | Food orders on the central UAM / NMS / DMS and the one sale journal | Owner / Dev | Owner decision (backlog) | Waiting | Backlog by owner decision |
| R-15 | Native-speaker review of the AI-written translations (hi, ta, te, kn, ml, ar) of the new screens | Owner | — | Not started | |
| R-16 | Hybrid organization (franchises in some places, company-run in others) | Other | — | Done | On master (design doc, section 10); see D-22 |
| R-17 | Report of the offline sales cash still held per agent | Dev | — | Done | See D-20 |
| R-19 | Demand votes: the "ask for service here" prompt in the driver app (PROVIDER) and the matrimony apps | Dev | — | Not started | The customer app prompt exists (D-03) |
| R-18 | Franchise and organization onboarding approvals through Rider_WorkflowService: submitting starts a case (process key from settings per organization / application), activation only on the approved callback, reopen on rejected. Approval paths then change at runtime (definitions API) without code | Owner / Dev | Owner go-ahead; agree with Other (franchise onboarding in progress) | Waiting | The checklist (legal profile, KYC, bank, agreement) stays the gate for submitting |

## Done

| Id | Item | Date | Where |
|---|---|---|---|
| D-01 | Operating model per organization, switchable from a date (UAM, privileges 1153/1154, Rider_Web section) | 2026-11-07 | master |
| D-02 | Operator fixed on every ride at booking; uncovered places refuse bookings | 2026-11-07 | master |
| D-03 | Demand votes and the planning screen (privileges 1157/1158), customer app prompt | 2026-11-07 | master |
| D-04 | One commission rule for how a sale is split (franchise service), PROVIDER party | 2026-11-08 | master |
| D-05 | One split per ride, read by Wallet, Payment, DriverEarnings and the finance screen | 2026-11-08 | master |
| D-06 | Company-run sales in the franchise ledger | 2026-11-08 | master |
| D-07 | Wallet: driver earnings and dues, payouts | 2026-11-08 | master |
| D-08 | Wallet: one SALE journal per sale with every party's share; franchise service books it; rides send how they were paid | 2026-11-08 | master |
| D-09 | DriverEarnings pays out from Wallet | 2026-11-08 | master |
| D-10 | Matrimony success fee booked as offline cash collected by the agent; handover journal | 2026-11-08 | master |
| D-11 | Finance in BigDecimal; driver balances in Wallet's liability report | 2026-11-08 | master |
| D-12 | Staff screens: driver payouts (mark paid / reject) and offline cash handover (privileges 1162-1164) | 2026-11-08 | master |
| D-13 | Ledger-versus-Wallet comparison (internal endpoint) | 2026-11-08 | master |
| D-14 | Wallet: one-time move of drivers' unspent ride earnings into the payout balance (`DRIVER_EARNINGS_TRANSFER`, dues recovered first, idempotent per run) | 2026-11-08 | master |
| D-15 | Ledger check screen (Rider app → Finance → Ledger check), privilege 1182 `FRANCHISE_SALE_CHECK_LIST`, staff endpoint `GET /api/v1/franchise/ledger/sale-checks`; Today dashboard header clock | 2026-11-08 | master |
| D-16 | Demand vote threshold alert: hourly job, email `FRANCHISE_DEMAND_THRESHOLD` through NMS, once per place and application per repeat period; threshold (25), window (30 days), repeat (30 days) and recipients (default the support email) configurable per organization in Config (`franchise.demandAlert.*`) | 2026-11-08 | master |
| D-17 | Organization setup checklist: `GET /api/v1/franchise/setup-checklist` (privilege 1188), UAM list of an organization's subscriptions, Rider_Web → Access management → Setup checklist (7 languages, QA ROU_RW_078) | 2026-11-08 | working tree, not committed yet |
| D-18 | rou-shared-lib rebuilt and installed in every web app (the Driver payouts, Offline cash handover, Ledger check and Setup checklist menu items now show) | 2026-11-08 | working tree, not committed yet |
| D-19 | Rider_Web menu tests: org-structure items moved into the Organization step, the demand screen in the Franchise set-up list, Wallet as a core area in the header and sidebar specs | 2026-11-08 | working tree, not committed yet |
| D-20 | Offline sales cash held per agent: `GET /api/v1/wallet/admin/sales/offline-holdings` (privilege 1189), shown on the Offline cash handover screen; a handover is refused above what that agent collected | 2026-11-08 | working tree, not committed yet |
| D-21 | Rider_TrainService starts in Mongo mode again (its default): the dashboard rollup service and job are PostgreSQL-only by property, not by bean condition | 2026-11-08 | working tree, not committed yet |
| D-22 | Hybrid organization: HYBRID operating model in UAM (V38), Ride operator per place, matrimony guard, Rider_Web model picker | 2026-11-08 | master |
| D-23 | Wallet: one-time earnings-transfer job `WALLET_EARNINGS_TRANSFER_ENABLED` (off by default; every organization, keyset pass, lease `wallet-earnings-transfer`, same keys as the endpoint) | 2026-11-09 | working tree, not committed yet |
