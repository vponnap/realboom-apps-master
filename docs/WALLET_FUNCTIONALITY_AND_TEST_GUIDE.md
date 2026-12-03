# RealBoom Wallet: functionality, configuration, approvals and test guide

One document for three readers:

- **Operations and finance teams**: what each screen is for, the daily and month-end routines, how approvals work, what to do when something looks wrong (sections 1-6 and 11).
- **Administrators**: how to set the wallet up, which settings exist, who must be given which access (sections 7-9).
- **Automation and QA engineers**: every rule written as a testable statement, with ready-made test cases, test data and the shape of every call (sections 10-14).

If you only have five minutes, read section 1 and section 2.

Related documents: `docs/WALLET_LEDGER_SERVICE_DESIGN.md` (accounting design), `docs/WALLET_API_CONTRACT.md` (API contract), `docs/WALLET_USER_JOURNEYS.md` (journey redesign and rollout).

---

## 1. What the wallet is, in plain words

The wallet is the platform's **book of credits**. A credit is an amount a person can spend inside an application (Matrimony, BestRide, Food, ...). Every credit that exists was put there by someone and every credit that is spent goes somewhere. Nothing is ever edited or deleted: each movement is a new line in a **journal**, and every journal has equal debits and credits (double-entry). That is why the numbers can always be explained and checked.

Who is involved:

| Who | What they do in the wallet |
|---|---|
| **Customer** | Holds credits, spends them in an app. Sees their own balance and history. |
| **Agent / staff member** | Takes money from customers (cash or from their own float) and loads credits to the customer's wallet. Hands collected cash over to the organization. |
| **Department head / manager** | Receives credits and shares them with their own team. |
| **Administrator (finance / operations)** | Grants credits, tops up agents, corrects mistakes, confirms cash, closes the month, handles disputes, watches alerts. |
| **Second administrator (approver)** | Approves large manual money movements and resolves disputes raised by someone else. |
| **Application back ends** | Spend, hold, refund and grant credits by calling the wallet's internal API. |

Everything is **per organization** (tenant). One organization never sees another's wallets, journals, alerts, disputes, treasury or closed periods.

### 1.1 The ten rules that never change

