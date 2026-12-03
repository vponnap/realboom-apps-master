# Service boundaries

Status: draft for review. Written from the code on 2026-11-02 (served paths, datastores, outbound base-urls, READMEs).
**Verified** = read from code or config. **Inferred** = my judgement of the intent; confirm before treating it as a rule.
Where this file and `microservices-migration-plan.md` disagree, this file wins: that plan describes the old
`Rider_BookingsAPI` monolith.

## 1. Rules that apply to every service

1. **One owner per fact.** Each kind of data has exactly one service that writes it. Every other service reads it through
   that service's API (or a copy kept fresh by its events) and never through its database.
2. **No shared databases.** A service connects only to its own database/schema. Another service's tables are not queried,
   joined or migrated, even when they sit in the same Postgres server.
3. **Identity is UAM's, and only UAM's.** Logins, roles, tenants/memberships, application access, the JWT and the privilege
   catalogue (`privilege.json`) live in UAM. A service never creates logins or roles itself: it asks UAM through UAM's
   internal API. A service never trusts a user id, tenant or role from a request body, only from the token.
4. **Every sign-in goes through UAM, and UAM builds the whole token.** The token holds who the caller is, their
   organization, roles and applications, and the memberships that scope what they may see (today: franchises).
   UAM does not store those memberships when another service owns them: it asks that service while issuing the token
   and fails the sign-in if the answer is missing. Any other service that needs more detail asks the owning service.
5. **The gateway decides, services enforce data scope.** The gateway checks the privilege for each call from
   `privilege.json`. A service still filters its own data by tenant (and by any scope the token gives).
6. **Calls between services** use `Rider_ResilientClient` (`ResilientCaller`): timeouts, circuit breaker, retry only for
   idempotent calls. Internal endpoints (`/internal/**`) are reachable only with the shared service token and are blocked at
   the gateway. A downstream outage is an error (503), never an empty answer.
7. **No call cycles.** If A calls B on a request path, B must not call A on any request path. Use an event, or move the
   shared piece to a third service. Known cycles are listed in section 4.
8. **Events for "something happened", calls for "tell me something".** Must-not-lose events go through the database outbox.
   An event names a fact (`MARRIAGE_CONFIRMED`), not an instruction.
9. **Money has one writer.** Balances and the ledger are changed only by the wallet/payment owner (section 3). Other
   services ask for a posting with an idempotency key; they never keep their own balance.
10. **Notifications go through NMS only**, carrying an origin (source service, event/template code, triggering id,
    correlation id). No service talks to a mail/SMS/WhatsApp/push provider directly.
11. **Documents go through DMS only.** No service stores uploaded files itself.
12. **Audit goes to the audit service.** Plain access logging is the gateway's job. A service adds only domain audit
    events (approve, refund, config change) with before/after.
13. **Each service ships its own** privilege entries, Flyway migrations, tests (70% floor), README with owned data and
    API, and Eureka settings, as CLAUDE.md requires.

## 2. Boundary map

