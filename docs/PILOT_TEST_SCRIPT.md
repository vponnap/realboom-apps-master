# Matrimony pilot: test script

Run this end to end on the pilot environment (real UAM, gateway, NMS, DMS, Postgres, the customer web app, the ops portal and the mobile app) **before** inviting real users, and again after every deploy that touches matrimony. It covers every user type and the whole application.

How to use it: for each test, do the steps, compare with "Expected", and write **P** (pass), **F** (fail) or **B** (blocked) with a note and the defect number. Anything marked **⚠** is known to be incomplete today (see `docs/developerpending.md`); expect it to fail until fixed.

## 0. Before you start

| Check | Done |
|---|---|
| All services are up and registered: registry, UAM, gateway, NMS, DMS, config, onboarding, workflow, matrimony API, search + Elasticsearch, Postgres, Redis, Kafka | |
| The `MATRIMONY` application is registered in UAM, with grants for customers, agents, associates and staff | |
| `RIDER_INTERNAL_SERVICE_TOKEN`, `UAM_JWT_SECRET`, `MATRIMONY_API_URL` are set on UAM, onboarding and matrimony | |
| SMS works: sender ID and message templates are registered (India: DLT) and a test SMS arrives | |
| E-mail works (SMTP account, From address) and a test e-mail arrives | |
| Firebase: the matrimony Android/iOS apps are registered in the shared project, a test push arrives | |
| HTTPS works on every public host name (certificate valid) | |
| A database backup ran last night and a restore drill has been done (`docs/POSTGRES_BACKUP.md`) | |
| Branding JSON has the support e-mail/phone and the company and grievance officer details; the Terms and Privacy pages have no `[placeholder]` left | |
| Server has headroom: `free -h` shows at least 3 GiB available and `df -h /` under 70% | |

### Test accounts (create them first)

| Account | Role | Used for |
|---|---|---|
| `cust-a`, `cust-b` | Customer (one woman, one man, real mobile numbers you control) | Sections A |
| `cust-c` | Customer who is blocked / reported | A10 |
| `agent-1`, `agent-2` | Agent | Section B |
| `assoc-1` | Associate | Section C |
| `ops-1` | Ops staff (reviewer / activation) | Section D |
| `admin-1` | Admin / super admin | Sections B, C, D |

## A. Customer

| ID | Test | Steps | Expected | Result |
|---|---|---|---|---|
| A1 | Sign up with mobile OTP | Open the login page, enter `cust-a`'s mobile, request the code | SMS arrives in under a minute; correct code signs in; a wrong code is refused with a clear message | |
| A2 | Sign up with e-mail OTP | Same with an e-mail address | E-mail arrives; sign-in works | |
| A3 | Legal notice | Login page footer | "By continuing you agree to our Terms of Use and Privacy Policy" links open both pages in a new tab; no `[placeholder]` text | |
| A4 | Create profile | Home → "Create your profile"; fill every section; save | Saves; Home shows "Under review" and the completion ring; steps checklist updates | |
| A5 | Photos | Upload up to the limit; try a wrong type and an oversize file; set a primary photo; delete one | Valid photos upload; bad files are refused with a message; primary/delete work | |
| A6 | Profile hidden until approved | Sign in as `cust-b`, search for `cust-a` | `cust-a` is not found until ops approves (D2) | |
| A7 | Verification | Settings → verify mobile with the code; confirm the e-mail | Checks turn green; progress bar moves | |
| A8 | Search and filters | Search by age, place, community, diet, family type; page through results | Results match filters; empty state is clear; paging works | |
| A9 | Suggestions | Home and Search → Suggested; dismiss one | Suggestions show; a dismissed member does not return | |
| A10 | Interests | `cust-b` sends an interest to `cust-a`; `cust-a` accepts. Repeat: decline, and withdraw | Statuses change on both sides; both get a notification; cannot send twice | |
| A11 | Messaging rules | Before acceptance try to message; after acceptance send text and an attachment; delete one message | Blocked before acceptance; works after; attachment downloads; delete-for-everyone shows "deleted" on both sides; read ticks update | |
| A12 | Favourites, viewers | Favourite a member; open someone's profile | Appears in Favourites; the other member sees the visit in Profile viewers | |
| A13 | Block and report | `cust-a` blocks `cust-c` and reports them | They cannot find or message each other; the report reaches ops (D4); unblock works | |
| A14 | Privacy settings | Change what others can see (photos, contact) | Another account sees the change immediately; hidden fields show a "hidden" state, not an error | |
| A15 | Notifications | Trigger interest, accept, message with the app closed | In-app bell updates; push (mobile) and e-mail/SMS arrive as chosen in Settings; preferences are respected | |
| A16 | Membership | Open Membership, choose a plan, follow the offline payment steps | Pending/awaiting state is clear; after ops activates (D5) the plan shows as active with the right expiry | |
| A17 | Credits and payments | Credits balance and history; Payments history | Numbers match what ops activated; table paging works | |
| A18 | Referrals | Share the referral code; a new customer registers with it | Referral shows as pending; reward appears once the referred customer is activated | |
| A19 | Success stories | Submit a story; view the wall | Story is "pending review" for the author only; appears on the wall once approved (D7) | |
| A20 | Help and policies | Help & support, Terms, Privacy | FAQ opens; contact details are the real ones; policy pages readable on a phone | |
| A21 | Language and theme | Switch language (all 7) and several themes | Whole app translates; no clipped text; the dropdown is readable in dark themes | |
| A22 | Session safety | Stay idle past the timeout; "Sign out everywhere"; sign in on two devices | Idle prompt appears; sign out everywhere ends the other session; token refresh works | |
| A23 | Deactivate and delete | Deactivate, sign back in; then delete (type DELETE) | Deactivation is reversible; delete removes the account and signs out; the member can no longer be found | |

