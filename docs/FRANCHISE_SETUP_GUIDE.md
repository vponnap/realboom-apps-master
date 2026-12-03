# Franchise setup guide: from a fresh platform to a working owner with agents

For platform administrators (super admin and ops staff). It follows the screens of Rider_Web as they are built today.
Attaching an application to a franchise never subscribes the organization and never gives anyone access to the application: both
are deliberate steps in steps 2 and 6 below.

## How the pieces fit

- An **application** is a product from UAM's fixed catalogue (for example `PASUPU_KUMKUMA_MATRIMONY_APP`). Its code is unique and
  cannot be typed or changed.
- An **organization** is subscribed to the applications it uses. The home page, sidebar and header show only the applications the
  organization is subscribed to and the user may open.
- A **franchise** belongs to the organization. For each application it takes, it has **agent places** (a limit) and a **fee**.
- The **owner** runs the franchise. **Agents** are added by the owner, up to the number of places.
- For every application a franchise takes, two fixed roles exist and are created automatically:
  `FRANCHISE_OWNER_<APPLICATION_CODE>` and `FRANCHISE_AGENT_<APPLICATION_CODE>`. Nobody picks a role by hand.
- A super admin already holds every privilege and needs none of these roles.
- Money rules (fee schedule, commission plans, referral plans, payout rules) are optional for onboarding. They start empty, and
  nothing is paid out yet (see "What is not built").

## 0. Before you start (once per environment)

1. Deploy in this order: registry, UAM, franchise service, gateway, NMS and matrimony API, then the web apps.
2. Check that UAM, the franchise service and NMS are up. Franchise owners and agents cannot sign in while the franchise service is
   down.
3. Sign in as the super admin and confirm the organization shown in the header (for example "Default organization").
4. The new franchise privileges are granted to the super admin only. Platform staff and franchise people see nothing until you
   grant them (step 7).

## 1. Create the application (Access · Configuration → Applications)

1. Open **Applications → New**.
2. Pick the application from the list. The panel on the screen lists every catalogue application with its unique code, name,
   purpose and type, and marks the ones already created.
3. The chosen code appears in a read-only box (use the copy button). Fill the rest (name, description, base URL, landing page,
   support email) and save.
4. Repeat for every application the organization will offer. Skip this step for applications that already exist.

## 2. Subscribe the organization to the application (Access · Configuration → Organizations)

1. Open **Organizations**, choose the organization, and open its applications.
2. Subscribe it to each application the franchises will use.
3. This step is deliberate: attaching an application to a franchise (opening a franchise, adding an application to one, or adding an
   agent) does **not** subscribe the organization and does not give anyone access. If the organization is not subscribed, the call
   is refused with 409 and nothing is created; the message reads `Subscribe <Organization> to <Application> first in Access management >
   Organizations`. Subscribe the organization here, then try again.

## 3. Define franchise plans (Access · Configuration → Franchise plans)

A plan suggests the **agent places** and **fee** for an application in a **place**. Places (state, district, city, municipality, town, ward, mandal, village) come from one shared list, so first make sure the places you sell in exist.

**3a. Load the places (once, platform administrator; Access · Configuration → Locations).** The list of places is shared by every organization. The states and districts of the geography shipped with the web app can be loaded in one go: run `node Rider_FranchiseService/ops/seed-locations-from-geo.mjs --countries IN --chunk 5000 --out locations-IN` and import the files `locations-IN-001.csv`, `-002.csv`, ... in order with **Locations → Import** (use **Check file** first: it reports every wrong row without writing). Cities, municipalities, towns, wards, mandals and villages are not in that geography: import your own list in the same CSV format (`Rider_FranchiseService/ops/sample-locations-urban.csv` shows the columns with a tiny invented sample), or add single places with **Locations → Add**. Importing the same file twice is harmless. A place that a plan uses cannot be deactivated.

**3b. The plan.**

| Field | Meaning |
|---|---|
| Application | The application the plan is for |
| Applies to | **A place** (one state, district, city, town, ... chosen State → District → place), **All places of a type** (for example every town under a district, or every city in a state), **A whole country**, or **General** (everywhere, the last fallback) |
| Agent places | How many agents a franchise may have |
| Fee and currency | The franchise fee; the platform default currency is used when you leave it blank |

1. Open **Franchise plans → New**, set the application, what it applies to, the agent places and the fee, and save.
2. Each place has **one plan per application**. The price can differ by place type: for example a city, a town and a municipality under the same district can each have their own price. Either give every place its own plan, or add one **type default** per type ("all towns under Krishna district") and add an own plan only for a place that should differ.
3. When a franchise is opened for a place, the suggestion is the first plan found in this order: the place's own plan, a type default for its type (under its district, then its state, then the country), the nearest parent's plan (district, then state), the country's plan, the application's general plan. The **Open franchise** form shows which one it used (for example "inherited from Krishna district").
4. These figures are suggestions; you can change them for an individual franchise in step 5.
5. Plans from before places existed were converted automatically: their state, district or city became a place and the plan points at it; nothing was lost. The old free-typed fields still work for one release.

