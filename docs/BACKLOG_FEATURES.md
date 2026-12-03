# Backlog: franchise, hybrid and company-run features

Development is **on hold** (owner decision, 2026-11-09). The application serves the **franchise model** now; company-run
(DIRECT) and HYBRID organizations are already supported by the design and can be switched on later. This file lists what is
left, so nothing is lost while development waits. Day-to-day status of the rollout stays in
[FRANCHISE_ROLLOUT_TRACKER.md](FRANCHISE_ROLLOUT_TRACKER.md); the design is in [OPERATING_MODEL_DESIGN.md](OPERATING_MODEL_DESIGN.md).

## Why franchise now and company-run / hybrid later needs no redesign

- **The operating model is a per-organization setting** in UAM (DIRECT, FRANCHISE or HYBRID) with a start date. Moving an
  organization to company-run or hybrid is a scheduled change on Access management → Organizations, not code.
- **Who runs a sale is decided once, at the sale**, in one resolver per vertical (rides: `RideOperatorResolver`; matrimony:
  `FranchiseModelGuard`) and stored on the sale. Nothing else branches on the model, so a later switch never changes past sales.
- **Money follows the commission plans**, by scope (franchise, city, application, platform). A franchised place uses the
  franchise's plan, a company-run place the organization's. Every sale is one Wallet SALE journal either way.
- **Everything new is behind switches, off by default** (see "Switches" below). Running franchise-only today needs only the
  set-up steps R-01 to R-04 of the tracker.

## 1. Built but not committed yet (in the working tree)

Finished and tested unless noted; to be committed after merging the latest master.

| Item | What | Test state |
|---|---|---|
| R-05 | rou-shared-lib rebuilt and installed in all 6 web apps (new menu items show) | done |
| R-06 | Rider_Web menu, header and sidebar specs aligned (org-structure in the Organization step, Wallet as a core area) | 120/120 |
| Train fix | Rider_TrainService starts in Mongo mode (its default) again: dashboard rollup is PostgreSQL-only by property | Mongo 4/4, Postgres 1/1 |
| R-17 | Offline sales cash held per agent: `GET /api/v1/wallet/admin/sales/offline-holdings` (privilege **1189**), list on AdminWeb → Offline cash handover, handover refused above what that agent collected | AdminWeb 21/21; **Wallet integration tests not run to the end yet** |
| R-19 (part) | Place lookup for the "ask for service here" prompt: `GET /api/v1/franchise/demand-votes/place` (privilege **1190**), by map point (Config city → linked place) or profile city name | **franchise tests not run yet** |
| R-19 (part) | Driver app: "Want to drive here?" card on the dashboard when the driver is in a place no franchise covers (vote intent PROVIDER) | 6/6 |

Before committing: run `./gradlew test` for Rider_WalletService (SaleIntegrationTest, PostingRulesTest, OfflineHoldingServiceTest)
and Rider_FranchiseService (DemandPlaceOnPostgresTest, DemandVoteControllerTest, CityPlaceLocatorTest, FranchiseServiceApplicationTest),
`flutter analyze` in Rider_DriverApp, and check that privileges 1189 and 1190 are still free on master (renumber if taken; both
`privilege.json` copies must stay identical).

## 2. Development backlog

### Needed before or during the franchise trial

| Id | Feature | Notes |
|---|---|---|
| B-01 | **R-19 matrimony prompt**: "Want to run a matrimony franchise here?" (intent PARTNER) on the member's profile city, in matrimonial-web-customer and matrimonial-flutter | Approved design; backend lookup by city name is built (part of section 1). Needs the 7 languages on the web app |
| B-02 | **R-08** Sign-in `franchiseIds` lookup reads the operating model ("FRANCHISE or HYBRID today") instead of role prefixes | After R-01 marks the organizations |
| B-03 | Demand alert to the holders of privilege 1158 (franchise admins) instead of only the organization's support email or a configured list | Needs a UAM internal "users holding a privilege in an organization" read |
| B-04 | A demand prompt for places outside every Config city (today such a point finds no place, so no prompt) | Needs a point-to-place lookup that does not depend on Config cities |
| B-05 | Driver app texts in more languages (the app has no translation framework yet; texts are English constants) | Same for the customer app's prompt |

### For company-run (DIRECT) and HYBRID organizations

