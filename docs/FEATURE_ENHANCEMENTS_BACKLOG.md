# Feature enhancements backlog (wallet, notifications, matrimony)

Items identified while building organizations, wallet, notifications and onboarding that are **not done yet**. Grouped by area, each with why it matters and a rough size (S = days, M = 1–2 weeks, L = several weeks). Nothing here is committed to a date.

Items for the identity and organization service are in [UAM_FEATURE_ENHANCEMENTS.md](UAM_FEATURE_ENHANCEMENTS.md).

## 1. Wallet

| # | Enhancement | Why | Size |
|---|---|---|---|
| 1.1 | **Fund department heads screen (super admin)** | A list of org-builder departments and their heads with an amount per head, one confirm, journals recorded per head. Uses the existing grant journal | M |
| 1.2 | Remove duplicate navigation on the Wallet overview | The quick-link chips repeat the sidebar | S |
| 1.3 | Plain-language wallet guide for operations (what each screen is for, a glossary: float, credit limit, lot, hold, settlement) | Operational users struggle with the vocabulary | S |
| 1.4 | Guided tasks on the home screen ("add credits to a department head", "share with my team", "settle cash") | Replaces hunting through 10+ sidebar items | M |
| 1.5 | Organization-level treasury account | Super admin funds the organization once, then heads draw from it; today credits are granted to individual wallets | L |
| 1.6 | Head-of-department transfer rules (limits per day and per person, approval above a threshold) | Managers can share with their direct team; no limits or approvals | M |
| 1.7 | Cash handover screen | The settlement endpoint exists with no caller; agents cannot hand cash over in the UI | M |
| 1.8 | Rider_AdminWeb wallet screens | The team and movement screens exist only in the main host | M |
| 1.9 | Reconciliation explained and actionable (what a mismatch means, who fixes it) | Status shows Passed/Failed with little guidance | S |
| 1.10 | Agent load: show only apps registered and enabled, with a clear reason when the agent does not hold an app | The dropdown was empty for organization admins; the registered-app list fix is in, but needs the explanation text and a "request access" path | S |
| 1.11 | Statement export (CSV/PDF) per user, department and period | Needed for finance sign-off | M |
| 1.12 | Alerts: low float, large transfers, failed postings | No proactive alerts | M |

## 2. Notifications

| # | Enhancement | Why | Size |
|---|---|---|---|
| 4.1 | Preview a template with a sample organization before saving | Admins cannot see how `{{organizationName}}` renders | S |
| 4.2 | Per-organization sender identity (from name, reply-to, SMS sender id, WhatsApp number) | Messages carry the organization name in the body but go out from the platform sender | M |
| 4.3 | Per-organization channel switches and quiet hours | Channels are global | M |
| 4.4 | Template versioning, approval and rollback | An edit goes live immediately | M |
| 4.5 | Delivery dashboard per organization (sent, delivered, failed by channel and reason) | Logs exist but are not summarized | M |
| 4.6 | Language per recipient for organization templates | The 7 languages exist for screens, not for messages | M |
| 4.7 | Remove one-time passwords from stored message bodies | Welcome and activation emails carry a one-time password that NMS keeps in its log; use a one-time link instead | M |
| 4.8 | DLT template registration workflow for SMS in India | `externalTemplateId` is entered by hand | S |

## 3. Matrimony onboarding

| # | Enhancement | Why | Size |
|---|---|---|---|
| 5.1 | Online payment of the onboarding fee (gateway) | Cash-first today; gateway "later" | L |
| 5.2 | Agent targets and commission statements | Earnings exist; no targets or statements | M |
| 5.3 | Customer segregation by application as separate screens | The Users list now filters by application; dedicated views per application remain | M |
| 5.4 | Profile review queue SLAs and reassignment | "Under review" has no timers or escalation | M |
| 5.5 | Account Centre profile page parity across the member app and ops app | Customer profile page redesigned; ops-side profile view is separate | S |

## Deploy and verify

Not enhancements, but easy to miss when this work goes out:

1. Commit everything (both `privilege.json` copies must stay identical; new privilege ids: 886 `ORGANIZATION_ADMIN_CREATE`, 887 `WALLET_ADMIN_APP_CREATE`, 888 `WALLET_ADMIN_APP_AVAILABLE_LIST`, 889 `WALLET_AGENT_APP_LIST`).
2. Deploy order: Config, UAM, Gateway, SearchAPI, NMS, Onboarding, Wallet, matrimony API, then web apps together; hard refresh.
3. Restart UAM so the organization admin refresh and membership backfill run; then run the search re-index once so users get their applications and departments.
4. NMS: a Mongo index and a Postgres migration change the template uniqueness rule; confirm the old Mongo index was dropped.
5. Grant the new privileges to roles that need them (only SUPER_ADMIN has them by default).
6. Set `railcab.uam.organization-admin.login-url` so the administrator welcome email carries a sign-in link.
7. Organization admins must sign in again to pick up new application access in their token.