Privileges (all new ones go to SUPER_ADMIN only until you grant them in step 7): managing places needs `LOCATION_CREATE`, `LOCATION_UPDATE`, `LOCATION_STATUS_UPDATE`, `LOCATION_IMPORT_CREATE` (and `LOCATION_LIST`, `LOCATION_READ`, `LOCATION_CHILDREN_LIST` to see them); editing plans needs the existing `FRANCHISE_PLAN_*` plus `LOCATION_LIST` and `LOCATION_CHILDREN_LIST` for the place picker; the "what applies here" suggestion needs `FRANCHISE_PLAN_RESOLVE_READ`.

## 4. Optional: money rules (Franchise · Rules)

Do this now or later. A fresh environment has no rules, so posting a payment fails with "No commission plan" until you add one.

1. **Fee schedule**: add effective-dated fee rows. Each is a fixed amount or a percentage, with optional minimum and maximum, and
   GST inclusive, exclusive or not applicable, plus the GST rate. Rules can apply to the whole platform, a vertical, a city and
   vertical, or one franchise (the most specific wins).
2. **Commission plans**: add a plan per vertical. Lines are percentage or fixed; the owner is the remainder, and the lines must add
   up exactly. A rule in force is never edited: close it, or add a new version.
3. **Referral plans** and **Payout rules** (minimum payout, payout fee): add them if you use them. Referral is 0% by default.
4. Use **What applies** to check which rule applies to a franchise, city, vertical and date.
5. An optional example with the spec's defaults is in `Rider_FranchiseService/ops/example-money-rules.sql`.
6. **Franchise packages** (optional): a package is a saved starting point for one application (agent places, fee, commission lines,
   referral). Pick one when you open a franchise, and its commission and referral become that franchise's own plans, created together
   with the franchise. You can override any part in the request; with no package and no values the platform plan applies. Setting a
   commission while opening needs the commission-plan create privilege (and the referral-plan one for a referral). Four example
   packages, labelled EXAMPLE and to be confirmed by the owner, are in `Rider_FranchiseService/ops/example-package-templates.sql`.

## 5. Open the franchise and its owner (Access · Configuration → Franchises)