| Id | Feature | Notes |
|---|---|---|
| B-06 | Decide what happens to an organization's franchises when it switches FRANCHISE → DIRECT: closed automatically on the date, or left to an admin | Design doc, section 9, open item 3 |
| B-07 | Setup checklist: also check that each Config city is linked to a place and that a DIRECT/HYBRID organization has a company commission plan per city it runs | The checklist today checks plans per application |
| B-08 | Setup templates that copy plans from a source organization (the owner chose "checklist only" for now) | Revisit when many organizations are onboarded |
| B-09 | An explicit per-city "company-run here" setting for HYBRID, if franchise coverage alone is not enough | Today: a place no franchise covers is run by the organization |

### Other verticals and money

| Id | Feature | Notes |
|---|---|---|
| B-10 | **R-14** Food orders: operator resolver, central UAM / NMS / DMS, and the one Wallet sale journal | Backlog by owner decision |
| B-11 | **R-13** Driver subscription fee (fee setup, charging the driver, posting the sale to Wallet) | Does not exist anywhere yet |
| B-12 | The operator on the completed-ride event | Design doc, phase 2 |
| B-13 | **R-12** Retire the franchise commission ledger and point its screens at Wallet | After 2-4 weeks with no differences on the Ledger check (R-09) |
| B-14 | Franchise payouts through the payment gateway (`franchise.payout.disbursement-enabled` stays false; approvals only record the decision) | See FRANCHISE_SETUP_GUIDE.md, "What is not built yet" |
| B-15 | Franchise network items not built: per-agent deal terms, targets and incentives, credit limit as a scoped rule with second-person approval | FRANCHISE_NETWORK_DESIGN.md |

### Workflow and quality

| Id | Feature | Notes |
|---|---|---|
| B-16 | **R-18** Franchise and organization onboarding approvals through Rider_WorkflowService (approval paths changed at runtime, no code) | Waits on go-ahead and on the parallel onboarding work |
| B-17 | Fix `RideLifecycleTemplatesTest` in Rider_NMS (the promo SMS template contains a `%` the test forbids) | Fails on master, unrelated to the franchise work |
| B-18 | **R-15** Native-speaker review of the AI-written translations (hi, ta, te, kn, ml, ar) of all new screens | Owner |

## 3. Set-up and operations (no code)

From the tracker, in order: **R-01** mark franchise organizations, link Config cities to places, create the commission plans;
**R-04** run the one-time driver earnings move; **R-02** turn the switches on; **R-03** grant the new privileges; **R-09** watch
the Ledger check daily during the trial.

### Switches (all off by default)

`RIDE_OPERATOR_ENABLED`, `FRANCHISE_SALESJOURNAL_ENABLED`, `RIDE_SALES_LEDGER_ENABLED`,
`RIDE_SALES_JOURNAL_ENABLED`, `DRIVER_EARNINGS_WALLET_PAYOUTS` (after R-04), `FRANCHISE_DEMANDALERT_ENABLED`,
`FRANCHISE_CONFIG_LIVE_ENABLED` (+ `FRANCHISE_CONFIG_URL`).

### Privileges to grant (SUPER_ADMIN only today)

| Id | Name | To whom |
|---|---|---|
| 1153 / 1154 | `ORGANIZATION_OPERATING_MODEL_READ` / `_UPDATE` | platform admins |
| 1157 | `FRANCHISE_DEMAND_VOTE_CREATE` | customer, driver and matrimony member roles |
| 1158 | `FRANCHISE_DEMAND_SUMMARY_LIST` | franchise admins |
| 1162 | `WALLET_OFFLINE_HANDOVER_CREATE` | branch / cash staff |
| 1163 / 1164 | `DRIVER_PAYOUT_LIST` / `_UPDATE` | finance |
| 1182 | `FRANCHISE_SALE_CHECK_LIST` | finance |
| 1188 | `FRANCHISE_SETUP_CHECKLIST_READ` | platform and organization admins |
| 1189 | `WALLET_OFFLINE_SALES_HELD_LIST` (not committed yet) | branch / cash staff and finance |
| 1190 | `FRANCHISE_DEMAND_PLACE_READ` (not committed yet) | customer, driver and matrimony member roles |

## 4. Things to know

- 2026-11-08: the `Rider_ResilientClient/config-client` sources were deleted from the shared working tree and the deletion was
  staged (not by this work). They were restored from HEAD. If a service fails with "Could not find com.railcab:realboom-config-client",
  check that folder first.
- A backup of the working tree before the last master merge is kept at `refs/backup/pre-master-merge`.