## B. Agent ⚠

| ID | Test | Steps | Expected | Result |
|---|---|---|---|---|
| B1 | Create an agent | As `admin-1`, create `agent-1` | The agent can sign in through UAM (today the backend creates a local-only account that cannot) | |
| B2 | Agent portal access | `agent-1` opens the staff portal | Sees only agent screens (dashboard, add customer, own customers) ⚠ these screens are not in the portal navigation yet | |
| B3 | Add a customer | `agent-1` adds a customer | The customer can sign in with their mobile; appears under this agent | |
| B4 | Referral by code | A customer registers using `agent-1`'s code | Linked to `agent-1`; reward credits follow activation | |
| B5 | Isolation | `agent-2` looks for `agent-1`'s customers | Not visible | |
| B6 | Agent cannot approve | `agent-1` tries to open review/activation screens | Refused | |

## C. Associate ⚠

| ID | Test | Steps | Expected | Result |
|---|---|---|---|---|
| C1 | Create and sign in | Create `assoc-1`; sign in | Treated as an associate, **not** as a customer; correct menu | |
| C2 | Allowed actions | Do each action an associate is meant to do | Works; everything else is refused | |

## D. Ops and admin

| ID | Test | Steps | Expected | Result |
|---|---|---|---|---|
| D1 | Staff sign-in and menu | `ops-1` and `admin-1` sign in to the portal | Each sees only the screens their privileges allow | |
| D2 | Profile review | Approve `cust-a`'s profile; reject another with a reason | Approved profile becomes searchable; the customer is told; a rejected profile shows the reason | |
| D3 | Photo verification | Verify and reject a photo | Customer's "photo verified" check updates | |
| D4 | Reports and blocks | Open the report from A13; act on it (warn / suspend) | Action recorded; suspended member cannot sign in | |
| D5 | Activate membership | Confirm the payment and activate `cust-a` | Plan active; referral reward credited to the agent; customer notified | |
| D6 | Plans and settings | Edit a plan; change rate-limit settings | Change appears for customers; limits are enforced | |
| D7 | Story moderation | Approve a story | Appears on the wall and on Home | |
| D8 | Agent management | Create, disable and re-enable an agent | Disabled agent cannot sign in | |
| D9 | Audit trail | Look up the actions from D2-D8 and the customer screen views | Each is recorded with who, what and when | |
| D10 | Relationship manager cases | Assign a case to a manager and to yourself | Case shows under the right owner | |

## E. Platform

| ID | Test | Expected | Result |
|---|---|---|---|
| E1 | Mobile app smoke (Android, one iOS if used): install, sign in, create profile, send interest, chat, receive push | Works on a mid-range phone; push opens the right screen | |
| E2 | Phone browsers (Chrome Android, Safari iOS) on the web app | Layout fits; chat and Settings are usable | |
| E3 | Speed: Home, Search, Chat open on 4G | Each usable in under 3 seconds | |
| E4 | Access control: change an id in the URL to another member's data; use an expired token; call an ops endpoint as a customer | All refused; no other member's private data is shown | |
| E5 | Small load: 30 people use the app together for 15 minutes | No errors; `docker stats` shows no container near its limit; load average stays under the number of CPUs | |
| E6 | Restart drill: restart one service and the whole server | Services come back by themselves; no data lost | |
| E7 | Backup and restore drill | A restore into a scratch database has the expected data | |
| E8 | Monitoring: stop a service on purpose | An alert reaches the team within 5 minutes | |

## Go / no-go

Go only when **all** of these are true:
- Every A, D and E test passes, and B and C pass for the roles taking part in the pilot.
- No open defect that loses data, exposes another member's data, or blocks sign-in or payment.
- SMS and e-mail delivery, backups, HTTPS and monitoring are in place (section 0 all ticked).
- A named person owns each of: daily profile review, payment activation, support inbox, and the on-call phone.

| Defect # | Test ID | What happened | Severity | Owner | Fixed in |
|---|---|---|---|---|---|
| | | | | | |

Signed off by (name, date): ______________________
