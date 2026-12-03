# Wallet: user journeys and the safe rollout plan

Purpose: one clear picture of who uses the wallet, what each person is trying to do, and how the screens should lead them there, **without changing any existing screen, route, privilege or API**. Everything below is additive; nothing is removed until it has been replaced and checked.

Audience: product, operations leads and the engineers who build it. Sizes: S = days, M = 1-2 weeks.

---

## 1. Who uses the wallet

| Person | Goal in one line | Where they work today |
|---|---|---|
| **Super admin / finance** | Put money into the system, see where it is, make sure the books balance | Wallet administration (12 screens) |
| **Department head** | Receive credits, share them with my team, see where they went | Agent wallet: My wallet, Share with my team, Team money movement |
| **Agent** | Take cash or float, load credits for a customer, hand cash over, see my earnings | Agent wallet: Load credits, My customers, Earnings |
| **Customer** | See my balance and history (in the customer app) | Customer app (out of scope here) |

## 2. What exists today (inventory, so nothing is lost)

**Agent area** (`/wallet/agent/...`): My wallet (overview), Load credits, My customers, Share with my team, Team money movement, Earnings, Transactions.

**Admin area** (`/wallet/admin/...`): Overview, User wallets, Agents, Journals, System accounts, Commission rules, Agent links, Apps, Reports, Team money movement, Fund department heads, Reconciliation.

All of these stay, at the same paths, behind the same privileges.

## 3. The problems operational users hit

1. **Screens are organised by system area, not by task.** To fund a head you must know the money goes through "User wallets" or now "Fund department heads".
2. **Ledger vocabulary** (float, lot, hold, journal, settlement) with no explanation.
3. **Errors and empty states do not say what to do next.**
4. **No single place shows "where is the money"** from admin down to a team member.
5. **Cash handover has no screen** (the endpoint exists with no caller).
6. **Two sidebar groups** (Agent wallet and Wallet administration) that overlap for a department head who is also an admin.

## 4. The journeys (target picture)

### 4.1 Super admin / finance

```
Wallet home
 |-- "Money in the system" (tiles: total, held, agent float, commission owed)  -> existing Overview
 |-- Add credits
 |     |-- to one person            -> existing User wallets > Grant
 |     '-- to department heads      -> existing Fund department heads
 |-- Where did it go?               -> existing Team money movement
 |-- Needs attention (mismatch, frozen account, failed posting) -> Reconciliation / Journals
 '-- Set up (Apps, Commission rules, Agent links, System accounts)
```
Seamless means: from the home screen, each task is one click, and after finishing it you land on a **result page** that says what was posted and links to the journal.

### 4.2 Department head

```
Wallet home
 |-- My balance (per app)           -> existing My wallet
 |-- Share with my team             -> existing Share with my team (equal or per person)
 |-- Where did it go?               -> existing Team money movement
 '-- My history                     -> existing Transactions
```
Before posting, show **"After this you will have X left"**. After posting, show **who received what**.

### 4.3 Agent

```
Wallet home
 |-- Load credits for a customer    -> existing Load credits (cash or float)
 |-- My customers                   -> existing My customers
 |-- Hand over cash                 -> NEW screen (endpoint already exists)
 '-- My earnings                    -> existing Earnings
```

## 5. Principles that keep it seamless and safe

1. **Additive only.** New screens and wording are added; no route, privilege name, API path or screen key is renamed or removed.
2. **Same privileges.** A person sees a home card only if they hold the privilege for what it opens; a card is a link, not a new permission.
3. **Old paths keep working.** Bookmarks and the sidebar still open the same screens.
4. **Plain words first, ledger words second.** "Reserved for bookings" with "held" as secondary text.
5. **Every action ends with proof.** A result page with the amount, who, when and the journal reference.
6. **Every empty state and error says the next step.**
7. **Every new string in all 7 languages**, with native-speaker review before production.
8. **Audit screen keys:** each new screen gets a new key; existing keys are untouched.

## 6. Phased rollout

| Phase | What | Risk | Size |
|---|---|---|---|
| **1. Wallet home** | A new landing page at `/wallet` per role with 3-4 task cards that link to **existing** screens. Becomes the default landing; the sidebar is unchanged | Low (links only) | M |
| **2. Plain language** | Friendlier labels and a "?" glossary on key terms; explanatory text on every number | Low (text only) | S |
| **3. Safer posting** | "After this you will have X left" on loads and shares; result page after posting; clearer error messages | Low-medium (touches the load and share screens) | M |
| **4. Cash handover** | New agent screen over the existing settlement endpoint | Medium (money movement; needs tests and a privilege) | M |
| **5. Money picture** | A single "where did it go" view from admin to department to person | Low (read-only) | M |
| **6. Sidebar regrouping** | Merge into My money / Team / Finance / Setup, behind a setting so it can be switched back | Medium | S |
| **7. Controls** | Daily limits per head, approval above a threshold, alerts | Medium (new rules) | M-L |

Order: 1 → 2 → 3 first (all low risk and visible), then 4 and 5, then 6 and 7.

## 7. How we avoid breaking anything

- **Feature flag for the new home page and sidebar grouping.** Off means exactly today's behaviour.
- **Tests before and after:** the existing wallet-web and wallet-service suites must stay green; each new screen ships with its own spec.
- **Route checklist:** a test lists every current route and privilege and fails if one disappears.
- **Pilot first:** switch the flag on for one organization and watch the audit screen for errors before wider use.
- **Rollback:** switching the flag off restores the old landing and sidebar immediately.

## 8. Acceptance check per journey

A journey is done when a new operational user, with no training, can:

1. Find the task from the home screen in one click.
2. Complete it with no ledger vocabulary needed.
3. See proof of what happened, and where to look next.
4. Recover from a mistake or an error without asking for help.

## 9. Not in this plan (tracked in the backlog)

Organization-level treasury, statement export, alerts, bulk CSV funding. See `FEATURE_ENHANCEMENTS_BACKLOG.md`.