1. Open **Franchises → New**.
2. Add the applications the franchise takes. For each, set the **agent places**, the **fee** and optionally the currency
   (start from the matching plan in step 3).
   The organization must already be subscribed to each application (step 2), otherwise the save is refused with a message that
   names the organization and the application.
   **Place (optional, needs the place-list privileges):** pick the place the franchise covers. The agent places and fee are filled in from the
   plan that applies to that place (and the form says where it came from: the place's own plan, a place above it, or the country); change
   them if this franchise differs. A place can belong to **one active franchise per application** in the organization: a second franchise for
   the same place and application is refused with the code of the franchise that holds it, until that franchise is closed or inactive. The
   same place may be used for another application, and by another organization.
3. Choose the owner:
   - **Existing user**: pick the user.
   - **New owner**: enter name, email and phone. The platform creates a login for them that signs in with an emailed one-time code,
     and sends a welcome mail through NMS.
4. Save. The franchise gets a code, and the owner receives the owner role of each application (`FRANCHISE_OWNER_<APP>`), created
   automatically if it did not exist.
5. To give a franchise more places later, edit the application terms on the franchise. An owner who runs out of places can ask for
   more; the request is mailed to the platform admin, who raises the limit here.

## 6. Give the owner access to the application (Access · Configuration → Applications → Application access)

1. Open the application and its **Application access** section (API: `POST /api/v1/uam/application-access`, privilege
   `APPLICATION_ACCESS_GRANT`; `GET /api/v1/uam/application-access` lists the grants, `DELETE /api/v1/uam/application-access/{id}` revokes one).
2. Grant access with subject type **ROLE** and the role `FRANCHISE_OWNER_<APP>` (everyone who owns a franchise in that application), and
   again with `FRANCHISE_AGENT_<APP>` so agents can sign in to it. Granting to the role once covers every current and future owner or
   agent; granting to a single **USER** (subject type USER, the user id) opens it for that person only.
3. This is a deliberate step, and nothing does it for you: attaching an application to a franchise and adding an agent no longer grant
   access. Until it is done, an owner or agent exists and has the right role but cannot sign in to the application.

## 7. Grant privileges to roles (Access · People → Roles)

The new privileges belong to the super admin only until you grant them.

| For | Role | Grant (see `docs/FRANCHISE_CORE_API.md`, section 10, for the full list) |
|---|---|---|
| Platform franchise staff | A role you create, for example "Franchise admin" | The Franchise rules screens (fee schedule, commission plans, referral plans, payout rules, what applies), ledger and statement, payout requests and `PAYOUT_APPROVE_UPDATE` for payout approvals |
| Franchise owners | `FRANCHISE_OWNER_<APP>` | Nothing to do: the franchise service gives the role exactly `FRANCHISE_MINE_LIST`, `FRANCHISE_AGENT_LIST`, `FRANCHISE_AGENT_CREATE`, `FRANCHISE_AGENT_REQUEST_CREATE`, `FRANCHISE_MEMBER_LIST`, `LEDGER_ENTRY_MINE_LIST`, `COMMISSION_STATEMENT_MINE_READ`, `PAYOUT_REQUEST_CREATE`, `PAYOUT_REQUEST_MINE_LIST` (own franchises, agents and members, add agent, ask for more agents, own earnings and statement, own payouts). |
| Agents | `FRANCHISE_AGENT_<APP>` | Nothing to do: the franchise service gives the role exactly `LEDGER_ENTRY_MINE_LIST`, `COMMISSION_STATEMENT_MINE_READ`, `PAYOUT_REQUEST_CREATE`, `PAYOUT_REQUEST_MINE_LIST` (own earnings and statement, own payouts; no franchise list, because an agent owns none). |

The owner and agent roles never carry anything that sets a money rule, approves a payout or shows every franchise's ledger (`PAYOUT_APPROVE_UPDATE`, the rule and plan privileges, `LEDGER_ENTRY_LIST`, `COMMISSION_STATEMENT_READ`, `PAYOUT_REQUEST_LIST`, `FRANCHISE_LIST`). Platform staff therefore need a separate role (the first row); holding an owner or agent role gives them none of it.

The franchise service keeps the two roles complete: whenever a franchise is opened, an application is added or an agent is added, and once for every application in use at each start, it asks UAM to ensure them. UAM creates a missing role and **adds** any of those privileges the role lacks; it never removes a privilege, so anything you add to these roles in the role builder stays, and roles that an older release created with no permissions are repaired automatically. (If you must remove one of the privileges above from a role, it will be added back at the next start.)

Use the role builder's **View** and **Manage** choices for the platform staff role; **Manage** includes **View**. Nobody should hold
an administrator role code for franchise work: those are refused by design.

## 8. The owner onboards agents (My franchises, Members and agents)

1. The owner signs in with the emailed code and opens **My franchises**. They see only their franchise and the places used, for
   example "3 of 20".
2. Add an agent: choose the application, enter full name, email and phone, and save. A place is reserved first. Then the platform
   creates the login (or reuses an existing one), assigns `FRANCHISE_AGENT_<APP>`, grants access, and confirms the place.
3. The agent receives a welcome mail with how to sign in (an emailed one-time code).
4. If every place is used, the add is refused. The owner uses **Request more agents**; you raise the limit (step 5.5).
5. **Members and agents** shows the "N of M" places per application and the member list.
6. If an add fails midway, the reservation and any login created in that call are cleaned up, so no half-created agent is left.

## 9. The agent works

The agent signs in and sees only the screens their role allows, for the applications the organization is subscribed to. The menu
and the header show only what they may open.

## 10. Operate: earnings and payouts

- Owners and agents see **My earnings** (statements and entries, with net, GST and gross) and **My payouts** (request a payout).
- Platform staff approve or reject requests in **Franchise · Payouts & ledger → Payout approvals**; the **Franchise ledger** shows
  entries and statements.
- Approving only records the decision. **No money moves yet** (see below).

## 11. Checklist to confirm it works

- [ ] The application exists and the organization is subscribed to it.
- [ ] A plan or explicit terms exist for the franchise's application.
- [ ] The franchise shows the right owner, applications, places and fee.
- [ ] The owner received the welcome mail, signed in, and sees My franchises with "0 of N" places.
- [ ] The owner added an agent; the places show "1 of N"; the agent signed in and sees only their screens.
- [ ] Platform staff can open the franchise rule screens and payout approvals (privileges granted).
- [ ] A user from another organization cannot see this franchise's members, ledger or payouts.

## Troubleshooting

| Symptom | Likely cause and fix |
|---|---|
| Owner or agent cannot sign in | The franchise service is down (franchise roles fail closed), or the user has no application access (step 6) |
| A screen is missing from the menu | The privilege was not granted (step 7), or the organization is not subscribed to that application (step 2) |
| "No places left" when adding an agent | Raise the application's agent places on the franchise (step 5.5) |
| "Email already used" | The email belongs to an account in another organization; use a different email |
| Posting a payment fails with "No commission plan" | Add a commission plan for that vertical (step 4) |
| Adding an application is refused | The application code would produce an administrator-style role code ending in `_ADMIN`; such codes are refused |
| An application is missing from the home page or sidebar | The organization is not subscribed, or the user cannot open any screen in it |

## What is not built yet

- No wallet debit, no scheduled daily job, no event consumers, no real payout through the gateway; approvals only record the
  decision. `franchise.payout.disbursement-enabled` stays `false`.
- Commission is calculated and recorded in shadow mode only.
- Per-agent commission override is not available; give a franchise its own plan instead.
- The Train area is hidden for now, and application setup checklists were removed.
- Business decisions still open (reward option, unearned cashback, territory exclusivity, referral percentage, tax treatment) run
  on safe defaults you can change as settings; tax handling needs your accountant's confirmation before real money moves.