| Service | Owns (system of record) | Must NOT own or do | Datastore (verified) |
|---|---|---|---|
| **Rider_ApiGateway** | Routing, privilege check from `privilege.json`, rate limits, access-audit publishing, redaction | Business logic, user data, calling a service on behalf of another | Postgres, Mongo, Redis |
| **Rider_ServiceRegistry** | Service discovery (Eureka) | Anything else | none |
| **Rider_UAM** | Users, credentials, OTP/MFA, tenants + memberships, roles, privilege catalogue, application subscriptions/grants, org structure (departments, ladders, positions, employees), the JWT | Franchises (moved out), documents, notifications content, any business domain's data | Postgres (+ Mongo, Redis) |
| **Rider_DMS** | Uploaded documents, document types, lifecycle, file storage | What a document means (that is the caller's), approvals (Workflow) | Postgres, S3, Redis |
| **Rider_NMS** | Templates, channels (email, SMS, WhatsApp, push, in-app), delivery log, provider callbacks | Deciding when to notify; any domain data beyond what a message needs | Postgres/MySQL, Mongo, Redis, Kafka |
| **Rider_AuditService** | The central audit trail and its payloads, retention | Producing business events; access control | Postgres, Mongo |
| **Rider_ConfigService** | Admin-managed business settings (per city overrides), feature flags, app versions, banners, FAQs, cities, QA catalogue | Secrets; the data a setting controls | Postgres, Mongo, Redis |
| **Rider_WorkflowService** | Approval flows, maker-checker change requests, definitions | The business action itself (the requester applies it on callback) | Postgres |
| **Rider_OnboardingService** | Onboarding types, schemas, submissions and reviews | Creating users or profiles itself (it asks UAM, Customer, Dispatch, Matrimony), storing documents | Postgres |
| **Rider_FranchiseService** | Franchises, per-application terms, plans, agent places and members, agent-role links, commission plans and ledger (shadow mode), demand votes and their threshold alerts | Logins/roles/grants (UAM), wallets and payouts (Wallet), mail delivery (NMS) | Postgres |
| **Rider_WalletService** | Credit wallets and the double-entry ledger, top-ups by agents, spend | Payment-gateway traffic; knowing what was bought | Postgres |
| **Rider_PaymentService** | Payments, gateway integration (PayU, Pine Labs, Toucan), refunds, split-fare, invoices | Wallet balances (**boundary unclear, see 4.2**) | Postgres, Kafka |
| **Rider_RideService** | The ride/booking record and its state machine, chat/call/location sharing for a ride, scheduled rides | Fare rules (Pricing), assignment (Dispatch), customer profile, balances | Postgres, Redis, Kafka |
| **Rider_DispatchService** | Driver profile, online state, offers and assignment | The ride state (it requests a change; Ride writes it) | Postgres, Redis, Kafka |
| **Rider_PricingService** | Fare configs, geo zones, surge, promos, fare quotes | Charging; ride state | Postgres |
| **Rider_LocationService** | Live location index, geocoding, routing/ETA providers | Persisting rides or drivers (opaque ids only) | Redis |
| **Rider_CustomerService** | Rider/customer profile, driver ratings | Wallet, payment, ride state; support tickets (moved to AdminAPI: its old `/api/v1/customer/support/tickets` API is deprecated and removed once the copy is verified) | Postgres |
| **Rider_DriverEarningsService** | Driver earnings views and statements | Paying out (Wallet/Payment); the trip record (Ride) | Postgres |
| **Rider_TrainService** | IRCTC train search, booking, PNR, TDR, reconciliation, train admin | Payments and wallet (it asks them) | Postgres, Mongo, Redis |
| **Rider_SearchAPI** / **Rider_SearchSync** | The search index `railcab-search`; SearchSync bulk-loads it from source databases | Being a source of truth for anything | Elasticsearch (+ Redis; Sync reads source DBs read-only) |
| **Rider_ReportService** | Reports and global search over data it is allowed to read (via Dremio) | Writing business data | Postgres/MySQL, Mongo, Redis, S3 |
| **Rider_AdminAPI** | Admin-panel aggregation for the ride product (see 4.3); **support tickets** of staff, customers and drivers (staff `/api/v1/admin/support/**`, apps `/api/v1/helpdesk/tickets`) | Owning ride, driver, fare or payment data | Mongo, Postgres, S3 |
| **matrimonial-api** | Matrimony profiles, matches, agents' customers, cases | Logins (UAM), wallet (Wallet), franchise data (Franchise) | Postgres/MySQL, Mongo, Redis |
| **Rider_IMS** | Physical inventory and stock ledger | Anything outside inventory | MySQL, Mongo |

Web and mobile apps (Rider_Web, Rider_AdminWeb, wallet, reports, matrimony web, Flutter apps) own screens only. They talk to
the gateway, never to a service directly, and hold no business rules a service does not also enforce.

## 3. Who writes what (conflict resolution)

| Fact | Single writer | Everyone else |
|---|---|---|
| Who someone is, their roles, organization | UAM | read from token; ask UAM for more |
| Who belongs to a franchise | Franchise | ask `/api/v1/franchise/internal/**` |
| A document and its bytes | DMS | store the document id |
| A message sent and its delivery | NMS | pass an origin; read status by id |
| A wallet balance and ledger entry | Wallet | request a posting with an idempotency key |
| A gateway payment and refund | Payment | ask for a payment; react to the result event |
| A ride's state | Ride | send events/requests; Ride applies them |
| A driver's profile/online state | Dispatch | read; Location only holds position |
| A fare | Pricing | ask for a quote; keep the signed quote |
| A setting's value | Config | read (cached); changes via Workflow |
| An approval decision | Workflow | receive the callback |
| Audit of an action | Audit | publish events |
| A support ticket and its thread | AdminAPI | apps use `/api/v1/helpdesk/tickets` (requester from the token); staff use `/api/v1/admin/support/**`; replies notify through NMS |

## 4. Boundary problems found in the code, and the decisions taken

These are verified from served paths, base-urls and client classes; the diagnosis is mine. Decisions are the owner's
(2026-11-02).

1. **Sign-in and the `franchiseIds` claim. Decision: keep the claim.** Every login goes through UAM only. UAM builds the
   token, and for facts another service owns (today: franchises) it asks that service while issuing the token. UAM does
   not hold those facts itself. The cost stays: a down Franchise service blocks sign-in (fail closed on purpose, so a
   franchise person is never treated as unrestricted). Franchise is therefore in the first deploy tier.
2. **Wallet. Decision: Rider_WalletService owns every user balance and ledger entry.** Payment keeps only the gateway
   side of a top-up (create the gateway session, verify the webhook/poll, record gateway reference and failure reason).
   On a verified top-up it posts one credit to Wallet with the top-up id as the idempotency key and keeps no balance.
   Today `Rider_PaymentService` also has its own `WalletAccount`/`WalletTransaction` and serves
   `/api/v1/payment/wallet/{id}/balance` and `/transactions`; the Customer app calls its top-up endpoints and Customer
   service reads the balance from it. Those balance/transaction reads move to Wallet; the top-up endpoints stay on Payment
   so the app keeps working.
   Done in code: `GET /api/v1/payment/wallet/{id}/balance` stays as a **deprecated** read-only pass-through to Wallet
   (same JSON shape, same caller rule, 503 when Wallet is down; remove it once no installed Customer app version calls it
   and the apps read `/v1/wallet/me`); `/transactions` is gone; the opening balances held in Payment's old tables are moved
   by `Rider_PaymentService/ops/reconcile-wallet-balances.sh` through Wallet's `/internal/opening-balances` (not yet run);
   a refund whose destination is the wallet is credited through Wallet's `/internal/refund-credits`, keyed by the refund id,
   and Payment no longer writes `wallet_transactions`.
3. **Rider_AdminAPI. Corrected after reading the code (the first draft said it overlapped seven owners).** In Postgres mode it is
   already a facade: it calls the owners' admin APIs (`/api/v1/internal/admin/**` on Ride, Dispatch, Pricing, Payment), which the
   gateway blocks because they accept only the service token. Rider_AdminWeb can therefore reach them only through AdminAPI,
   so deleting its controllers would break the admin screens. What was a real duplicate is gone: its own audit-log query API.
   The remaining overlap is a gap, not a duplicate: the owners have no public admin APIs yet (Ride, Dispatch, Pricing,
   Payment), and NMS and Customer lack admin send/ticket-handling APIs. AdminAPI also still has a Mongo mode with its own
   copies of ride/driver/fare data, which is the part that really violates "one owner per fact".
4. **Audit. Decision: the central audit service is the only place audit information is collected and queried.** UAM's
   `/api/v1/uam/audit-logs` and AdminAPI's `/api/v1/admin/audit-logs` are removed; both services publish their domain audit
   events to the audit service and the admin screen reads from it.
5. **Call cycles. Only one real cycle exists: Ride <-> Customer.** See 4.1 below. (An earlier draft of this file also
   named Payment -> Ride and the two Wallet callers; those are one-way calls and not cycles.)
6. **Search. Decision: Rider_ReportService no longer does global search or Elasticsearch.** Rider_SearchAPI (fed by the
   Redis stream, plus SearchSync for bulk loads) is the only search owner.
7. **UAM still holds the old franchise tables and `FRANCHISE` org units** until the copy is verified (see
   `FRANCHISE_SERVICE_EXTRACTION.md`).
8. **A sale's operator (docs/OPERATING_MODEL_DESIGN.md).** UAM owns whether an organization is DIRECT or FRANCHISE
   (`/api/v1/uam/internal/organizations/{tenantId}/operating-model`); Rider_FranchiseService owns which franchise covers a place
   (`/api/v1/franchise/internal/operator`). Rider_RideService asks both at booking and stores the answer on the ride; neither
   calls Ride, so no cycle is added. Config's service areas carry each city's `locationId` (the place in the franchise
   service's location reference) so Ride can ask.
   Rider_CustomerService asks Rider_FranchiseService (`/internal/demand-votes/erasures`) to detach a deleted account from its
   demand votes before deleting it; the franchise service never calls Customer, so this adds no cycle either.
   Rider_RideService also asks it for a ride's fare split (`/internal/sales/splits`) and books each finished ride's sale to its
   commission ledger (`/internal/ledger/postings`, company-run sales with no franchise); the franchise service never calls Ride.
9. **A driver's background verification after onboarding.** Rider_OnboardingService owns whether a driver finished onboarding
   (an APPROVED DRIVER submission: every review step passed and the account was created). Rider_AdminAPI shows that as BGV
   "completed" on the admin driver list and page by asking `/api/v1/internal/submissions/approved-subjects` (service JWT,
   organization from `X-Tenant-Id`); it keeps no copy, and shows "unknown" while onboarding cannot answer. Onboarding never
   calls AdminAPI, so no cycle is added.
10. **Direct collections (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D12-D13).** Cash and UPI rides are paid to the driver.
   Rider_RideService owns the collection (the channel on the ride) and records it in Rider_PaymentService
   (`/api/v1/internal/payments/direct-collections`, CASH or UPI_DIRECT, one per ride) from a background job only, never on a
   request path, because Payment calls Ride on its own request paths. Ride reads the driver's UPI id from Rider_DispatchService
   (`/api/v1/internal/drivers/{driverId}/upi-id`, organization from `X-Tenant-Id`) for the ride's customer; Dispatch keeps the
   UPI id and never calls Ride for it. The driver's earnings come from the ledger's sale journal, not from Payment.

### 4.1 The Ride <-> Customer cycle

| Direction | Why it calls | Verified in |
|---|---|---|
| Ride -> Customer | fetches a customer's emergency contact when an SOS is raised | `Rider_RideService` `CustomerServiceClient` |
| Customer -> Ride | asks whether the customer has an active ride before an account can be deleted | `Rider_CustomerService` `RideServiceClient` |

Each call is reasonable alone. Together, each service needs the other to be up on a live request path, so a slow or
failing one can stall or trip the other's circuit breaker. The SOS call is safety-critical and stays direct. The
account-deletion check is rare, so Customer should stop calling Ride: Ride publishes ride started/completed/cancelled
events and Customer keeps a small "has an active ride" flag from them.

## 5. Before adding a feature or a service

1. Name the fact it creates. Does an owner already exist (section 3)? If yes, add an endpoint there instead.
2. A new service is justified only when it owns a fact no one owns, has its own scaling/failure profile, or a different
   change cadence. Reports, screens and one more field on an existing record are not.
3. List who calls it and whom it calls. If that creates a cycle, redesign first.
4. What does it need from UAM? Usually only privilege entries. A new login/role flow means a UAM internal endpoint, built
   once and reused (see the franchise-access API).
5. Add: README (owned data, API, calls), privileges, tenant filter, Flyway, Eureka settings, tests, gateway route, Jenkins
   pipeline, and a row in section 2 of this file.

## 6. Decided and still open

Decided: the `franchiseIds` claim stays; Wallet owns balances; AdminAPI keeps only what no other service owns;
`Rider_IMS` (inventory) is part of the platform and keeps its own boundary (it owns physical inventory and the stock ledger,
and must follow the same rules as any other service).

Decided 2026-11-02 (AdminAPI): it stays as the admin facade now and is retired later, one area at a time, starting with
payments because it touches money. Each step adds public admin endpoints with privileges to the owner (Ride, Dispatch,
Pricing, Payment, NMS, Customer), repoints that area's screens, then removes the AdminAPI controller. Gaps found:
Ride, Dispatch (incl. onboarding/approval), Pricing (calculate, surge), Payment, NMS (broadcast send/list/cancel/templates),
Customer (ticket assign/resolve/escalate/SLA/refunds) have no public admin API yet.

Decided 2026-11-04 (support tickets): AdminAPI owns support tickets (customer, driver and staff), so the ticket gap
above is closed the other way round: there is no Customer ticket API to build. Customer service's ticket API is
deprecated; its stored tickets are copied once with `Rider_AdminAPI/ops/migrate-support-tickets-from-customer-service.sh`
and the API is removed after the copy is verified (docs/RIDE_COMPLETION_SHARING_SUPPORT_CASH.md, decision 2).

Open: whether the account-deletion "active ride" check moves to events now, or later.