1. **Money is an exact decimal with two places** ("1500.00"). It is never a floating-point number anywhere (database `NUMERIC(18,2)`, text in the API and in the screens).
2. **Every posting balances**: total debits equal total credits.
3. **Nothing is edited or deleted.** A mistake is corrected by a new posting (a reversal or an adjustment).
4. **A posting happens once.** Every money-moving call carries an `Idempotency-Key`; repeating it returns the original result and never posts twice.
5. **No balance goes below zero** (except an agent's float up to their credit limit).
6. **Large manual money movements need a second person** when an approval threshold is set.
7. **A frozen account cannot receive new business** (spending, loading) but corrections and completions still post.
8. **A closed period is frozen**: postings in it can no longer be reversed.
9. **Who did what is always recorded** (who, when, why, which request).
10. **Access follows privileges**, not role names. The screen hides what you cannot do and the gateway refuses it anyway.

---

## 2. The screens and what each is for (operations view)

The wallet lives inside the main web application under **Wallet** in the left menu. Every screen has a **"How this screen works"** panel at the top: what the screen is for, the usual steps and one tip. People can close it and it stays closed.

### 2.1 Agent area ("Agent wallet")

| Screen | Use it to |
|---|---|
| **My wallet** | See your float, credit limit, available amount, earnings. |
| **Load credits** | Find a customer by phone or email and add credits after taking their money (cash, or from your float). |
| **Hand over cash** | See the cash you hold, ask to hand an amount over to the organization, withdraw a waiting request. |
| **My customers** | See customers linked to you. |
| **Share with my team** | Give some of your own credits to the people who report to you (managers and department heads). |
| **Team money movement** | See where the credits you shared went. |
| **Earnings** | See your commission. |

### 2.2 Administration area ("Wallet administration")

| Screen | Use it to | Daily / occasional |
|---|---|---|
| **Overview** | See what the platform owes in total and per app, and the last ledger check. | Daily |
| **Journals** | Search every posting by app, person, agent, type, status, dates. Open one to see its entries, lots and a one-line plain-English sentence. | Daily |
| **System accounts** | See platform accounts, and cash held by staff; receive cash directly or confirm waiting hand-over requests. | Daily |
| **Commission rules** | Define what an agent earns when a customer activates or spends. | Occasional |
| **Agent links** | See and move which agent looks after which customer. | Occasional |
| **Apps** | Give an application a wallet configuration (can it issue credits? can it consume them?). | Setup |
| **Reports** | Per-app summary and inter-app settlement. | Month end |
| **Period close** | Close the books up to a finished day. | Month end |
| **Disputes** | Raise a question about a posting or a balance; resolve it (reject, reverse, write off). | As needed |
| **Treasury** | Set and watch how many credits the organization may still issue per app. | Setup / monthly |
| **Alerts** | See low agent float, large postings, failed ledger checks, undelivered events; choose who is emailed. | Daily |
| **Fund department heads** | Add credits to several department heads in one confirmation. | Occasional |
| **Team money movement** | See how a person's shared credits flowed through their team. | Occasional |
| **Reconciliation** | See the nightly ledger check results and any mismatch. | Daily |

People are shown **by name**, not by internal id, wherever the directory can resolve them (the id is shown if it cannot).

Amounts are shown with the currency symbol and Indian digit grouping, always two decimals (for example `₹12,34,567.50`). The currency, symbol and grouping live in one constant file (section 7.8).

There is a **theme picker** (palette icon) in the header, next to the language switcher.

### 2.3 Where to find a person's wallet

The "User wallets" and "Agents" shortcuts were removed from the menu to keep it short. Open a person's wallet from **Journals** (click a person), from **Fund department heads**, from the **Disputes** list, or from the user list in Access management. The pages still exist at `/wallet/admin/users/{userId}` and `/wallet/admin/agents/{userId}`.

---

## 3. How money moves: the accounting model (for QA and finance)

### 3.1 Accounts

| Account type | Owner | Normal side | Meaning |
|---|---|---|---|
| `CUSTOMER_WALLET` | customer | credit | Credits a customer can spend. A liability of the platform. |
| `CUSTOMER_HELD` | customer | credit | Credits reserved by a hold (booking in progress). |
| `AGENT_FLOAT` | agent | credit | Credits an agent may use to load customers. |
| `AGENT_EARNINGS` | agent | credit | Commission earned. |
| `COLLECTOR_CASH` | staff | debit | Cash a staff member collected and not yet handed over (an asset). |
| `SYS_ISSUANCE` | system, per app | debit | Where newly issued credits come from. |
| `SYS_PURCHASE_CLEARING` | system, per app | debit | Clearing for purchases. |
| `SYS_APP_REVENUE` | system, per app | credit | Revenue of an app. |
| `SYS_COMMISSION_EXPENSE` | system, per app | debit | Commission paid. |
| `SYS_EXPIRED` | system, per app | credit | Credits that expired. |
| `SYS_ADJUSTMENT` | system | debit | Counter-account of administrator adjustments. |
| `SYS_CASH_RECEIVED` | system, per app | debit | Cash the organization confirmed it received. |
| `SYS_WRITE_OFF` | system, per app | debit | Cash accepted as lost (an expense). |

### 3.2 Posting types (journals)

| Type | Plain meaning | Reversible |
|---|---|---|
| `AGENT_LOAD` | An agent loaded credits to a customer (from float or from cash taken). | yes |
| `ADMIN_GRANT` | An administrator gave credits to a customer or head. | yes |
| `PURCHASE` | A customer bought credits (off in v1). | yes |
| `CONSUME` | A customer spent credits in an app. | yes (commission reversed too) |
| `HOLD`, `HOLD_CAPTURE`, `HOLD_RELEASE` | Reserve, charge or free credits for a booking. | capture/release no |
| `REFUND` | Return credits after a spend. | no |
| `AGENT_FLOAT_TOPUP` | An administrator gave an agent float. | yes |
| `AGENT_COMMISSION` | Commission credited to an agent. | yes |
| `ADJUSTMENT` | An administrator corrected a wallet, float or earnings account. | yes |
| `REVERSAL` | Undoes a reversible posting exactly. | no |
| `OFFLINE_COLLECTION` | A staff member collected a fee in cash. | yes |
| `OFFLINE_SETTLEMENT` | The organization confirmed it received collected cash. | yes |
| `MEMBER_TRANSFER` | A manager shared credits with their team. | yes |
| `WRITE_OFF` | Cash a staff member held was accepted as lost. | **no (final)** |

Typical entries (debit / credit):

- Agent load from float: debit `AGENT_FLOAT`, credit `CUSTOMER_WALLET` (and a new credit lot).
- Agent load from cash taken: debit `COLLECTOR_CASH`, credit `CUSTOMER_WALLET`.
- Cash settlement: debit `SYS_CASH_RECEIVED`, credit `COLLECTOR_CASH`.
- Write-off: debit `SYS_WRITE_OFF`, credit `COLLECTOR_CASH`.
- Adjustment up: debit `SYS_ADJUSTMENT`, credit the target account. Adjustment down: the opposite.

### 3.3 Lots, holds and the idempotency key

- Customer credits are kept in **lots** (source app, source agent, remaining amount). Spending consumes lots; refunds and reversals restore them. This is what makes inter-app settlement and agent attribution exact.
- A **hold** reserves credits; it is later **captured** (charged) or **released**. Expired holds are released automatically every minute.
- **Idempotency**: the same `Idempotency-Key` with the same body returns the first result; with a different body it fails with `IDEMPOTENCY_CONFLICT`. Keys are 1 to 100 characters.

### 3.4 The invariants the nightly check proves

1. Every account's stored balance equals the signed sum of its entries.
2. Every journal has equal debits and credits and at least two entries.
3. All debits in the ledger equal all credits.
4. Every customer's lot remainders add up to their wallet balance.
5. Every customer's `HELD` allocations add up to their held balance.

A failed check never changes anything: it records the mismatches, raises an alert and blocks period close until resolved.

---

## 4. Functional areas, rules and ready-to-run test cases

Notation: **ID** (use as the automation test name), **Pre** (preconditions), **Steps**, **Expect**. `Admin` = a user with the privileges of that area. `Admin2` = a different administrator. All amounts are strings with two decimals in responses.

### 4.1 Wallet apps (configuration of what an app may do)

Rules: an app must exist in the identity service (UAM) to get a wallet configuration. An app can be allowed to **issue** credits, to **consume** credits, both, or neither (disabled). Granting, loading and allocating a treasury budget need an app that may issue; consuming needs one that may consume.

| ID | Pre | Steps | Expect |
|---|---|---|---|
| WAL-APP-001 | UAM has app `FOOD`, wallet has no config for it | `GET /admin/apps/available` | `FOOD` is listed |
| WAL-APP-002 | as above | `POST /admin/apps` `{appCode:"FOOD", displayName:"Food", enabled:true, canIssue:true, canConsume:true}` | 200; `GET /admin/apps` lists it; `FOOD` no longer in available |
| WAL-APP-003 | app config exists | `PUT /admin/apps/FOOD` with `canIssue:false` | next grant in `FOOD` fails `APP_NOT_ENABLED` (409) |
| WAL-APP-004 | an app code unknown to UAM | `POST /admin/apps` | 400 `VALIDATION_ERROR` |

### 4.2 Loading credits through an agent

Rules: the customer must exist and be reachable (UAM). The agent must have access to the app. From float: agent float plus credit limit must cover it. From cash taken: no float is needed; the cash is tracked as the agent's `COLLECTOR_CASH` until handed over. There are a per-load maximum and a per-agent daily maximum (section 7.2). The first load links the customer to the agent.

| ID | Pre | Steps | Expect |
|---|---|---|---|
| WAL-LOAD-001 | agent float 1000, customer exists | `POST /agent/loads` `{customerUserId, amount:"200", appCode:"MATRIMONY"}` + new key | 200 journal `AGENT_LOAD`; float 800; customer wallet 200; customer linked to agent |
| WAL-LOAD-002 | same | repeat with the **same** key and body | 200, same `journalId`, balances unchanged |
| WAL-LOAD-003 | same | same key, different amount | 409 `IDEMPOTENCY_CONFLICT` |
| WAL-LOAD-004 | float 50, no credit limit | load 100 | 409 `INSUFFICIENT_BALANCE`; nothing posted |
| WAL-LOAD-005 | amount above per-load max | load | 409 `LIMIT_EXCEEDED` |
| WAL-LOAD-006 | agent loaded up to the daily max | load more | 409 `LIMIT_EXCEEDED` |
| WAL-LOAD-007 | customer unknown | load | 404 `CUSTOMER_NOT_FOUND` |
| WAL-LOAD-008 | agent has no access to the app | load | 403 `APP_NOT_GRANTED` |
| WAL-LOAD-009 | customer account frozen | load | 409 `ACCOUNT_FROZEN` |
| WAL-LOAD-010 | no `Idempotency-Key` header | load | 400 `IDEMPOTENCY_KEY_REQUIRED` |
| WAL-LOAD-011 | `fundingSource:"CASH_FROM_CUSTOMER"`, agent float 0 | load 200 | 200; agent `cashInHand` 200; customer 200 |
| WAL-LOAD-012 | amount `"12.345"` or `"-5"` or `"abc"` | load | 400 `VALIDATION_ERROR` |

### 4.3 Administrator grants, float top-ups, adjustments and reversals

Rules: a **grant** gives credits to a customer or department head (needs an app that may issue). A **float top-up** gives an agent float. An **adjustment** corrects a customer wallet, agent float or agent earnings account (direction `CREDIT` or `DEBIT`). A **reversal** undoes a reversible posting exactly and can be done once. A reason is required on all of them. When an approval threshold is set, amounts at or above it need approval (section 4.8). When a treasury budget exists for the app, a grant spends from it (section 4.9).

| ID | Pre | Steps | Expect |
|---|---|---|---|
| WAL-ADM-001 | customer exists | `POST /admin/grants` `{userId, amount:"30", appCode, reason}` | 200 `ADMIN_GRANT`; wallet 30; reason stored |
| WAL-ADM-002 | no reason | grant | 400 |
| WAL-ADM-003 | grant 30 done | `POST /admin/journals/{id}/reverse` `{reason}` | 200 `REVERSAL`; wallet 0; original `REVERSED` |
| WAL-ADM-004 | already reversed | reverse again with a new key | 409/400 (already reversed) |
| WAL-ADM-005 | customer spent the credits | reverse the grant | refused: the balance cannot go below zero |
| WAL-ADM-006 | customer wallet 100 | `POST /admin/adjustments` `{accountId, direction:"DEBIT", amount:"40", appCode, reason}` | 200 `ADJUSTMENT`; wallet 60 |
| WAL-ADM-007 | target is a system account | adjustment | 400 (only wallets, float, earnings can be adjusted) |
| WAL-ADM-008 | agent exists | `POST /admin/agents/{id}/float-topups` | 200 `AGENT_FLOAT_TOPUP`; float increases |
| WAL-ADM-009 | agent exists | `PUT /admin/agents/{id}/credit-limit` | 200; available = float + limit |
| WAL-ADM-010 | account active | `PUT /admin/accounts/{id}/status` `{status:"FROZEN"}` | next load/consume on it fails `ACCOUNT_FROZEN`; reversal and adjustments still post |
| WAL-ADM-011 | user without the privilege | any of the above | 403 from the gateway |

### 4.4 Cash collected by staff and handed over

Rules: a staff member who takes cash from a customer holds that cash as `COLLECTOR_CASH`. They **ask to hand over** an amount (never more than they hold, less what is already waiting). An administrator **confirms** (posts `OFFLINE_SETTLEMENT` in the app they choose) or **rejects** (with a reason). The staff member can **withdraw** a waiting request. An administrator can also receive cash directly from the System accounts screen.

| ID | Pre | Steps | Expect |
|---|---|---|---|
| WAL-CASH-001 | agent holds 800 cash | `POST /agent/cash-handovers` `{amount:"500", note}` + key | 200 `PENDING`; `available` 300 |
| WAL-CASH-002 | request pending | repeat same key | same request id |
| WAL-CASH-003 | available 300 | ask for 400 | 400 `VALIDATION_ERROR` |
| WAL-CASH-004 | pending request | `POST /admin/cash-handovers/{id}/confirm` `{appCode, note}` | 200 `CONFIRMED`; journal id present; `cashInHand` 300 |
| WAL-CASH-005 | confirmed | confirm or reject again | 400 (already decided) |
| WAL-CASH-006 | pending request | `POST /admin/cash-handovers/{id}/reject` `{note}` | `REJECTED`; cash in hand unchanged |
| WAL-CASH-007 | pending request | agent `POST /agent/cash-handovers/{id}/cancel` | `CANCELLED`; `available` restored |
| WAL-CASH-008 | pending | confirm with no `appCode` | 400 |

### 4.5 Sharing credits with a team (managers and department heads)

Rules: a manager shares credits **from their own wallet** only with people who report to them (direct reports). Each person gets their own entry; the total cannot exceed what the manager holds. The movement can be viewed as a tree.

| ID | Pre | Steps | Expect |
|---|---|---|---|
| WAL-TEAM-001 | manager wallet 100, two direct reports | `POST /me/team/distributions` equal split 40 + 10 | 200 `MEMBER_TRANSFER`; manager 50; recipients 40 and 10 |
| WAL-TEAM-002 | recipient is not a direct report | distribute | 403/400 (only direct reports) |
| WAL-TEAM-003 | total above wallet | distribute | 409 `INSUFFICIENT_BALANCE` |
| WAL-TEAM-004 | distribution done | `GET /me/team/movement` | tree shows who received what |
| WAL-TEAM-005 | admin | `GET /admin/users/{id}/team-movement` | same for any user |

### 4.6 Fund department heads (administrator)

Rules: the screen lists the organization's departments that have a head with a user account. The administrator ticks heads, enters an amount per head (or one amount for all), chooses the app and a reason, and confirms once. Each head gets their own grant with their own idempotency key, so a retry never pays anyone twice. Amounts at or above the approval threshold ask for approval instead (section 4.8). A treasury budget, if set, limits the total.

| ID | Pre | Steps | Expect |
|---|---|---|---|
| WAL-FUND-001 | two departments with heads | `GET /admin/department-heads` | both listed with head name and unit |
| WAL-FUND-002 | as above | fund both 100 | two `ADMIN_GRANT` journals; each head's wallet 100 |
| WAL-FUND-003 | one grant fails | fund | that row shows the error; the others succeed; retry pays only the failed one |

### 4.7 Commission rules

Rules: a rule says what an agent earns for a trigger (customer activation, or a percentage of a spend) in an app, with an optional cap per event, effective dates and an active flag. The most specific active rule applies. A reversed spend reverses its commission.

| ID | Pre | Steps | Expect |
|---|---|---|---|
| WAL-COM-001 | no rule | `POST /admin/commission-rules` percent 5 on `CONSUME` | 200; listed |
| WAL-COM-002 | rule active, agent-linked customer | customer spends 100 | agent earns 5 (`AGENT_COMMISSION`) |
| WAL-COM-003 | spend reversed | reverse the spend | the commission is reversed too |
| WAL-COM-004 | rule set inactive | spend | no commission |

### 4.8 Approvals (maker-checker) for large manual movements

**Why**: a single person should not be able to move a large amount alone.

**How it works** (it uses the platform's Workflow service, the same **Change Requests** inbox other services use):

1. An administrator submits a grant, float top-up or adjustment whose amount is **at or above the approval threshold**. If they try it directly, the service answers `APPROVAL_REQUIRED` (409) and the screen offers "Send for approval".
2. The wallet signs the request (HMAC-SHA-256) and creates a **change request** in Workflow (flow `wallet-approval`, subject type `WALLET_MONEY_MOVEMENT`). Nothing is posted yet.
3. A different person holding the **`WALLET_APPROVER`** role sees it under **Change Requests**. The maker cannot approve their own request, whatever roles they hold.
4. On **approval**, Workflow calls the wallet's internal endpoint. The wallet checks the signature, then posts exactly what was asked, once, keyed `cr-<changeRequestId>`, and stamps the reason with who approved and who asked. On **rejection**, nothing is posted.
5. A forged or altered request fails the signature check and is refused (409) with nothing posted.

| ID | Pre | Steps | Expect |
|---|---|---|---|
| WAL-APR-001 | threshold 1000 | grant 1000 directly | 409 `APPROVAL_REQUIRED` |
| WAL-APR-002 | threshold 1000 | grant 999.99 directly | 200 posted |
| WAL-APR-003 | threshold 1000 | `POST /admin/approvals/grants` amount 5000 | 200 `{changeRequestId, status:"PENDING"}`; no journal; request visible in Change Requests |
| WAL-APR-004 | pending | the same admin tries to approve | refused (maker cannot approve) |
| WAL-APR-005 | pending | `WALLET_APPROVER` approves | one `ADMIN_GRANT` posted; reason contains approver and maker; request `APPLIED` |
| WAL-APR-006 | pending | approver rejects | no journal; request `REJECTED` |
| WAL-APR-007 | approved and applied | callback delivered a second time | no second posting (same key) |
| WAL-APR-008 | threshold 0 | grant any amount | direct, no approval |
| WAL-APR-009 | approval needs an amount below the threshold | `POST /admin/approvals/grants` 10 | 400 ("does not need approval") |
| WAL-APR-010 | forged callback body | `POST /internal/change-requests/apply` | 409; nothing posted |
| WAL-APR-011 | altered amount in stored request | apply | 409 (signature) |
| WAL-APR-012 | Workflow down | submit | 503 `DOWNSTREAM_UNAVAILABLE`; nothing sent |
| WAL-APR-013 | `callback-base-url` not set | submit | 503 with a clear message |

### 4.9 Treasury (organization issuing budget per app)

Rules: **opt-in per app**. An app with no budget is not limited. Once an administrator with the allocation privilege adds a budget for an app, every administrator **grant** (including department funding) spends from it, in the same transaction as the grant; a grant that would overdraw it is refused with `TREASURY_EXHAUSTED` (409) and takes nothing. The budget can be increased or decreased (never below zero). Each change and each spend is a recorded movement. Reversing a grant does **not** return credits to the budget (add them back by allocation). Treasury limits grants only, not float top-ups, adjustments or agent loads.

| ID | Pre | Steps | Expect |
|---|---|---|---|
| WAL-TRE-001 | no budget for `FOOD` | grant 999999 in `FOOD` | posted (not limited) |
| WAL-TRE-002 | none | `POST /admin/treasury/allocations` `{appCode, amount:"100", direction:"ADD"}` + key | budget 100 |
| WAL-TRE-003 | budget 100 | grant 60 | posted; budget 40; movement `ISSUE` 60 |
| WAL-TRE-004 | budget 40 | grant 50 | 409 `TREASURY_EXHAUSTED`; budget still 40; no journal |
| WAL-TRE-005 | budget 40 | `REMOVE` 80 | 400; budget unchanged |
| WAL-TRE-006 | allocation done | repeat same key | counted once |
| WAL-TRE-007 | grant fails for another reason | grant | budget unchanged (rolled back) |
| WAL-TRE-008 | organization B | read treasury of A | empty / not visible |

### 4.10 Period close

Rules: the administrator closes the books **up to and including a finished day** (UTC). Days are closed **in order**; a day already closed, an earlier day, or a day that is not over is refused. Closing is refused while the latest ledger check is **failing**. A summary (count and total per app and posting type since the previous close) is stored with the close. After a close, **postings in the closed period can no longer be reversed** (`PERIOD_CLOSED`, 409); fix mistakes with a new adjustment. Closing moves no money.

| ID | Pre | Steps | Expect |
|---|---|---|---|
| WAL-PER-001 | a grant posted on day D, now D+1 | `POST /admin/period-closes` `{periodEnd:"D", note}` | 200; summary lists `ADMIN_GRANT` count and total |
| WAL-PER-002 | D closed | close D again, or an earlier day | 400 |
| WAL-PER-003 | today | close today | 400 (not over) |
| WAL-PER-004 | D closed | reverse the grant from D | 409 `PERIOD_CLOSED` |
| WAL-PER-005 | D closed | reverse a posting made after D | allowed |
| WAL-PER-006 | latest ledger check failed | close | 400 with a message pointing to Reconciliation |
| WAL-PER-007 | date `31-01-2026` | close | 400 (format `yyyy-MM-dd`) |
| WAL-PER-008 | organization B | list closes of A | empty |

### 4.11 Disputes and write-offs

Rules: a dispute is a question about a **posting**, a **person**, or both. One administrator raises it (with a reason and an optional amount; same idempotency key = same dispute). A **different** administrator resolves it with a required note:

- **Reject**: no money moves (the raiser may reject their own).
- **Reverse**: reverses the disputed posting (needs a posting; refused in a closed period).
- **Write off**: removes cash a staff member held from their books as a loss (needs the person, an app and an amount; never more than they hold; **final**, cannot be reversed).

The person who raised a dispute cannot reverse or write off for it (`FOUR_EYES_REQUIRED`, 409). Two people cannot both resolve the same dispute; if the posting is refused the dispute stays open.

| ID | Pre | Steps | Expect |
|---|---|---|---|
| WAL-DIS-001 | a grant journal | `POST /admin/disputes` `{journalId, reason}` + key | 200 `OPEN`; subject defaults to the posting's person |
| WAL-DIS-002 | none | raise with neither posting nor person | 400 |
| WAL-DIS-003 | same key again | raise | same dispute |
| WAL-DIS-004 | raised by Admin | Admin resolves `REVERSED` | 409 `FOUR_EYES_REQUIRED` |
| WAL-DIS-005 | raised by Admin | Admin2 resolves `REVERSED` | 200 `RESOLVED`; reversal journal id set |
| WAL-DIS-006 | agent holds 200 cash | Admin2 `WRITTEN_OFF` 120 | 200; agent cash 80; `WRITE_OFF` journal |
| WAL-DIS-007 | agent holds 200 cash | `WRITTEN_OFF` 500 | 409 `INSUFFICIENT_BALANCE`; dispute stays `OPEN` |
| WAL-DIS-008 | resolved | resolve again | 400 |
| WAL-DIS-009 | any | try to reverse a `WRITE_OFF` journal | refused (not reversible) |
| WAL-DIS-010 | posting in a closed period | resolve `REVERSED` | 409 `PERIOD_CLOSED`; dispute stays `OPEN` |
| WAL-DIS-011 | organization B | read disputes of A | empty |

### 4.12 Alerts (through the notification service)

Rules: each organization chooses (screen **Alerts**, settings section): switch on or off, the **low-float limit** (an active agent float below it), the **large-posting limit** (a single posting at or above it), and up to **10 email recipients**. A scan runs every 5 minutes. Four kinds exist: `LOW_FLOAT`, `LARGE_TRANSFER`, `RECONCILIATION_MISMATCH`, `EVENTS_UNDELIVERED`. Each situation is raised **once** (low float once per account per day; large posting once per posting; a failed check once per run). New alerts are emailed through **Rider_NMS** (event `WALLET_ALERT`); if NMS is unavailable the alert stays on the screen and the email is retried at the next scan. Acknowledging only marks an alert as seen. Turning alerts on starts checking postings from that moment, not from the past.

| ID | Pre | Steps | Expect |
|---|---|---|---|
| WAL-ALR-001 | settings on, low-float limit 100, recipient set | top up an agent with 50, run the scan | one `LOW_FLOAT` alert, `notified:true` |
| WAL-ALR-002 | as above | scan again | no new alert |
| WAL-ALR-003 | large limit 1000 | grant/top-up 5000, scan | one `LARGE_TRANSFER` alert |
| WAL-ALR-004 | NMS down | scan | alert exists with `notified:false`; next scan with NMS up sets it `true` |
| WAL-ALR-005 | an open alert | `PUT /admin/alerts/{id}/acknowledgement` | `ACKNOWLEDGED`; `open` count decreases |
| WAL-ALR-006 | alerts off | scan | nothing raised |
| WAL-ALR-007 | recipient `not-an-email` | `PUT /admin/alerts/settings` | 400 |
| WAL-ALR-008 | organization B | list alerts of A | empty |
| WAL-ALR-009 | latest ledger check failed | scan | one `RECONCILIATION_MISMATCH` |

### 4.13 Reconciliation (nightly ledger check)

Runs at 02:30 UTC. Checks the five invariants in section 3.4, stores the run and every mismatch, **never corrects anything**.

| ID | Pre | Steps | Expect |
|---|---|---|---|
| WAL-REC-001 | clean ledger | `GET /admin/reconciliation/runs` | latest run `PASSED`, `mismatchCount` 0 |
| WAL-REC-002 | an account balance altered by hand in a test database | run the check | `FAILED`, mismatch lists the account; alert raised |

### 4.14 People names on screens

`GET /admin/people/names?ids=a,b` returns `{id: displayName}` for the ids it knows (max 100). If the directory is unavailable it returns an empty map and the screens show ids. Display only; nothing depends on it.

| ID | Steps | Expect |
|---|---|---|
| WAL-NAM-001 | ask for a known and an unknown id | only the known one returned |
| WAL-NAM-002 | directory down | 200 with `{}` |

### 4.15 Application back-end API (internal)

Called by application services with a **service token**, never by browsers, and never exposed through the public gateway. Paths under `/api/v1/wallet/internal`: `GET /users/{id}/balance`, `POST /consume`, `/holds`, `/holds/{id}/capture`, `/holds/{id}/release`, `/refunds`, `/grants`, `/offline-collections`, `/offline-collections/settlements`, `/purchases` (off in v1), `/agent-links`, `/agent-activations`, and `/change-requests/apply` (approval callback).

| ID | Pre | Steps | Expect |
|---|---|---|---|
| WAL-INT-001 | wallet 100 | `POST /internal/consume` 30 | wallet 70; `CONSUME` |
| WAL-INT-002 | wallet 20 | consume 30 | 409 `INSUFFICIENT_BALANCE` |
| WAL-INT-003 | wallet 100 | hold 40 then capture 40 | wallet 60; `HOLD`, `HOLD_CAPTURE` |
| WAL-INT-004 | hold open | release | wallet 100 again |
| WAL-INT-005 | hold expired | job runs | released automatically |
| WAL-INT-006 | consumed 30 | `POST /internal/refunds` 10 | wallet +10; partial refund allowed up to what was spent |
| WAL-INT-007 | no service token | any internal call | 401/403 |
| WAL-INT-008 | `purchase-enabled=false` | `POST /internal/purchases` | 409 `PURCHASE_DISABLED` |

### 4.16 Multi-organization separation (run these against every area)

| ID | Steps | Expect |
|---|---|---|
| WAL-TEN-001 | Admin of org A lists journals, alerts, disputes, treasury, closes of org B (by token only) | never returns B's data |
| WAL-TEN-002 | Admin of A opens a journal id belonging to B | 404 |
| WAL-TEN-003 | A request body names a tenant | ignored; the token's organization is used |

---

## 5. Roles and privileges (who needs what)

Access is decided only by **privileges** (never by role names). New privileges are granted to nobody but SUPER_ADMIN until an administrator grants them to a role in **Access management → Roles**. The role form shows plain-language **View** and **Manage** choices per area; the technical codes are behind the "Advanced" switch.

### 5.1 Suggested roles

| Role (suggested name) | Gets |
|---|---|
| **Wallet viewer / auditor** | All `*_LIST` and `*_READ` privileges of the wallet (View). |
| **Wallet operator** | Viewer, plus loads, grants, float top-ups, adjustments, reversals, cash confirm/reject, disputes (raise), alerts acknowledge. |
| **Wallet approver** (`WALLET_APPROVER` in Workflow) | Review Change Requests of flow `wallet-approval`; dispute resolution. Must be a different person from the operator. |
| **Treasury controller** | `WALLET_ADMIN_TREASURY_LIST`, `WALLET_ADMIN_TREASURY_ALLOCATION_CREATE`, period close. |
| **Agent** | `WALLET_AGENT_*` and `WALLET_SELF_*`. |
| **Manager / department head** | `WALLET_SELF_*` including team distribution and movement. |

### 5.2 Privilege catalogue (the exact names; `privilege.json`, id 850 to 912)

Operation: **L** = list, **R** = read (View in the role builder); **C** = create, **U** = update (Manage).

| Id | Op | Path (after `/api/v1/wallet`) | Name |
|---|---|---|---|
| 850 | R | /me | WALLET_SELF_READ |
| 851 | L | /me/transactions | WALLET_SELF_TRANSACTION_LIST |
| 852 | R | /me/transactions/{journalId} | WALLET_SELF_TRANSACTION_READ |
| 853 | R | /agent/me | WALLET_AGENT_SELF_READ |
| 854 | L | /agent/me/transactions | WALLET_AGENT_TRANSACTION_LIST |
| 855 | C | /agent/loads | WALLET_AGENT_LOAD_CREATE |
| 856 | L | /agent/me/customers | WALLET_AGENT_CUSTOMER_LIST |
| 857 | L | /agent/me/earnings | WALLET_AGENT_EARNINGS_LIST |
| 858 | R | /agent/customers/lookup | WALLET_AGENT_CUSTOMER_LOOKUP |
| 859 | R | /admin/overview | WALLET_ADMIN_OVERVIEW_READ |
| 860 | L | /admin/accounts | WALLET_ADMIN_ACCOUNT_LIST |
| 861 | L | /admin/accounts/{accountId}/entries | WALLET_ADMIN_ACCOUNT_ENTRY_LIST |
| 862 | R | /admin/users/{userId}/wallet | WALLET_ADMIN_USER_WALLET_READ |
| 863 | L | /admin/journals | WALLET_ADMIN_JOURNAL_LIST |
| 864 | R | /admin/journals/{journalId} | WALLET_ADMIN_JOURNAL_READ |
| 865 | C | /admin/grants | WALLET_ADMIN_GRANT_CREATE |
| 866 | C | /admin/agents/{agentUserId}/float-topups | WALLET_ADMIN_AGENT_FLOAT_TOPUP |
| 867 | U | /admin/agents/{agentUserId}/credit-limit | WALLET_ADMIN_AGENT_CREDIT_LIMIT_UPDATE |
| 868 | C | /admin/adjustments | WALLET_ADMIN_ADJUSTMENT_CREATE |
| 869 | C | /admin/journals/{journalId}/reverse | WALLET_ADMIN_JOURNAL_REVERSE |
| 870 | U | /admin/accounts/{accountId}/status | WALLET_ADMIN_ACCOUNT_STATUS_UPDATE |
| 871 | L | /admin/commission-rules | WALLET_ADMIN_COMMISSION_RULE_LIST |
| 872 | C | /admin/commission-rules | WALLET_ADMIN_COMMISSION_RULE_CREATE |
| 873 | U | /admin/commission-rules/{ruleId} | WALLET_ADMIN_COMMISSION_RULE_UPDATE |
| 874 | L | /admin/apps | WALLET_ADMIN_APP_LIST |
| 875 | U | /admin/apps/{appCode} | WALLET_ADMIN_APP_UPDATE |
| 876 | L | /admin/agent-links | WALLET_ADMIN_AGENT_LINK_LIST |
| 877 | U | /admin/agent-links/{linkId} | WALLET_ADMIN_AGENT_LINK_UPDATE |
| 878 | R | /admin/reports/app-summary | WALLET_ADMIN_REPORT_APP_SUMMARY |
| 879 | R | /admin/reports/inter-app-settlement | WALLET_ADMIN_REPORT_SETTLEMENT |
| 880 | L | /admin/reconciliation/runs | WALLET_ADMIN_RECONCILIATION_LIST |
| 881 | L | /me/team | WALLET_SELF_TEAM_LIST |
| 882 | C | /me/team/distributions | WALLET_SELF_TEAM_DISTRIBUTE_CREATE |
| 883 | R | /me/team/movement | WALLET_SELF_TEAM_MOVEMENT_READ |
| 884 | R | /admin/users/{userId}/team-movement | WALLET_ADMIN_TEAM_MOVEMENT_READ |
| 887 | C | /admin/apps | WALLET_ADMIN_APP_CREATE |
| 888 | L | /admin/apps/available | WALLET_ADMIN_APP_AVAILABLE_LIST |
| 889 | L | /agent/apps | WALLET_AGENT_APP_LIST |
| 890 | L | /admin/department-heads | WALLET_ADMIN_DEPARTMENT_HEAD_LIST |
| 891 | C | /admin/cash-settlements | WALLET_ADMIN_CASH_SETTLEMENT_CREATE |
| 892 | L | /agent/cash-handovers | WALLET_AGENT_CASH_HANDOVER_LIST |
| 893 | C | /agent/cash-handovers | WALLET_AGENT_CASH_HANDOVER_CREATE |
| 894 | C | /agent/cash-handovers/{id}/cancel | WALLET_AGENT_CASH_HANDOVER_CANCEL |
| 895 | L | /admin/cash-handovers | WALLET_ADMIN_CASH_HANDOVER_LIST |
| 896 | C | /admin/cash-handovers/{id}/confirm | WALLET_ADMIN_CASH_HANDOVER_CONFIRM |
| 897 | C | /admin/cash-handovers/{id}/reject | WALLET_ADMIN_CASH_HANDOVER_REJECT |
| 898 | C | /admin/approvals/grants | WALLET_ADMIN_APPROVAL_GRANT_CREATE |
| 899 | C | /admin/approvals/float-topups/{agentUserId} | WALLET_ADMIN_APPROVAL_FLOAT_TOPUP_CREATE |
| 900 | C | /admin/approvals/adjustments | WALLET_ADMIN_APPROVAL_ADJUSTMENT_CREATE |
| 901 | L | /admin/people/names | WALLET_ADMIN_PERSON_NAME_LIST |
| 902 | L | /admin/alerts | WALLET_ADMIN_ALERT_LIST |
| 903 | U | /admin/alerts/{id}/acknowledgement | WALLET_ADMIN_ALERT_ACKNOWLEDGEMENT_UPDATE |
| 904 | R | /admin/alerts/settings | WALLET_ADMIN_ALERT_SETTINGS_READ |
| 905 | U | /admin/alerts/settings | WALLET_ADMIN_ALERT_SETTINGS_UPDATE |
| 906 | L | /admin/period-closes | WALLET_ADMIN_PERIOD_CLOSE_LIST |
| 907 | C | /admin/period-closes | WALLET_ADMIN_PERIOD_CLOSE_CREATE |
| 908 | L | /admin/disputes | WALLET_ADMIN_DISPUTE_LIST |
| 909 | C | /admin/disputes | WALLET_ADMIN_DISPUTE_CREATE |
| 910 | C | /admin/disputes/{id}/resolution | WALLET_ADMIN_DISPUTE_RESOLUTION_CREATE |
| 911 | L | /admin/treasury | WALLET_ADMIN_TREASURY_LIST |
| 912 | C | /admin/treasury/allocations | WALLET_ADMIN_TREASURY_ALLOCATION_CREATE |

Screen access uses permission keys that map to these privileges (a screen opens when you hold the privilege of its main list or read call), for example `view_wallet_alerts` to `WALLET_ADMIN_ALERT_LIST`, `view_wallet_treasury` to `WALLET_ADMIN_TREASURY_LIST`. Buttons and row actions are wrapped in `*rouHasPrivilege`, so a person who can view but not change sees no change actions.

**Test rule for every privilege**: with the privilege the call succeeds; without it the **gateway** answers 403 (the screen also hides it). The repository already proves this for all wallet endpoints in `WalletCatalogAndRouteTest`; extend it whenever a privilege is added.

---

## 6. Operations runbooks

### 6.1 Daily (10 minutes)

1. **Alerts**: open every OPEN alert. Check the account or posting behind it; fix it if needed; mark it seen.
2. **Reconciliation**: last run must be `PASSED`. A `FAILED` run is urgent (section 6.5).
3. **System accounts**: confirm waiting **cash hand-over** requests once the cash is physically received; reject with a reason otherwise.
4. **Overview**: totals per app look sensible against yesterday.
5. **Change Requests** (approvers): clear waiting wallet approvals.

### 6.2 Giving credits

- One person: **User wallet / Journals** flow, or **Fund department heads** for several heads at once.
- Check the amount against the approval threshold. At or above it the screen offers **Send for approval**; tell the approver which request to open.
- If a treasury budget exists and is too small, ask the treasury controller to add to it (never work around it).

### 6.3 Cash from staff

1. Staff member loads credits **from cash taken** (cash goes to their cash-in-hand).
2. Staff member opens **Hand over cash** and asks for an amount.
3. They physically hand the money to finance.
4. Finance opens **System accounts**, finds the request, picks the app, **Confirm**. Cash in hand goes down and the organization's cash received goes up.
5. A shortfall is a **dispute** (section 6.6), not an edit.

### 6.4 Month end

1. Reconciliation shows the latest check `PASSED`.
2. Review **Reports** (app summary, inter-app settlement) and **Journals** for the month.
3. Clear open alerts and open disputes that belong to the period.
4. **Period close**: pick the last day of the month, add a note ("September month end"), confirm.
5. Open the summary of the new close and file it with the month-end papers.

### 6.5 Reconciliation failed

1. Open **Reconciliation**, expand the run, read each mismatch (account, expected, actual).
2. Do **not** edit data. Find the cause with **Journals** (the account's entries).
3. Correct with a new **adjustment** (reason required, approval if large) or a **reversal**.
4. The next nightly check should pass; period close stays blocked until then.

### 6.6 A customer or agent disputes a number

1. **Disputes → Raise a dispute**: the posting id (copy from Journals) and/or the person, the amount in question and the reason.
2. A different administrator opens it and chooses: **Reject** (no money moves, note required), **Reverse** (undo the posting), or **Write off** (cash a staff member lost: app and amount).
3. Reversal in a closed period is refused; use an adjustment instead.
4. A write-off is final and counts as an expense.

### 6.7 Someone left or an agent is suspended

Freeze the account (**User wallet → account status**), ask for the cash hand-over of any cash in hand, move their customers with **Agent links**.

---

## 7. Configuration reference (administrators)

### 7.1 Where settings live

| Where | What | Who changes it |
|---|---|---|
| **Wallet service properties / environment variables** | Limits, URLs, secrets, job switches | Deployment team |
| **Config service** (`Rider_ConfigService`) | `wallet.approvalThreshold` (live, no restart) | Administrator through Change Requests (HIGH risk = second-person approval) |
| **Wallet screens** | Wallet apps, commission rules, treasury budgets, alert settings | Administrators with the privilege |
| **Workflow service** | Reviewer role and SLA of the approval flow (Workflow → Definitions) | Workflow administrator |
| **UAM** | Roles, privileges, organizations, department heads | Access administrators |
| **NMS** | Alert email template (`WALLET_ALERT`) | Notification administrator |

### 7.2 Wallet service properties

| Property (environment variable) | Default | Meaning |
|---|---|---|
| `server.port` (`WALLET_PORT`) | 9121 | HTTP port. |
| `spring.datasource.url / username / password` (`WALLET_DB_URL`, `WALLET_DB_USERNAME`, `WALLET_DB_PASSWORD`) | local PostgreSQL | Database `rider_wallet`. The schema is owned by Flyway (migrations V1 to V7). |
| `railcab.wallet.auth.jwt-secret` (`JWT_SECRET`) | required | Verifies user tokens; also signs approval requests. Never commit it. |
| `rider.internal.service-token` (`RIDER_INTERNAL_SERVICE_TOKEN`) | required | Shared secret for service-to-service calls (internal API, Config client). |
| `railcab.wallet.default-tenant` (`WALLET_DEFAULT_TENANT`) | `default` | Organization used when a token has none (and for internal callers). |
| `railcab.wallet.purchase-enabled` (`WALLET_PURCHASE_ENABLED`) | `false` | Whether buying credits is open. |
| `railcab.wallet.limits.max-per-load` (`WALLET_MAX_PER_LOAD`) | 100000.00 | Largest single agent load. |
| `railcab.wallet.limits.max-daily-load-per-agent` (`WALLET_MAX_DAILY_LOAD_PER_AGENT`) | 500000.00 | Most one agent may load per day. |
| `railcab.wallet.limits.max-per-consume` (`WALLET_MAX_PER_CONSUME`) | 100000.00 | Largest single spend. |
| `railcab.wallet.limits.approval-threshold` (`WALLET_APPROVAL_THRESHOLD`) | 0 (off) | At or above this, manual grants, float top-ups and adjustments need approval. Overridden live by Config `wallet.approvalThreshold` when live config is on. |
| `railcab.wallet.uam.base-url` (`UAM_BASE_URL`) | none | Where to reach UAM (customer lookup, names, team, applications). |
| `railcab.wallet.outbox.relay-enabled` (`WALLET_OUTBOX_RELAY_ENABLED`) | true | Sends wallet events to other services. |
| `railcab.wallet.jobs.enabled` (`WALLET_JOBS_ENABLED`) | true | Hold expiry, nightly reconciliation, alert scan. Tests switch it off. |
| `railcab.wallet.holds.expiry-interval-ms` | 60000 | How often expired holds are released. |
| `railcab.wallet.reconciliation.cron` | `0 30 2 * * *` (UTC) | Nightly ledger check. |
| `railcab.wallet.alerts.scan-interval-ms` | 300000 | Alert scan every 5 minutes. |
| `railcab.nms.base-url` | `http://localhost:9111` | Notification service. |
| `railcab.nms.internal-api-key` | none | Key the wallet presents to NMS. |
| `railcab.wallet.nms.timeout-ms` | 3000 | NMS call timeout. |
| `railcab.wallet.approval.callback-base-url` (`WALLET_APPROVAL_CALLBACK_BASE_URL`) | none | How Workflow reaches this wallet to post an approved movement. **Required for approvals.** The host must be in Workflow's `workflow.change-requests.callback-allowed-hosts`. |
| `railcab.wallet.approval.flow-key` | `wallet-approval` | The Workflow flow that reviews wallet requests. |
| `railcab.wallet.workflow.base-url` (`WALLET_WORKFLOW_BASE_URL`) | `http://localhost:9119` | Workflow service. |
| `railcab.wallet.workflow.timeout-ms` | 3000 | Workflow call timeout. |
| `railcab.wallet.config.live.enabled` (`WALLET_CONFIG_LIVE_ENABLED`) | false | Read tunables live from the Config service. |
| `railcab.wallet.config.url` (`CONFIG_SERVICE_URL`) | `http://localhost:9102` | Config service. |
| `railcab.wallet.config.poll-interval-seconds` | 30 | How often live values are refreshed. |

Every service that registers with Eureka also sets `eureka.instance.lease-renewal-interval-in-seconds=5`, `eureka.instance.lease-expiration-duration-in-seconds=15`, `eureka.client.registry-fetch-interval-seconds=5`, `server.shutdown=graceful` (platform rule).

### 7.3 Settings through the Config service (live, with approval)

The wallet reads these keys from the Config service when `railcab.wallet.config.live.enabled=true`; with it off it uses its own properties (behaviour is unchanged until switched on). If Config is unreachable it falls back to the property.

| Key | Type | Default | Risk | Meaning |
|---|---|---|---|---|
| `wallet.approvalThreshold` | DECIMAL 0 to 100000000 | 0 | **HIGH** | Manual grants, float top-ups and adjustments of this amount or more need a second administrator's approval. 0 switches approval off. |

Change it in the Config service screen (**Settings → wallet.approvalThreshold**). Because it is HIGH risk the change itself becomes a **Change Request** for a second person to approve (the same inbox as wallet approvals), and is versioned with history and one-click rollback. Add future wallet tunables the same way: append an entry to `Rider_ConfigService/src/main/resources/config-definitions.json` (`ownerService: "rider-wallet"`), read it through `ApprovalPolicy`-style settings class, deploy.

### 7.4 Approval setup checklist (do once)

1. Workflow service deployed with `wallet-approval.bpmn20.xml` (its review step is offered to the role **`WALLET_APPROVER`**; the SLA and notification channels can be edited in Workflow → Definitions).
2. In Workflow set `workflow.change-requests.callback-allowed-hosts` to include the wallet host.
3. In UAM create the role `WALLET_APPROVER` and give it to the reviewers (people who are **not** operators).
4. On the wallet set `WALLET_APPROVAL_CALLBACK_BASE_URL` (reachable from Workflow), `WALLET_WORKFLOW_BASE_URL`, and the threshold (`WALLET_APPROVAL_THRESHOLD` or Config `wallet.approvalThreshold`).
5. Grant privileges 898 to 900 to the roles that may **send** requests; grant the Change Requests review access to approvers.
6. Test: send a request above the threshold, approve it as another user, confirm exactly one journal with the approver named in its reason.

### 7.5 Alert setup checklist

1. NMS deployed with the `WALLET_ALERT` event and its email template (Notifications management).
2. Wallet has `railcab.nms.base-url` and `railcab.nms.internal-api-key`.
3. Grant privileges 902 to 905 to the people who watch alerts.
4. **Wallet → Alerts → Settings**: switch on, set the low-float and large-posting limits, add up to 10 recipient emails, save.

### 7.6 Treasury setup checklist

1. Grant 911 (view) and 912 (allocate) to the treasury controller; keep 912 to a small group.
2. **Wallet → Treasury**: choose the app, `Add to the budget`, amount, note, confirm.
3. From then on grants in that app spend from the budget. To stop limiting an app, ask a developer to remove its budget row (there is no "unlimited" button by design).

### 7.7 Setting up an application's wallet

1. The application must exist in UAM (Access management → Applications).
2. **Wallet → Apps → Create**: pick it from the list, set enabled / can issue / can consume.
3. Add **commission rules** if agents earn commission.
4. Give agents access to the app in UAM (applications of the role or the user).

### 7.8 Currency and number format (web)

File `realboom-wallet-web/src/app/shared/constants/currency.constants.ts`:

```ts
export const WALLET_CURRENCY = { code: 'INR', symbol: '₹', locale: 'en-IN' };
```

Change those three values to change the symbol and digit grouping for every wallet screen and every amount field. Amounts are exact decimal strings and are never converted to floating point (`formatMoney` works on text). Examples: `1234567.5` shows `₹12,34,567.50`; `-1200.25` shows `-₹1,200.25`.

### 7.9 Languages and themes

Seven languages: `en`, `hi`, `ta`, `te`, `kn`, `ml`, `ar`. All keys exist in all seven files of the app. Translations other than English are AI-written and need a native-speaker review before production. Enum codes that go to or come from the service (statuses, journal types) stay untranslated; the screen shows a translated label and falls back to the raw code.

---

## 8. Deployment order and what each release needs

1. Config service (only if its catalog changed), 2. **UAM** (privileges), 3. **API gateway** (privilege catalogue), 4. NMS, 5. Workflow (new flow), 6. **Wallet service** (runs migrations V1 to V7 on start), 7. shared-library job, then the web apps (Rider_Web host and the wallet remote).

New privileges are granted to nobody except SUPER_ADMIN, so after each release tell the access administrators which roles need them. Before merging two branches that both touched `privilege.json`: check duplicate ids and names, keep released ids, give newcomers fresh ids above the highest, and make sure the gateway and UAM copies are byte-identical.

---

## 9. Data stored (for support and QA)

| Table | Holds |
|---|---|
| `wallet_app` | Per-app wallet configuration. |
| `ledger_account`, `ledger_entry` | Accounts and their append-only entries (a database trigger rejects update and delete). |
| `journal` | Every posting (type, app, who, why, idempotency scope and key, total, reversal links, correlation id). |
| `credit_lot`, `lot_allocation` | Customer credit lots and how spends and holds used them. |
| `wallet_hold` | Holds. |
| `agent_customer_link` | Which agent looks after which customer. |
| `commission_rule` | Commission rules. |
| `wallet_outbox` | Events to other services (delivered by a relay job). |
| `reconciliation_run` | Nightly check results and mismatches. |
| `scheduler_lock` | Lease so each job runs on one instance. |
| `cash_handover` | Hand-over requests. |
| `wallet_alert_settings`, `wallet_alert` | Alert settings and alerts. |
| `wallet_period_close` | Closed periods with their summary. |
| `wallet_dispute` | Disputes and resolutions. |
| `wallet_treasury`, `wallet_treasury_entry` | Issuing budget per app and its movements. |

Every table of organization data carries `tenant_id` and every query filters on it.

---

## 10. Automation testing guide

### 10.1 What already exists (reuse it)

| Layer | Where | How to run |
|---|---|---|
| Backend unit tests (pure rules) | `Rider_WalletService/src/test/java/com/railcab/wallet/application/*Test.java` (posting rules, tenancy, cash settlement, approvals, names, app creation) | `./gradlew test` in `Rider_WalletService` |
| Backend integration tests (real PostgreSQL, real HTTP) | `...wallet/*IntegrationTest.java`: `WalletLedgerFlowIntegrationTest`, `WalletConcurrencyIntegrationTest`, `CashHandoverIntegrationTest`, `TeamDistributionIntegrationTest`, `AlertIntegrationTest`, `PeriodCloseIntegrationTest`, `DisputeIntegrationTest`, `TreasuryIntegrationTest`, `WalletWebSecurityTest`, `persistence/PostgresMigrationTest` | same command (an embedded PostgreSQL starts automatically, no setup) |
| Base class and helpers | `AbstractWalletIntegrationTest`: `adminToken()`, `agentToken(id)`, `customerToken(id)`, `bearer(token, key)`, `service()`, `newUser(prefix)`, `topUp(...)`, `grant(...)`, `load(...)`, `call(method, path, headers, body)`, `ok(response)`, `error(response, status, errorCode)`, a mutable `clock`, a mocked `UserDirectory` and `EventPublisher` | extend it for new tests |
| Gateway catalogue test | `Rider_ApiGateway/.../WalletCatalogAndRouteTest` (every wallet endpoint is denied without its privilege and decided by exactly that privilege) | `./gradlew test` in `Rider_ApiGateway` |
| Privilege conventions test | `Rider_UAM/.../PrivilegeCatalogConventionsTest` (names end with their action word; operation matches the HTTP method) | `./gradlew test` in `Rider_UAM` |
| Web unit tests | `realboom-wallet-web/src/**/*.spec.ts` (Vitest, `ng test`) | `npx ng test --watch=false` in `realboom-wallet-web` |
| Host app tests | `Rider_Web/src/**/*.spec.ts` | `npx ng test --watch=false` in `Rider_Web` |

Before a handover run, in this order: wallet `./gradlew test`, gateway `WalletCatalogAndRouteTest`, UAM `PrivilegeCatalogConventionsTest`, `Rider-angular-common/build.sh` (after any shared-library change), `npm install --legacy-peer-deps` in each web app, `ng test` and `ng build --configuration development` in `realboom-wallet-web` and `Rider_Web`.

### 10.2 Conventions an automated test must follow

- **Base URL**: through the gateway `/api/v1/wallet/...`; direct to the service `http://host:9121/api/v1/wallet/...`.
- **Auth**: `Authorization: Bearer <JWT>`; internal calls use the service token header instead.
- **Envelope** (all answers): `{ "success": true|false, "message": "...", "responseObject": <data>, "errorCode": "<CODE or null>", "timestamp": "..." }`. Assert on `errorCode`, not on the message text.
- **Money**: send and compare as **strings** with up to two decimals. Never parse to floats. Compare with `isEqualTo("80.00")` (response always has two decimals).
- **Idempotency**: every money-moving POST needs `Idempotency-Key` (1 to 100 characters). Use a **new key per logical request**; reuse the key only when testing replays.
- **Paging**: zero-based `page` and `size` (size is capped). Lists are newest first.
- **Time**: the service takes the time from an injected clock. Tests that need "tomorrow" (period close, alerts) advance the mutable clock instead of sleeping.
- **Isolation**: the test database is shared by all tests in a run. Create unique users per test (`newUser("cust")`), assert on **your own** records (filter by the id you created), never on global counts. If a test creates a **treasury budget**, **period close**, alert settings or similar organization-wide state, delete it afterwards (see `TreasuryIntegrationTest.removeBudgets`).
- **Never** call the real Workflow, NMS or UAM from an automated test: mock the ports (`ApprovalWorkflow`, `AlertNotifier`, `UserDirectory`).
- **Ordering of failures**: a refused request must leave **no** journal, **no** budget change and **no** lot change. Assert that (balances unchanged) in every negative test.

### 10.3 API call recipes

```http
POST /api/v1/wallet/admin/grants
Authorization: Bearer <admin token>
Idempotency-Key: 7d6f3c1e-...            (new per request)
Content-Type: application/json

{ "userId": "cust-123", "amount": "30.00", "appCode": "MATRIMONY", "reason": "welcome credit" }
```

Success: `200`, `responseObject.journalId`, `journalType:"ADMIN_GRANT"`, `status:"POSTED"`, `totalAmount:"30.00"`.
Failures to cover for every posting call: `400 VALIDATION_ERROR`, `400 IDEMPOTENCY_KEY_REQUIRED`, `403`, `404 CUSTOMER_NOT_FOUND`, `409 INSUFFICIENT_BALANCE | ACCOUNT_FROZEN | APP_NOT_ENABLED | IDEMPOTENCY_CONFLICT | LIMIT_EXCEEDED | APPROVAL_REQUIRED | PERIOD_CLOSED | FOUR_EYES_REQUIRED | TREASURY_EXHAUSTED`, `503 DOWNSTREAM_UNAVAILABLE`.

Other bodies:

```json
POST /admin/adjustments       { "accountId":"...", "direction":"CREDIT|DEBIT", "amount":"40.00", "appCode":"MATRIMONY", "reason":"..." }
POST /admin/journals/{id}/reverse   { "reason":"..." }
POST /agent/loads             { "customerUserId":"...", "amount":"200.00", "appCode":"MATRIMONY", "fundingSource":"AGENT_FLOAT|CASH_FROM_CUSTOMER" }
POST /agent/cash-handovers    { "amount":"500.00", "note":"at head office" }
POST /admin/cash-handovers/{id}/confirm   { "appCode":"MATRIMONY", "note":"received" }
POST /admin/disputes          { "journalId":"...", "subjectUserId":"...", "amount":"50.00", "reason":"..." }
POST /admin/disputes/{id}/resolution   { "outcome":"REJECTED|REVERSED|WRITTEN_OFF", "note":"...", "appCode":"...", "amount":"..." }
POST /admin/treasury/allocations  { "appCode":"MATRIMONY", "amount":"100.00", "direction":"ADD|REMOVE", "note":"..." }
POST /admin/period-closes     { "periodEnd":"2026-09-30", "note":"month end" }
PUT  /admin/alerts/settings   { "enabled":true, "recipients":["ops@example.com"], "lowFloatThreshold":"100", "largeTransferThreshold":"" }
GET  /admin/people/names?ids=a,b
```

### 10.4 Error code to HTTP status

| Code | HTTP | Meaning |
|---|---|---|
| `VALIDATION_ERROR` | 400 | Bad input or a business rule on input (format, missing field, already decided). |
| `IDEMPOTENCY_KEY_REQUIRED` | 400 | No `Idempotency-Key`. |
| `FORBIDDEN`, `APP_NOT_GRANTED` | 403 | Not allowed, or the user has no access to the app. |
| `NOT_FOUND`, `CUSTOMER_NOT_FOUND` | 404 | Not found (also: another organization's record). |
| `INSUFFICIENT_BALANCE` | 409 | Not enough credits or cash. |
| `ACCOUNT_FROZEN` | 409 | Account frozen. |
| `APP_NOT_ENABLED` | 409 | App not enabled for this action. |
| `IDEMPOTENCY_CONFLICT` | 409 | Same key, different request. |
| `HOLD_NOT_OPEN` | 409 | The hold is already captured, released or expired. |
| `LIMIT_EXCEEDED` | 409 | Per-load or daily limit. |
| `PURCHASE_DISABLED` | 409 | Buying credits is off. |
| `APPROVAL_REQUIRED` | 409 | Amount needs a second person; send for approval. |
| `PERIOD_CLOSED` | 409 | The posting is in a closed period. |
| `FOUR_EYES_REQUIRED` | 409 | The person who raised a dispute cannot resolve it with money. |
| `TREASURY_EXHAUSTED` | 409 | The organization's issuing budget is too small. |
| `BUSY` | 409 | Another request holds the account lock longer than the lock timeout (default 5s, `WALLET_LOCK_TIMEOUT`). Nothing was posted; retry with the same key. |
| `DOWNSTREAM_UNAVAILABLE` | 503 | UAM, Workflow or another dependency is down (never an empty "not found"). |

### 10.5 Property-style checks every automated suite should add

After any scenario (and as a nightly job against a test environment):

1. Run the reconciliation (`GET /admin/reconciliation/runs`, or the service's `run()` in a test): `PASSED`.
2. For each journal in the scenario: sum of debit entries equals sum of credit entries.
3. For each account touched: `balance` equals the signed sum of its entries.
4. A replayed request (same key) leaves every balance unchanged.
5. A refused request leaves every balance, lot and budget unchanged.
6. Concurrent identical requests (for example 10 parallel loads with different keys against a float that covers only 6) end with exactly the affordable number posted and no negative balance (see `WalletConcurrencyIntegrationTest`).

### 10.6 Test data (fixtures)

| Name | Setup |
|---|---|
| Apps | `MATRIMONY`, `BESTRIDE` (issue and consume), `FOOD` (consume only). The default migration seeds the common ones; create more with `POST /admin/apps`. |
| Users | In integration tests: `newUser("cust")`, `newUser("agent")`, `newUser("admin2")`. Tokens: `adminToken()` is `admin-1` with role `ADMIN`; make a second admin with `token(newUser("admin2"), List.of(), "ADMIN")` for four-eyes tests. |
| Agent with float | `topUp(agent, "1000")` |
| Agent with cash | `POST /agent/loads` with `fundingSource:"CASH_FROM_CUSTOMER"` |
| Customer with credits | `grant(customer, "MATRIMONY", "100")` |
| Approvals | In unit tests mock `ApprovalWorkflow`; use `new ApprovalPolicy(new BigDecimal("1000"))`; sign with `new ApprovalSigner("test-secret")`. |
| Alerts | mock `AlertNotifier`; call `AlertService.scan()` directly; advance the clock. |
| Directory | `UserDirectory` is a mock: `when(directory.exists(...)).thenReturn(true)`, `names`, `departmentHeads`, `directReports`. |

### 10.7 UI automation (Playwright or Cypress)

The wallet web is a remote mounted at `/wallet` inside the main web application. Log in once per role and save the session state.

Suggested personas: `agent` (loads, hands over cash), `operator` (grants, adjustments, cash confirm), `approver` (role `WALLET_APPROVER`), `treasury` (allocations, period close), `viewer` (read only).

Routes (append to `/wallet`):

| Area | Routes |
|---|---|
| Home | `/home` |
| Agent | `/agent`, `/agent/load`, `/agent/cash`, `/agent/customers`, `/agent/team`, `/agent/team/movement`, `/agent/earnings` |
| Admin | `/admin` (overview), `/admin/journals`, `/admin/journals/:id`, `/admin/system-accounts`, `/admin/commission-rules`, `/admin/agent-links`, `/admin/apps`, `/admin/reports`, `/admin/reconciliation`, `/admin/period-close`, `/admin/disputes`, `/admin/treasury`, `/admin/alerts`, `/admin/department-funding`, `/admin/team-movement`, `/admin/users/:userId`, `/admin/agents/:userId` |

Screen keys reported to the audit trail (stable, never renamed): `admin.wallet`, `admin.wallet.journals`, `admin.wallet.system-accounts`, `admin.wallet.commission-rules`, `admin.wallet.agent-links`, `admin.wallet.apps`, `admin.wallet.reports`, `admin.wallet.reconciliation`, `admin.wallet.team-movement`, `admin.wallet.department-funding`, `admin.wallet.alerts`, `admin.wallet.period-close`, `admin.wallet.disputes`, `admin.wallet.treasury` (agent screens use their own keys in `agent-wallet.constants.ts`).

Locator tips: use the visible English text from `assets/i18n/en.json` (set language to English in the test user's profile) or `getByRole('button', { name: ... })` / `getByLabel(...)`; field ids are stable (`#t-amount`, `#d-reason`, `#pc-day`, `#alert-low`, `#ho-amount`, `#walletValueAmount`). A button that needs a privilege is **absent** (not disabled) without it: assert with `toHaveCount(0)`. Money in tables is formatted (`₹1,500.00`): compare with the formatted text, and read exact values from the API for assertions.

Core UI journeys to automate (each maps to the numbered tests above):

1. **Agent load**: agent logs in, Load credits, searches a customer, enters 200, confirms; success message; balance on My wallet decreased. (WAL-LOAD-001)
2. **Cash hand-over end to end**: agent loads from cash, asks to hand over, operator confirms in System accounts, agent's cash in hand drops. (WAL-CASH-001, 004)
3. **Approval end to end**: operator grants above threshold, screen offers Send for approval, request appears in Change Requests, approver approves, wallet shows one grant. (WAL-APR-003, 005)
4. **Treasury**: treasury user adds a budget; operator's grant over the budget shows the translated "budget too small" message. (WAL-TRE-002, 004)
5. **Period close**: close yesterday; reversal of an old posting shows the "closed period" message. (WAL-PER-001, 004)
6. **Dispute**: operator raises, a second user resolves with a reversal; the raiser sees the four-eyes message when trying it. (WAL-DIS-004, 005)
7. **Alerts**: with a low-float agent, the Alerts screen shows the alert; acknowledge removes it from the open filter. (WAL-ALR-001, 005)
8. **Access**: a viewer sees every list screen but no action buttons; direct URL to a screen without its privilege redirects. (section 5)
9. **Language and theme**: switch to each of the 7 languages and one dark theme; no raw translation keys appear (a key such as `adminWallet.x.y` visible on screen is a failure); Arabic renders right-to-left.
10. **Money format**: amounts show the symbol and grouping, inputs show the symbol prefix, nothing shows more than two decimals.

### 10.8 Traceability: area to test ids

| Area | Test ids | Existing automated coverage |
|---|---|---|
| Apps | WAL-APP-001 to 004 | `WalletAppCreationTest` |
| Agent load | WAL-LOAD-001 to 012 | `WalletLedgerFlowIntegrationTest`, `WalletConcurrencyIntegrationTest` |
| Grants, adjustments, reversal | WAL-ADM-001 to 011 | `WalletLedgerFlowIntegrationTest`, `PostingRulesTest` |
| Cash | WAL-CASH-001 to 008 | `CashHandoverIntegrationTest`, `CashSettlementTest`, `OfflineCollectionTest` |
| Team | WAL-TEAM-001 to 005 | `TeamDistributionIntegrationTest`, `TeamWalletUseCaseTest`, `TeamMovementServiceTest` |
| Fund heads | WAL-FUND-001 to 003 | web spec `wallet-department-funding.spec.ts` |
| Commission | WAL-COM-001 to 004 | `PostingRulesTest` |
| Approvals | WAL-APR-001 to 013 | `ApprovalUseCaseTest` (signing, threshold, apply once); the live round trip with Workflow is **not yet automated** |
| Treasury | WAL-TRE-001 to 008 | `TreasuryIntegrationTest` |
| Period close | WAL-PER-001 to 008 | `PeriodCloseIntegrationTest` |
| Disputes | WAL-DIS-001 to 011 | `DisputeIntegrationTest` |
| Alerts | WAL-ALR-001 to 009 | `AlertIntegrationTest` (NMS mocked); real email not automated |
| Reconciliation | WAL-REC-001 to 002 | `WalletLedgerFlowIntegrationTest`, `PostingRulesTest` |
| Names | WAL-NAM-001 to 002 | `PersonNameServiceTest`, web `person-name.pipe.spec.ts` |
| Internal API | WAL-INT-001 to 008 | `WalletLedgerFlowIntegrationTest` |
| Tenancy | WAL-TEN-001 to 003 | `TenantRulesTest`, `CommissionRuleTenancyTest`, tenancy tests in each area test |
| Privileges | section 5 | `WalletCatalogAndRouteTest`, `PrivilegeCatalogConventionsTest`, `WalletWebSecurityTest` |

Gaps to close first: the live approval round trip (a contract test against a Workflow test instance), real NMS delivery (a contract test against NMS), and the UI journeys in 10.7.

---

## 11. Troubleshooting (support quick reference)

| Symptom | Likely cause | What to do |
|---|---|---|
| "Approval is not configured" or the approval request cannot be sent | `WALLET_APPROVAL_CALLBACK_BASE_URL` not set, or Workflow unreachable | Set it; check Workflow health; nothing was posted. |
| Approved request not posted | Wallet host missing from Workflow `callback-allowed-hosts`, or the wallet was down | Add the host; Workflow retries the callback; the post is once-only so retrying is safe. |
| "The organization's budget ... is too small" | Treasury budget for the app is used up | Treasury controller adds to the budget. |
| "...belongs to a closed period..." | Reversal of a posting made before the last close | Use an adjustment. |
| "A different administrator must resolve..." | You raised the dispute | Ask another administrator. |
| Alerts show but no email | NMS down, template missing, no recipients | Check Alerts settings recipients; NMS template `WALLET_ALERT`; it retries every scan. |
| A screen shows ids instead of names | Directory down, or no permission for names | Names are display only; grant `WALLET_ADMIN_PERSON_NAME_LIST`. |
| A screen or menu entry is missing | Privilege not granted | Grant it in Roles; the user signs in again. |
| Amount rejected | More than two decimals, sign, or text | Use `1500` or `1500.50`. |
| `IDEMPOTENCY_CONFLICT` | Same key reused with different details | Close the form and start again. |
| Load refused "limit" | Per-load or daily agent limit | Wait for tomorrow or ask the deployment team to raise the limit. |
| Period cannot be closed | Latest ledger check failed, or day not over, or earlier day | See Reconciliation; close in order. |

---

## 12. Known limits and rules of thumb

- Treasury limits **grants** only; float top-ups, adjustments and agent loads are not limited by it. Reversing a grant does not return credits to the budget.
- A write-off cannot be reversed. A write-off cannot exceed the cash the person holds.
- Approvals cover grants, float top-ups and adjustments (not reversals, cash confirmation or write-offs; those have their own four-eyes or are final).
- Alerts are emailed only (no in-app notification yet); the email template is English.
- Currency is one value for the whole wallet web (section 7.8); multi-currency is not supported.
- The reports screens do not yet export statements.
- Non-English translations need a native-speaker review.

---

## 13. Glossary

| Term | Meaning |
|---|---|
| **Journal** | One posting: a set of balanced entries describing one business event. |
| **Entry** | One debit or credit line of a journal on an account. |
| **Lot** | A batch of credits with a known source app and agent, consumed in order. |
| **Float** | Credits an agent may use to load customers. |
| **Credit limit** | How far below zero an agent's float may go. |
| **Hold** | Credits reserved for a booking, later captured or released. |
| **Reversal** | A new posting that exactly undoes an earlier one. |
| **Adjustment** | A manual correction of a wallet, float or earnings account. |
| **Settlement** | Confirmation that collected cash reached the organization. |
| **Write-off** | Accepting that cash a staff member held is lost. |
| **Treasury** | The organization's budget of credits it may still issue, per app. |
| **Period close** | Freezing a finished stretch of days. |
| **Maker / checker** | The person who asks / the different person who approves. |
| **Change request** | A request waiting for approval in the Workflow service. |
| **Tenant / organization** | One company's separate set of data. |
| **Idempotency key** | A unique id sent with a money-moving request so repeating it never posts twice. |
| **Privilege** | One allowed action (for example `WALLET_ADMIN_GRANT_CREATE`); roles are sets of privileges. |

---

## 14. Document maintenance

Update this document in the same change whenever you add or change: a wallet screen, a wallet endpoint or privilege (also update section 5.2, `privilege.json` in both the gateway and UAM, and `WalletCatalogAndRouteTest`), a setting (section 7), a posting type (section 3), or an error code (section 10.4). Keep the test ids stable: automated tests refer to them.
