# Operating model: one code base for company-run and franchise organizations

Status: design agreed with the product owner (2026-11-07); nothing below is built unless it says "built". It extends
`FRANCHISE_MODEL_SPEC.md`, `FRANCHISE_NETWORK_DESIGN.md` and `SERVICE_BOUNDARIES.md`.

## 1. Goal

The same code serves three kinds of organization:

| Model | Who operates a sale | Example |
|---|---|---|
| `DIRECT` | the organization itself, everywhere it serves | a company-run marketplace (Amazon, Flipkart, Zomato style) |
| `FRANCHISE` | the franchise that covers the place of the sale | a territory network of partners and agents |
| `HYBRID` | the franchise that covers the place of the sale, else the organization itself | franchised cities or states next to company-run ones (section 10) |

The franchise is an optional extra earner on a sale, never a requirement for a sale to exist.

## 2. Decisions (taken by the product owner)

1. **One model per organization at a time.** An organization is DIRECT, FRANCHISE or HYBRID on any day. One deployment
   serves all three side by side. HYBRID (approved and built 2026-11-08, section 10) mixes the two per place: a place an
   active franchise covers is run by that franchise, every other place by the organization. "Hybrid per city or state"
   comes from franchise coverage alone; there is no per-city setting.
2. **The model can change from a chosen date.** Past sales keep the operator they were booked with; a switch never rewrites
   history.
3. **Uncovered places in a FRANCHISE organization refuse bookings** and collect demand votes, so the organization can plan new
   franchises where people ask for them (section 5).
4. **The money rules stay in Rider_FranchiseService** (fee, commission, referral, payout rules and the calculator), made to work
   for DIRECT organizations as well. No new service.
5. **Every money movement is recorded in Rider_WalletService** (cash, wallet, card, commission, cashback, reward, payout).
   Gateway traffic stays in Rider_PaymentService, which records the outcome and asks Wallet to post.
6. **Customer rewards are available in DIRECT organizations too**, switched on and off by configuration with effective dates.
   Referrers stay available in both models, off by default.

## 3. The operating-model setting (Rider_UAM)

- Kept in its own store, one row per organization and start day: table `organization_operating_model_changes` (migration V36)
  or the Mongo collection of the same name. Not in the organization's `settings` map on purpose: organizations are cached per
  UAM instance and an organization edit writes its whole settings map back, so a schedule kept there could be silently undone
  by another instance. A write is refused (409) when the stored schedule is no longer what the writer read; in Postgres it runs
  under a per-organization lock.
- **Values:** `DIRECT`, `FRANCHISE` and `HYBRID` (V36 allowed the first two; V38 widens the CHECK constraint).
- **The model on a day** is the latest entry whose `effectiveFrom` is on or before that day, in the organization's time zone. An
  organization with no schedule is `DIRECT`.
- **Changing it** adds an entry with `effectiveFrom` today or later and later than every existing entry. Entries already in force
  are never edited or removed; a future entry may be cancelled before it starts. Every change is a domain audit event with
  before / after (entity type `ORGANIZATION_OPERATING_MODEL`).
- **Built:** `GET` / `PUT /api/v1/uam/organizations/{id}/operating-model` (privileges 1153 / 1154) and the internal lookup
  `GET /api/v1/uam/internal/organizations/{tenantId}/operating-model?date=` (service token). The `PUT` body is
  `{ "scheduledChanges": [ { "model", "effectiveFrom" } ] }`: the full list of changes that have not started yet, oldest first;
  it replaces the scheduled ones, an empty list cancels them, and the changes in force are kept whatever is sent (so one UPDATE
  privilege covers scheduling and cancelling). Each change must start today or later, after the one before it, and differ from
  the model in force before it, any of the three (400 for a past date, 409 otherwise). An organization's own staff reach only their organization; a
  SUPER_ADMIN reaches any; anyone else (including a token with no organization) gets 404.
  A change dated today counts from the organization's midnight and is in force at once, so it can no longer be cancelled (only
  reversed from tomorrow). Sales booked earlier that day are not affected, because the operator is fixed when a sale is booked
  (section 4), not looked up afterwards. "Today" is the organization's `timeZone`, else `railcab.uam.operating-model.default-time-zone`
  (`UAM_DEFAULT_TIME_ZONE`, default Asia/Kolkata; a blank or unknown default stops UAM at startup). Code: `Rider_UAM/.../organization/operatingmodel`. Screen: the
  "Operating model" section on the organization's edit page in Rider_Web (Access management > Organizations > edit).
- **Existing organizations** that already have franchises are set to `FRANCHISE` from the day of the switch-over (an admin
  schedules it on the organization's page) before anything reads the setting. A past start date is not needed: no sale records
  an operator yet (section 4), so there is no history to cover.
- **Sign-in `franchiseIds`: switch built, off by default.** By default the lookup keeps its role-prefix trigger
  (`railcab.uam.franchise.service.lookup-role-prefixes`). With `railcab.uam.franchise.claims-by-model=true`
  (env `UAM_FRANCHISE_CLAIMS_BY_MODEL`, default `false`) UAM also looks up everyone signing in to an organization whose model
  today (organization's time zone, the same rule as above) is FRANCHISE or HYBRID, whatever their roles. The model is read
  in-process from the operating-model use case (no HTTP call); an unknown organization counts as DIRECT. Holders of a franchise
  role prefix stay looked up in every model, also DIRECT: after a switch to DIRECT a franchise stays active until an admin closes
  it (section 9), and a token without its franchises would read as unrestricted in matrimony. The failure rule is unchanged: when
  the franchise service (or the model store) cannot answer for someone who must be looked up, the sign-in fails rather than
  issuing a token without franchises. Turn the switch on only after every organization with franchises has been set to FRANCHISE
  or HYBRID; switching earlier changes nothing for role holders but makes every other member of a franchise organization depend
  on the franchise service at sign-in. Code: `Rider_UAM/.../security/JwtService`.
- **A franchise role needs an ACTIVE franchise (built; owner decision: "if the franchise is inactive, the users will never be
  able to access the app with the franchise role").** The franchise service's claims lookup
  (`GET /api/v1/franchise/internal/claims`) answers only ACTIVE franchises: those the user owns plus those where they are an
  active agent; closed and suspended ones are left out, so no change was needed there. At every sign-in and every refresh,
  for a holder of a franchise role (a role matching `lookup-role-prefixes`, found the same way as above, no fixed role names)
  whose lookup answers no franchise:
  - the franchise roles are left out of the token's `roles` (and `role`, `userType`, the `apps` claim and the login response's
    `roles`), so the gateway, which grants the union of the privileges of the token's roles, grants none of theirs; a privilege
    another kept role also grants stays. `GET /api/v1/uam/identity/me/privileges` counts only the roles the caller's token
    carries, so the web screens match the gateway;
  - `franchiseIds` lists only ACTIVE franchises (left out when there are none);
  - when no role is left, or the application named in `X-Application-Code` was opened only by the left-out roles, the sign-in
    or refresh is refused before any session or refresh token is created: 403, `errorCode` `FRANCHISE_INACTIVE` in the usual
    error envelope, audited as a failed sign-in. Rider_Web's login screen shows `login.messages.franchiseInactive` in the
    user's language; other clients show the English message. A franchise closed after sign-in takes the role away at the next
    refresh (at most one access-token lifetime later), or ends the session if nothing is left.
  This applies whatever `claims-by-model` says, because franchise role holders are always looked up. The failure rule stays:
  a franchise service that is down fails the sign-in or refresh (503), it is never read as "inactive". With
  `railcab.uam.franchise.service.enabled=false` (setups without franchises) nobody is looked up and no role is taken away.
  The stored account and its roles are never changed; the roles come back at the next sign-in or refresh after the franchise
  is reactivated. Code: `JwtService.sessionAccess`, `LoginSessionService`.
- Read by booking services through a UAM internal endpoint (service token), cached briefly; never trusted from a request body.

## 4. Operator on every sale

- Rides, food orders and matrimony cases get `operator_type` (`ORGANIZATION` | `FRANCHISE`) and `operator_id` (the organization
  id or the franchise id), fixed at booking.
- **Resolution at booking:**
  - DIRECT → the organization; the franchise service is not called.
  - FRANCHISE → the active franchise that covers the place for the application. The walk starts at the place given and goes up
    the parent chain; the first covering ACTIVE franchise wins (a town franchise beats the district's). Internal endpoint in
    Rider_FranchiseService, `GET /internal/operator?tenantId=&applicationCode=&locationId=` (service token).
    **As built today (2026-11-09), Ride sends the city's place** (Config city → place link), not the most specific place of the
    pickup, so a ward or town franchise inside the city is not found. Looking up the most specific place from the pickup
    (`GET /internal/places/locate?lat=&lng=`, and `lat`/`lng` on `/internal/operator` with `locationId` as fallback) is being
    added: docs/FRANCHISE_PLAN.md, step 3.
  - HYBRID → the covering franchise as for FRANCHISE; no covering franchise → the organization (section 10).
  - FRANCHISE with no covering franchise → the booking is refused with the error code `<SALE>_AREA_NOT_SERVED` (for rides
    `RIDE_AREA_NOT_SERVED`), so the app can offer "Ask for service here" (section 5).
- A franchise service outage refuses FRANCHISE and HYBRID bookings with 503 (`DownstreamUnavailableException`), never books them as
  ORGANIZATION.
- The completed sale is published through the outbox; the franchise service's ledger posting reads it from there instead of the
  synchronous `/internal/ledger/postings` call.
- **Built (rides):**
  - Rider_FranchiseService `GET /api/v1/franchise/internal/operator?tenantId=&applicationCode=&locationId=` (service token):
    places of one organization and application never overlap, so the answer is the single ACTIVE franchise holding the place
    or the nearest place above it; `covered` false when none does or the place is unknown or switched off.
  - Rider_ConfigService's service areas, and the shared `ServiceArea` of the config client, carry the city's `locationId`, so
    a ride's place is its pickup city's place. A city with no `locationId` in a FRANCHISE organization is not served.
  - Rider_RideService stores `operator_type` / `operator_id` (V15) on instant and scheduled rides. The refusal code is
    `RIDE_AREA_NOT_SERVED` (422), applied whether or not `ride.serviceability.enforce` is on; an unknown pickup city or an
    outage of UAM (beyond its cached model) or of the franchise service answers 503. The customer app shows it like "not
    available in this area yet" until the "Ask for service here" prompt of section 5 exists.
  - Off by default in Rider_RideService (`RIDE_OPERATOR_ENABLED`); the RideService pipelines pass the UAM and franchise-service
    addresses. **Decided (2026-11-08):** when UAM cannot answer and no model is cached (beyond the 15-minute stale model), the
    booking is refused (503), DIRECT organizations included; it is never booked under a guessed operator.
  - Migration V15 adds a CHECK constraint (validated on every existing row) and an index while it holds a lock on
    `ride_requests`; it was already published, so it is not edited. Run it in a quiet window on a large table.
  - Not built yet: food orders (food-delivery-platform has no organizations at all, so it needs multi-tenancy first), and
    the completed-ride event carrying the operator. matrimonial-api already fixes each proposal's franchise from the
    customers' franchise (chosen by code at sign-up), so a matrimony sale needs no place lookup.

## 5. Demand votes for uncovered places (Rider_FranchiseService)

- Table `location_demand_vote(id, tenant_id, location_id, application_code, user_id, intent, created_at)`, unique on
  `(tenant_id, location_id, application_code, user_id)`: one vote per person, place and application. A repeat vote is a no-op
  answering 200.
- `intent` (closed enum): `CUSTOMER` (wants the service), `PROVIDER` (wants to drive, deliver or sell there), `PARTNER` (wants to
  run the franchise there). Partner interest is the strongest planning signal.
- The person comes from the token only. Votes are accepted for a place that exists and is usable and an application the
  organization subscribes to, whatever the organization's model, so a DIRECT organization can plan where to expand too
  (open item 2, decided this way when building).
- **Planning view:** counts per place, per intent, rolled up to the parent places (a district shows its towns' votes), sorted by
  count, paged, filtered by application, state, district, type and date range. Admins see counts only, never who voted.
- **Threshold alert:** when a place reaches a configured number of votes (a ConfigService setting per organization, default off),
  the franchise admins get one NMS notice with a full origin.
- When a franchise is opened for a place, its votes stay as history; the planning view marks the place as covered.
- **Built:** Rider_FranchiseService V11 (`location_demand_vote`), `POST /api/v1/franchise/demand-votes` (201 new, 200 repeat) and
  `GET /api/v1/franchise/demand-votes/summary?applicationCode=&parentId=&from=&to=&page=&size=` (the places directly under
  `parentId`, the top places without it, each with its own and its sub-places' votes by intent and the code of the franchise
  covering it). The ride refusal `RIDE_AREA_NOT_SERVED` carries `{locationId, applicationCode, cityCode}` in its `object`, and
  the customer app shows "Ask for service here" on it (intent CUSTOMER). Rider_Web: Access management > step 4 > Franchise
  demand (`franchise.demand`, permission `view_franchise_demand`, QA `ROU_RW_072`).
- **A deleted account keeps nothing (decided 2026-11-08):** Rider_CustomerService's account deletion first calls
  `POST /api/v1/franchise/internal/demand-votes/erasures {userId}` (service token), which replaces the person on each of their
  votes, in every organization, by an anonymous id: counts stay, the person is gone. Idempotent; if it cannot be done the
  deletion is refused ("try again shortly"), like its Ride and Wallet checks. Customer calls Franchise only, so no cycle.
- Built: the threshold alert, configurable per organization (open item 1). Also built: the place lookup `GET /api/v1/franchise/demand-votes/place` (`FRANCHISE_DEMAND_PLACE_READ`, by map point or by profile city and state), the driver app's dashboard card "Want to drive here?" (intent PROVIDER, `BESTRIDE_RIDER_APP`, the driver's current location) and the matrimony app's Home card "Ask for service here" (intent CUSTOMER, `PASUPU_KUMKUMA_MATRIMONY_APP`, the member's profile city and state). Both show only for a found place no franchise covers, stay hidden on any failure, and withdraw on a refused vote. The apps' roles need `FRANCHISE_DEMAND_PLACE_READ` and `FRANCHISE_DEMAND_VOTE_CREATE`.

## 6. Money rules for both models

- `ledger_entry.franchise_id` and `payout_request.franchise_id` become optional, with `operator_type` and `operator_id` added
  (migration, existing rows = FRANCHISE). The internal posting accepts an ORGANIZATION operator.
- A DIRECT sale uses the PLATFORM / VERTICAL / CITY scopes only; there is no OWNER, AGENT line, and the plan's remainder party is
  PLATFORM.
- Parties used by both models: `PROVIDER` (driver, restaurant, seller), `PLATFORM`, `CUSTOMER_REWARD`, `REFERRER`, `TAX`;
  FRANCHISE adds `OWNER` and `AGENT`. A plan line with an end date is how a reward runs "for some time".
- **Wallet's agent commission is switched off (owner decision 2026-11-09).** The franchise service's commission plans are the only
  commission source. Rider_WalletService no longer pays agent commission itself: behind `railcab.wallet.agent-commission.enabled`
  (env `WALLET_AGENT_COMMISSION_ENABLED`, **default false**) it posts no `AGENT_COMMISSION` for a purchase, consume, hold capture or
  `CUSTOMER_ACTIVATION`, and creates no new agent link (`POST /internal/agent-links` and the agent load answer success as a no-op;
  `POST /internal/agent-activations` answers `null`). Nothing is deleted: the `commission_rule` and `agent_link` tables, entities,
  admin endpoints and privileges stay, existing links stay readable, and a commission already posted is still reversed with its
  consume. Setting the flag to true restores the old behaviour with no code change. The readiness check
  `WALLET_COMMISSION_RULE_EXISTS` is gone (Wallet and UAM): commission rules are no longer part of go-live.
- **One source per commission.** Today the platform's share is defined in five places: the franchise plans, Wallet's
  `commission_rule`, Payment's `app.platform.fee-percent` (20%), DriverEarnings' `platform-fee-percent` (10%) and Ride's
  `RideSettlementConstants.PLATFORM_FEE_PERCENT` (10%, hard-coded). They are replaced by PLATFORM-scope rules in this service,
  migrated with the values in force so nothing changes on the day.
- Wallet posts every split, keyed by the sale's event id; the franchise service stops keeping its own ledger once the two have
  been compared over a run period (the shadow mode that exists today).
- **What exists today (found 2026-11-08):** only Ride's fixed 10% moves money (wallet-paid rides: the wallet credits the
  driver fare minus the fee it is sent). For cash and gateway rides nothing is paid: Payment stores 20% in `driver_payments`,
  while the driver app and payout caps use DriverEarnings' 10%. Wallet's `commission_rule` is the agents' commission, not a
  platform fee, and stays as it is. Rider_AdminAPI's finance screen has a fixed 15% + 18% GST fallback.
- **Built (slice 1):** commission party `PROVIDER` (who delivered the sale) in the franchise service and both plan editors
  (AdminWeb commission plans, Rider_Web package lines, 7 languages); `POST /api/v1/franchise/internal/sales/splits`
  (service token): splits a sale by the plan in force for its franchise, else its organization's city + vertical, vertical or
  platform plan, books nothing, 404 without a plan; Rider_RideService's wallet settlement asks it when
  `RIDE_CENTRAL_FEE_ENABLED` is on (off by default): the driver gets the plan's provider share, the rest is the platform's; no
  plan in force: the ride waits and retries, never settled on a guess. A company-run ride plan is a PLATFORM (or city) plan
  with a PLATFORM line and PROVIDER as the remainder party.
- **Built (slice 2): one split per ride.** Rider_RideService fixes each finished ride's split once and stores it on the ride
  (`platform_fee`, `driver_share`, `fee_plan_id`, `fee_plan_version`, `fee_fixed_at`, migration V16; a conditional update, so
  two callers can never store different splits). Wallet settlement uses it; a background job (ShedLock, `rider.split.*`,
  rides of the last 7 days) fills it in for cash and gateway rides. `GET /api/v1/internal/rides/{rideId}/split` (service
  token, organization from `X-Tenant-Id`, 404 until the trip is over) serves it. Ride history shows the split to the ride's own
  driver only; the internal admin ride API shows it to staff.
  - Rider_DriverEarningsService counts only each ride's `driverShare`; a ride without one is reported as pending
    (`pending_split_daily/weekly/monthly`, `pending_split_rides`), never given an estimated net. It reads history with the
    driver's own token, so a driver's view and payout cap use the split.
  - Rider_PaymentService records `driver_payments` with the ride's split; no split yet or the ride service down: the row is
    `PENDING_SPLIT` with an empty fee and net and a job asks again; a different fare: `SPLIT_MISMATCH` for a person to check.
  - Rider_AdminAPI's finance fallback (no earnings ledger for the month) uses each ride's stored fee; the fixed 15% + 18% GST
    guess is gone. A ride without a split adds its gross only, and GST is zero there (the earnings ledger carries it).
  - **Step 10 (done): no app computes a commission.** Ride's fixed 10% (and `RIDE_CENTRAL_FEE_ENABLED`), Payment's 20%
    (`PLATFORM_FEE_PERCENT`, `PAYMENT_RIDE_SPLIT_ENABLED`) and DriverEarnings' 10% (`DRIVER_PLATFORM_FEE_PERCENT`,
    `DRIVER_EARNINGS_RIDE_SPLIT_ENABLED`) are removed. The plan in force is the only source: with no plan a ride is not
    settled and retries; a ride with no organization is refused and logged as `ALERT ride-without-organization`.
    **Before deploying:** create every organization's ride commission plan, or its rides wait unsettled.
- **Built (slice 3): every ride sale in the ledger.** `ledger_entry.franchise_id` is optional and `operator_type`
  (FRANCHISE / ORGANIZATION) is stored with a check that the two agree (Rider_FranchiseService V12; the operator id is the
  franchise id or the organization, so it is not stored twice). The internal posting takes a sale with no franchise as
  company-run: the organization's city, vertical or platform plan shares it, a plan with an OWNER or AGENT share is refused for
  it, and nothing goes to wallets yet. Rider_RideService books each finished ride with an operator and a fixed split under its
  sale id, from the ride row (V17) rather than the `ride-completed` Kafka event, because the franchise service has no Kafka
  consumer and the ride row already queues settlement the same way. Behind `RIDE_SALES_LEDGER_ENABLED` (off by default).
  Splits and ledger bookings both use the plan in force on the ride's own day.
  - Matrimony books its company-run sales (subscription and credit-pack purchases, the onboarding fee whether an agent collected it or Ops confirmed it, and the reversal of refunded sales) only with
    `MATRIMONY_SALES_JOURNAL_ENABLED` (slice 4, part 4b); the wallet credit of company-run rewards (referrer, cashback) comes
    with the Wallet-only ledger.
  - The ledger shares the sale by the plan in force, as the split did; it is not handed the split's plan id, so if a plan is
    edited between the two (same day, new version) the ledger can show the newer one. Both are kept with their plan version.
- **Slice 4: the Wallet-only ledger (design agreed 2026-11-08, being built).** Owner decisions:
  - Wallet is the single source of driver payouts. Today a wallet ride's driver share is credited to the driver's spendable
    wallet *and* counted again by Rider_DriverEarningsService's payout availability (worked out from ride history), so it can
    be both spent and withdrawn; slice 4 ends that.
  - Cash rides: the platform's part of the fare is owed by the driver, booked as **dues** and recovered from their next
    earnings first; their earnings never go below zero.
  - Card/gateway rides: the driver's share goes to their **earnings** (the payout balance), the platform's parts to revenue.
  - Every sale of every request type (matrimony, ride, food, driver subscription fee) is booked as **one Wallet journal**
    through a **sales system account per request type**, with one entry per party: platform, owner, agent, referrer, customer
    reward, tax and provider. For rides that is the ride's own payment journal; there is never a second journal for a ride.
- **Part 4a (built): driver earnings in Wallet.** Accounts `DRIVER_EARNINGS` (payout balance, never below zero, no lots) and
  `DRIVER_DUES` (what a driver owes, never below zero), `SYS_GATEWAY_CLEARING` and `SYS_PAYOUT_CLEARING` per app; journals
  `RIDE_CASH_SALE`, `RIDE_GATEWAY_SALE`, `DRIVER_PAYOUT`, `DRIVER_PAYOUT_RETURN` (V15 guards: one sale per ride, one payout
  and one return per payout id). Dues are always recovered from new earnings before anything else, so a driver with dues has
  no earnings and *payable = earnings*. A wallet ride settlement can pay the driver into earnings (`payeeToEarnings`).
  Endpoints under `/api/v1/wallet/internal/drivers` (service token, organization required): `ride-sales`, `payouts`,
  `payout-returns`, `GET {driverUserId}/earnings`.
- **Part 4b (built for rides): one sale journal for every request type.** Each vertical already posts its sales to the franchise ledger
  (`POST /internal/ledger/postings`), and only the franchise service knows who the owner, agent and referrer are. So that
  posting also carries **how the sale was paid** (`WALLET` with the payer, `GATEWAY`, `CASH` collected by the provider) and
  the franchise service books the one Wallet journal (`SALE`), replacing today's `FRANCHISE_COMMISSION` credit:
  `Dr` the payment source (payer wallet / gateway clearing / the provider's earnings then dues for the part they keep) →
  through `SYS_SALES[request type]` → `Cr` revenue (PLATFORM), tax payable (TAX), the owner's, agent's and referrer's wallets,
  the customer's reward, and the provider's earnings (dues recovered first). A share booked to a role and not a person goes to
  an unassigned-shares account and is reported. Idempotent on the sale's event id; reversible as one journal.
  Rides then stop posting their own wallet journal: Ride sends the ride's sale with its payment source, and wallet-paid rides
  settle through the same journal. Call chain Ride/matrimony → franchise service → Wallet; Wallet calls neither, so no cycle.
  - Built: Wallet `POST /internal/sales` (`SALE`, V16 guard, accounts `SYS_SALES`, `SYS_TAX_PAYABLE`, `SYS_CUSTOMER_POOL`,
    `SYS_UNASSIGNED_SHARES`); the franchise posting's optional `payment` (`franchise.sales-journal.enabled`,
    `FRANCHISE_SALESJOURNAL_ENABLED`; a sale without a payment is credited as before; a permanent wallet refusal reverses the
    ledger event and answers 409 `SALE_REFUSED`); Ride's `RIDE_SALES_JOURNAL_ENABLED`: every ride posting says how it was paid,
    a wallet ride settles through the sale journal (refused for good → payment failed), any other ride is booked once paid.
  - Matrimony: the success fee is paid **in cash to the agent and recorded by hand** (owner decision, 2026-11-08). Its posting
    says `OFFLINE` with the agent as collector; Wallet books it from its own system account `SYS_OFFLINE_SALES[app]` (cash the
    agents hold for the organization) to platform, owner, agent and tax. When the agent hands the cash over, Wallet
    `POST /internal/sales/offline-handovers` books `OFFLINE_SALE_HANDOVER` (Dr `SYS_CASH_RECEIVED` / Cr `SYS_OFFLINE_SALES`), never
    more than the agent collected themselves (and never more than the application holds). Staff record it on AdminWeb →
    Cash ops → Offline cash handover (privilege 1162), which also lists the cash each agent still holds
    (`GET /api/v1/wallet/admin/sales/offline-holdings`, privilege 1189 `WALLET_OFFLINE_SALES_HELD_LIST`: collected, handed over and
    held per agent and application, read from the journals' `collectorUserId`).
  - **Matrimony's other sales (built, behind `MATRIMONY_SALES_JOURNAL_ENABLED`, off by default).** Owner decisions 2026-11-09:
    1. a confirmed gateway **subscription purchase** posts one `SALE`, keyed by its payment;
    2. a **credit pack** posts a `SALE` too, not a top-up;
    3. a **new offline onboarding fee** posts an OFFLINE `SALE` in place of the `OFFLINE_COLLECTION` journal; journals already
       posted stay as they are (never re-posted or rewritten) and one collection never produces both;
    4. a **DIRECT** organization, or a HYBRID place no franchise covers, has no franchise and no agent share (the organization takes
       the gross less tax by its own plan); a staff member who collected cash is only the collector (the offline sale's
       `payerUserId`, read by Wallet as `collectorUserId`), never a payee. In FRANCHISE places the franchise plan shares it, as
       for the success fee.
    - How: matrimonial-api `MatrimonySalesJournalService` (`app.sales-journal.*`). Each sale is first stored in
      `matrimony_sales` (MySQL V52, PostgreSQL V18, Mongo collection; unique `event_id`, `tenant_id` on every row): the table is
      the local outbox, since this service has no other. `MatrimonySalesJournalJob` (`poll-ms` 60 s, `batch-size` 50, backoff 5
      minutes doubling up to 6 hours) posts it to the franchise service's `POST /internal/ledger/postings` with its payment
      (`GATEWAY`, or `OFFLINE` with the collector) through the existing `FranchiseLedgerClient` (`ResilientCaller`, the event id
      as Idempotency-Key); the franchise service books the one Wallet `SALE` (`sale:<eventId>`). No new endpoint, journal type or
      privilege: the call chain is matrimony → franchise service → Wallet, as for the success fee.
    - Event ids (idempotency keys): `MATRIMONY:SALE:<paymentTransactionId>` (request type `MATRIMONY_SUBSCRIPTION` or
      `MATRIMONY_CREDIT_PACK`), `MATRIMONY:OFFLINE_SALE:<profileId>` (request type `MATRIMONY_ONBOARDING_FEE`). The offline one is
      per profile, as the old `MATRIMONY:OFFLINE_COLLECTION:<profileId>` key is. Which journal a collection gets is decided once,
      when it is recorded: with the switch on, a collection whose `matrimony_sales` row exists never posts the old journal (the
      Ops wallet replay skips it), and a profile whose first agent collection was posted the old way stays on the old key (Wallet
      answers a repeat with the original journal), so it never gets a sale as well. Collections recorded while the switch was off
      have no row and keep their old journal, also when replayed later.
    - Operator: decided only in `MatrimonySaleOperatorResolver`, from UAM's internal operating-model lookup of the sale's own
      organization and the customer's franchise (as proposals; no place lookup): DIRECT or an unknown model → organization;
      FRANCHISE / HYBRID → the customer's franchise, the organization when the customer is in none. Fixed when the sale is
      recorded; when UAM cannot answer it is stored unresolved and resolved by the job before posting, never guessed. The
      organization is the customer's (stored from their token), never a request value.
    - **No agent share on matrimony sales (owner decision 2026-11-09).** In franchise places a matrimony sale never pays the plan's
      AGENT line to an agent: the agent's only commission is the activation commission below (no longer the Wallet's `CUSTOMER_ACTIVATION` rule). The
      posting therefore never names an `agentUserId`. The agent of record (the collecting agent of an offline fee, or the agent who
      brought in the customer of a gateway purchase) is kept on the `matrimony_sales` row for reference only; the franchise posting
      has no metadata field, and the collector of an offline fee is named only as the payment's collector. **What the franchise
      service does with no agent:** the plan still computes the AGENT line (`CommissionCalculator` does not look at who the
      agent is); the ledger books it under the role name `AGENT` (no person), and Wallet credits it to the application's
      `SYS_UNASSIGNED_SHARES` account (`SaleJournalService` → a share with no person). It is not refused, and it does not go to
      the owner or the platform. For it to go to someone, give the organizations' matrimony franchise plans no AGENT line (its
      basis points then fall into the plan's remainder party, normally the platform or the owner); a company-run sale with an
      AGENT line is still refused as before. Rides and the matrimony success fee (`MARRIAGE_CONFIRMED`) are not changed.
    - **The agent's activation commission is a franchise plan event (owner decision 2026-11-09).** When Ops activates a customer an
      agent added (`CustomerActivationService.activate` → `ReferralRewardService.rewardFor`), matrimonial-api's
      `MatrimonyActivationCommissionService` posts one `MATRIMONY_ACTIVATION` event to the franchise service's
      `POST /internal/ledger/postings` (the existing `FranchiseLedgerClient`), event id `MATRIMONY:ACTIVATION:<customerUserId>`
      (one per customer; a repeat books nothing), naming the agent as `agentUserId` so the plan's AGENT line pays them, with the
      customer's franchise and organization (from their stored account), the paid onboarding fee as gross, and **no payment** (the
      fee is already a sale, so no second Wallet SALE is booked). Matrimony no longer calls Wallet's `/internal/agent-links` or
      `/internal/agent-activations` for a referral (the client methods stay). Behind `app.sales-journal.enabled` **and**
      `app.sales-journal.activation-commission-enabled` (env `MATRIMONY_ACTIVATION_COMMISSION_ENABLED`, **default false**, even
      though the sales journal itself defaults on); with it off the referral stays open and an Ops replay posts it later. A failure
      (franchise service down, no plan) leaves the referral unrewarded and replayable. Nothing is posted for a customer run by the
      organization (no agent share there) or with no paid fee (the engine shares an amount above zero only).
      **What the owner must configure first:** the franchise engine picks a plan by franchise, city and vertical, never by event
      type, so the event is posted under a vertical of its own, `<application code>_ACTIVATION` (override with
      `MATRIMONY_ACTIVATION_VERTICAL`), with `MATRIMONY_ACTIVATION` as its event type. Create, for each franchise (or its
      organization/vertical scope), a commission plan for that vertical whose AGENT line is the agent's activation share (a
      percentage of the onboarding fee, or a FIXED amount) and whose remainder goes to PLATFORM; without it the franchise service
      answers 404 "No commission plan". Do not put the AGENT share on the application's own sale plan: that shares every sale, the
      onboarding fee included, and the sale posts no agent (see above).
    - **Refunds reverse the sale (owner decision 2026-11-09).** When Ops refunds a matrimony purchase whose sale was recorded
      (`OpsPaymentService.refund`, fully or in part; one refund per payment), `MatrimonySaleReversalService` gives the refunded part
      back automatically. Each refund is one row in `matrimony_sale_reversals` (MySQL V53, PostgreSQL V19, Mongo collection;
      unique `event_id` = `MATRIMONY:SALE_REVERSAL:<refundId>`, `tenant_id` copied from the stored sale), applied at once and
      then by the same job with the same backoff. A posted sale is reversed through `POST /internal/ledger/reversals` of the
      franchise service (internal, service token, not in the catalogue): it shares the refund over the sale's ledger entries in
      proportion (`RefundSplit`: platform, owner, agent, referrer and tax alike, rounding settled so the parts add up to the refund
      to the paisa, never more than any share or the sale has left), stores them under the refund's own event id with
      `reverses_entry_id` set, and books one Wallet `SALE_REFUND` journal (`POST /internal/sales/refunds`, key
      `sale-refund:<eventId>`): each part is taken back from the account the sale credited (a person's `SALE_SHARE` lot is reduced;
      a person who already spent it refuses the whole refund with `INSUFFICIENT_BALANCE`, and the matrimony row keeps retrying
      with backoff, logged) and returned to the sale's source (gateway clearing; for an offline fee the offline sales cash, so the
      collector holds that much less). A sale with refunds can no longer be reversed whole by an admin. A sale **never sent** to
      the ledger is not posted and then reversed: the refund is taken off the row (`refunded_amount`; posted for the rest, or
      `CANCELLED` when refunded in full). A sale already sent but not yet confirmed (`first_sent_at` set) is left alone until it is
      POSTED and then reversed, since the ledger may already hold it in full. A refund of a purchase made before the switch (no
      sale row) changes nothing. A refund in another currency than the sale is logged and not reversed.
    - **Fees confirmed only by Ops post a sale (owner decision 2026-11-09).** An onboarding fee the customer paid straight to the
      organization or team (bank transfer, UPI ...) and Ops confirmed on activation (`CustomerActivationService.activate` →
      `OfflinePaymentService.settle`, the "paid to the team" branch) is recorded as an OFFLINE sale under the same per-profile key
      `MATRIMONY:OFFLINE_SALE:<profileId>`, so a fee is never booked twice whether an agent collected it or Ops confirmed it. The
      confirming Ops user is its collector (the sale's `payerUserId`; Wallet lists the amount under them in the offline holdings
      until it is handed over), never a payee; the operator is resolved as for every sale (DIRECT: the organization only). A fee
      an agent collected is not booked again on confirmation. Confirmations made before this change are not back-posted: the
      Ops wallet replay covers agent collections only.
    - Rollout: Wallet first (its `POST /internal/sales` and `SYS_SALES` / `SYS_OFFLINE_SALES` accounts are already deployed), then
      Rider_FranchiseService with `FRANCHISE_SALESJOURNAL_ENABLED`, the organizations' matrimony commission plans (a company-run
      plan with no OWNER or AGENT line for DIRECT organizations), then matrimonial-api with `MATRIMONY_SALES_JOURNAL_ENABLED`
      (needs the UAM and franchise-service addresses and `RIDER_INTERNAL_SERVICE_TOKEN`). Off: nothing is recorded and the
      offline fee keeps `OFFLINE_COLLECTION` exactly as before.
    - Rollout of the refund reversal: Wallet first (`SALE_REFUND`, `POST /internal/sales/refunds`), then Rider_FranchiseService
      (`POST /internal/ledger/reversals`), then matrimonial-api. Nothing new to switch on: it follows `MATRIMONY_SALES_JOURNAL_ENABLED`
      and `FRANCHISE_SALESJOURNAL_ENABLED` (with the latter off the franchise service keeps the refund in its ledger only).
    - Not built: matrimony credit packs are retired (their endpoints answer 410), so the credit-pack path is ready but nothing
      calls it until they come back. **RealBoom wallet credit top-ups** bought through Rider_PaymentService stay `PURCHASE` journals
      (owner decision 2026-11-09 asked for a `SALE`; held back, see below).
  - **Wallet credit top-ups as a SALE: held back (2026-11-09).** The top-up (Rider_CustomerApp only → Rider_PaymentService
    `WalletTopupCreditService` → Wallet `POST /internal/purchases`, key `PURCHASE:<topupId>`) books `PURCHASE`: Dr
    `SYS_PURCHASE_CLEARING` / Cr the buyer's wallet, a spendable lot, no revenue. Spending those credits already books the revenue:
    `CONSUME` is Dr wallet / Cr `SYS_APP_REVENUE`, `HOLD_CAPTURE` likewise. A `SALE` with a PLATFORM (revenue) share at top-up
    would therefore count the same revenue **twice** (once at top-up, again at spending). A `SALE` cannot give the payer spendable
    credits today (its parties are PLATFORM, OWNER, AGENT, REFERRER, CUSTOMER_POOL, MEMBER_CASHBACK, PROVIDER, TAX). It would also
    bypass Wallet's `WALLET_PURCHASE_ENABLED` gate (off until the prepaid-instrument compliance decision, design Q1). Options for
    the owner: (a) keep `PURCHASE` for top-ups (revenue at spending, as now; recommended); (b) a `SALE` whose whole gross is a new
    `BUYER_CREDITS` party credited to the payer's wallet as a lot (a liability, no revenue: the same accounting as `PURCHASE`, only
    labelled a sale and routed through `SYS_SALES`; needs a Wallet party and the purchase gate applied to it); (c) revenue at top-up
    (a `SALE` with a PLATFORM share) **and** spending changed to move credits to a non-revenue account (`CONSUME` / `HOLD_CAPTURE`
    to e.g. `SYS_CREDITS_REDEEMED`) for credits bought this way, which needs per-lot accounting and affects every app. Nothing
    is changed until one is chosen.
  - Not yet: food orders do not post sales. A driver subscription fee does not exist anywhere in the platform yet (it is only an
    example name in franchise tests), so there is nothing to post until that feature is built.
  - Wallet's overview counts drivers' earnings in the total liability and shows their dues on their own
    (`driverEarningsOwed`, `driverDuesOwed`).
  - Amounts are `BigDecimal` in every new request and answer (numbers in JSON); the older Wallet endpoints still take text.
- **Part 4c (built): payouts from Wallet.** With `DRIVER_EARNINGS_WALLET_PAYOUTS` Rider_DriverEarningsService takes what is
  available from Wallet (`GET /internal/drivers/{id}/earnings`) and books each payout request there first (`DRIVER_PAYOUT`, keyed
  by the payout id, so never more than the earnings), giving it back (`DRIVER_PAYOUT_RETURN`) if the request cannot be stored.
  There is no payout completion or rejection flow in the platform yet; a rejected payout must be given back with a return.
  Needs `WALLET_SERVICE_URL` and `RIDER_INTERNAL_SERVICE_TOKEN` (added to its pipelines).
  - **Carrying the old balances over (built).** Before the switch, drivers' unspent wallet-ride earnings (`RIDE_EARNING` credits;
    grants and cashback stay spendable) move into `DRIVER_EARNINGS`, dues recovered first (`DRIVER_EARNINGS_TRANSFER`, keyed
    `earnings-transfer:<runId>:<driver>`). By hand per organization: `POST /api/v1/wallet/internal/drivers/earnings-transfers`; or
    the one-time job `WALLET_EARNINGS_TRANSFER_ENABLED` (off by default; run id `WALLET_EARNINGS_TRANSFER_RUN_ID`, default
    `initial`), which walks every organization's drivers once per pass under the `wallet-earnings-transfer` lease (one instance at a
    time), shares the endpoint's keys, stops on that instance after a pass with no failed driver and logs
    `wallet.earnings-transfer.complete`. Credits that arrive after a driver was moved stay spendable under the same run id, so
    turn on `RIDE_SALES_JOURNAL_ENABLED` first (wallet rides then pay drivers into earnings, no new `RIDE_EARNING` credits).
- **Part 4d: compare and retire.** Each event's Wallet journal is compared with its franchise ledger entries over a run
  period; then the franchise ledger stops being written and its screens read Wallet.
  - Built (the comparison): Rider_FranchiseService `GET /internal/ledger/sale-checks?tenantId&from&to` (service token) reads the
    ledger entries posted in the window (at most 1000; `truncated` says to narrow it) and Wallet's journals of the same event ids
    (`POST /api/v1/wallet/internal/sales/lookups`, 100 a call), and answers how many events match, are not in Wallet (still
    credited the old way, without a payment) or differ: request type, gross, or any share (party, person, amount), and a ledger
    event that was reversed but is still posted in Wallet. Up to 100 events that do not match are listed with their differences.
  - Not yet: retiring. Run the comparison daily over the trial period with the sales journal switches on; when it shows no
    differences for every organization, stop writing the ledger and point its screens at Wallet. A staff screen for the
    comparison needs a privilege.
- All behind switches, off by default. Existing spendable driver balances are not moved; how to carry them over is decided
  before the switch is turned on.

## 7. Privileges

Confirmed by the product owner and all in both `privilege.json` copies. The vote privileges were proposed as 1155 / 1156, but
those ids were taken meanwhile (admin agent endpoints), so they are 1157 / 1158. Granted to nobody but SUPER_ADMIN until an admin grants them.

| Id | Name | Operation | Method / path | Who needs it |
|---|---|---|---|---|
| 1153 | `ORGANIZATION_OPERATING_MODEL_READ` | READ | `GET /api/v1/uam/organizations/{id}/operating-model` | platform admins |
| 1154 | `ORGANIZATION_OPERATING_MODEL_UPDATE` | UPDATE | `PUT /api/v1/uam/organizations/{id}/operating-model` | platform admins |
| 1157 | `FRANCHISE_DEMAND_VOTE_CREATE` | CREATE | `POST /api/v1/franchise/demand-votes` | customer, driver, restaurant roles |
| 1158 | `FRANCHISE_DEMAND_SUMMARY_LIST` | LIST | `GET /api/v1/franchise/demand-votes/summary` | franchise admins |

## 8. Phases

1. Operating-model setting in UAM (section 3) and the internal read endpoint. **Built.** The sign-in `franchiseIds` switch to the
   model is **built behind `UAM_FRANCHISE_CLAIMS_BY_MODEL` (off)**, and a switch to DIRECT is handled by an admin closing the
   franchises, with a notice on the franchises list (section 9, item 3). Still to do (operations, no code): set existing franchise
   organizations to FRANCHISE or HYBRID, verify, then turn `UAM_FRANCHISE_CLAIMS_BY_MODEL` on.
2. Operator resolution and `AREA_NOT_SERVED` (section 4). **Built for rides** (franchise service, Config, Ride, customer app).
   Still to do: food orders (after food-delivery-platform gets organizations) and the operator on the completed-ride event.
3. Demand votes and the planning screen (section 5). **Built** with the customer app prompt. The threshold alert is built
   (configurable per organization, see section 9). Still to do: the prompt in the driver and matrimony apps.
4. Money rules for DIRECT and the single commission source (section 6), then the Wallet-only ledger. **Built for rides and the
   matrimony success fee, behind switches (off by default)** (slices 1-4, audited 2026-11-09): one split per ride, every ride sale
   in the ledger, driver earnings and dues in Wallet, one `SALE` journal per sale through `SYS_SALES[request type]` (rides, matrimony
   success fee as an offline sale with the handover screen), payouts from Wallet, the one-time earnings transfer (endpoint and
   job), the ledger-versus-Wallet comparison and its screen (privilege 1182), and matrimony's other sales (subscription and
   credit-pack purchases, the offline onboarding fee as an OFFLINE sale in place of `OFFLINE_COLLECTION`, fees only Ops confirmed,
   automatic reversal of refunded sales, no agent share on matrimony sales; owner decisions
   2026-11-09, `MATRIMONY_SALES_JOURNAL_ENABLED`, off). Still to do: the driver subscription fee does not exist yet (tracker R-13); food is out of scope
   (R-14); retiring the franchise ledger waits for the comparison (R-12).
5. Organization setup templates (DIRECT, FRANCHISE) and the remaining items of `FRANCHISE_NETWORK_DESIGN.md`. **Setup built as a
   checklist** (owner decision 2026-11-08: a checklist only, nothing is created or copied; the values stay in the commission
   plans, package templates and franchise plans each organization makes). `GET /api/v1/franchise/setup-checklist` (privilege
   1188 `FRANCHISE_SETUP_CHECKLIST_READ`) reads the model and the subscriptions from UAM and reports per subscribed application
   a commission plan in force (any model), and for FRANCHISE and HYBRID a package template and a franchise plan, plus whether
   places are loaded. Rider_Web → Access management → Setup checklist links each missing item to its screen.

Each phase ships with its privileges, translations in all 7 languages, screen audit keys, QA rows, tenant-isolation and
idempotency tests, and README / `SERVICE_BOUNDARIES.md` updates.

## 9. Open items

1. ~~Vote threshold default and who receives the alert~~: decided and built 2026-11-08. A place no franchise covers is
   reported once it has 25 votes for an application in 30 days, and not again for 30 days; the alert goes to the organization's
   support email. Each organization can change all four in Rider_ConfigService (`franchise.demandAlert.threshold`, `windowDays`,
   `repeatDays`, `recipients`; threshold 0 switches it off). The job is behind `FRANCHISE_DEMANDALERT_ENABLED` (off by default)
   and reads Config once `FRANCHISE_CONFIG_LIVE_ENABLED` is on. Only a place's own votes count (a district is not reported for
   its towns' votes), so one busy town does not also raise its district and state.
2. ~~Whether DIRECT organizations may also collect demand votes~~: they may (section 5).
3. ~~Whether a switch FRANCHISE → DIRECT closes the franchises automatically on the date or leaves that to an admin~~: decided
   2026-11-09, an admin closes them; nothing is closed automatically. The same holds for HYBRID → DIRECT. From the switch date
   new sales go to the organization (the resolvers of section 4 already decide that from the model). Built: the franchise list and
   detail answers of Rider_FranchiseService (`GET /api/v1/franchise`, `GET /api/v1/franchise/{id}`) carry
   `activeInDirectOrganization`, true on an ACTIVE franchise while the organization is DIRECT today. The model is read through
   the UAM internal operating-model lookup the setup checklist uses, kept 60 seconds per organization, and not asked at all when
   no franchise is active; when UAM cannot answer the flag is false and the list is still served. Rider_Web → Access management →
   Franchises shows a warning above the list when any franchise is flagged, asking the admin to close them with the existing
   Close action on each franchise's edit page (text in all 7 languages).

## 9a. Wallet apps follow UAM applications

Applications are owned by UAM. The wallet registers each active UAM application as a `wallet_app` under the SAME code, with no manual step (`WalletAppRegistrar`: scheduled sync under a scheduler lease, plus one lazy attempt when a request names a code with no row and no transaction is open). The wallet copies only the code and display name. New apps get `railcab.wallet.auto-register-apps.default-enabled/can-issue/can-consume` (all true by default; set the env vars `WALLET_AUTO_APPS_DEFAULT_*` to false to register them switched off, or `WALLET_AUTO_APPS_ENABLED=false` to stop auto-registration). An existing row is never modified.

## 10. Hybrid organization (built)

Approved by the product owner and built on 2026-11-08. A HYBRID organization has franchises in some places and runs the rest
itself. Per place: a place covered by an ACTIVE franchise (the existing `GET /api/v1/franchise/internal/operator` lookup) is
operated by that franchise; a place no franchise covers is operated by the organization, with no `RIDE_AREA_NOT_SERVED` and
no demand-vote prompt. That gives "hybrid per city or state" through franchise coverage, with no new per-city setting. Like
the other models it is off until an admin schedules it for an organization (and the operator choice itself stays behind
`RIDE_OPERATOR_ENABLED` and `FRANCHISE_OPERATING_MODEL_CHECK`, both off by default).

What already worked per place or per sale, and needed no change:

- **The operator is stored on every sale** (`operator_type` ORGANIZATION or FRANCHISE plus `operator_id`), not worked out
  later from the organization's model. Rides of both kinds sit in the same organization's history.
- **Coverage is per place.** `GET /api/v1/franchise/internal/operator` answers "which franchise covers this place".
- **Money rules are per scope.** A FRANCHISE plan wins over a CITY_VERTICAL plan, which wins over VERTICAL and PLATFORM plans.
  So a franchised city uses the franchise's plan and a company-run city uses the organization's plan, with no new rule type.
  The split is fixed per ride (section 6).
- **The model has a start date**, so switching an organization to HYBRID is one more scheduled change.

What was built:

1. **UAM** (`organization/operatingmodel`): `HYBRID` in `OperatingModel`; migration V38 widens the table's CHECK constraint
   (V36 is published and not edited). The schedule rule is "each change differs from the model in force before it", so any
   of DIRECT, FRANCHISE and HYBRID may follow any other. The internal lookup answers `HYBRID`. Services deployed before this
   treat any value they do not know as DIRECT, so they see a HYBRID organization as company-run, never as franchised.
2. **Ride** (`RideOperatorResolver`, the only place a booking's operator is decided): for HYBRID, a pickup city whose place a
   franchise covers goes to that franchise; a city no franchise covers, a city not linked to a place, or one outside the
   service areas goes to the organization. Outages follow the resolver's rule that a ride is never booked under a guessed
   operator: when Rider_FranchiseService cannot answer, or Config cannot resolve the pickup city, a HYBRID booking is refused
   with 503 exactly as a FRANCHISE one is. An outage cannot tell a covered place from an uncovered one, and booking it as
   ORGANIZATION would permanently take a franchised sale (and its commission) from its franchise. A UAM outage beyond the
   cached model refuses the booking for every model, as before.
3. **Matrimony** (`FranchiseModelGuard`): HYBRID allows the franchise features, as FRANCHISE does. A proposal already carries
   its franchise, so no place lookup is needed.
4. **Sign-in `franchiseIds`**: the model-based trigger (section 3, behind `UAM_FRANCHISE_CLAIMS_BY_MODEL`, off by default)
   checks "FRANCHISE or HYBRID today", so a HYBRID organization's members are looked up exactly as a FRANCHISE one's.
5. **Rider_Web**: the organization's "Operating model" section offers every model except the one in force before the new
   change (so HYBRID too), with a label and a one-line explanation of each model in all 7 languages.
6. Reports and the organization switcher show the operator of each sale, which they could already read.

Rule for new work: decide "who operates this sale" only in the resolver of each vertical, store the result on the sale, and
never branch on the organization's model anywhere else. A new vertical's resolver handles all three models, and treats an
unknown value as DIRECT.

## 11. Agent-led matrimony (built, off by default)

One code base serves both models. `MatrimonyEngagementPolicyResolver` (matrimonial-api) is the single place that turns the
organization's operating model into what a customer may do. Switch: `MATRIMONY_AGENT_LED_ENGAGEMENT_ENABLED` (off = today's
behaviour for every organization).

| Model | Customer |
|---|---|
| DIRECT | Self-service: sends interests, chats, unlocks contact details (unchanged). |
| FRANCHISE | Agent-led for every customer. A customer in no franchise is served by the organization's own staff. |
| HYBRID | Agent-led for a customer in a franchise, self-service for one the organization serves directly. |

Between two customers the stricter side wins: if either is agent-led, the pair is agent-led.

**Agent-led rules (enforced on the server):**
- Browse as today, but another customer's phone and email are never returned, whatever their privacy setting says. Contact reveal is never charged.
- "Send interest" becomes "Ask my agent": a `REQUESTED` proposal (`ProposalStage.REQUESTED`) is recorded for the agents. Nothing reaches the other customer. `POST /agent-requests`, `GET /agent-requests`, `GET /agent-requests/with/{profileId}`; `POST /interests` does the same and answers a PENDING interest so older apps keep working.
- Customers cannot message each other (`AGENT_LED_ENGAGEMENT`, 403).
- A customer can edit their profile but not full name, gender or date of birth (`PERSONAL_DETAILS_LOCKED`, 403).
- `GET /engagement-policy` tells the apps what to hide; it is only a hint.

**Agents mediate, not the head office.** A proposal can be between customers of two franchises (`franchise_proposals.franchise_b_id`);
each side's agent sees it and works their own customer. The organization (caller in no franchise) sees everything. A customer
served by the organization has a null franchise. The agent moves `REQUESTED -> SHARED` once both customers have consented to be shown, then the
existing stages (meeting, family talks, marriage fixed, both families confirm) apply.

**Commission:** not used for now (`successFeeAmount` stays 0, nothing is booked, and nothing is booked for a proposal with no franchise).
The ledger hook (`FranchiseCommissionService`) stays so the commission plan can be brought in later; how a future fee is split
between the two franchises is still to be decided.

**Agents reaching each other.**
- The agent who adds a customer is kept on the customer's referral (`Referral.agentUserId`). `CustomerAgentDirectory` reads it; a single proposal shows each customer's agent email and phone, so the other side's agent knows whom to call. A customer who signed up alone has none.
- An agent picks the other side of a cross-franchise proposal with `GET /agent/franchise/customers/lookup?query=` (privilege `MATRIMONY_FRANCHISE_CUSTOMER_LOOKUP_LIST`, id 1191): name, city, age, franchise, consent recorded, and the customer's agent; never the customer's phone or email.
- When a customer asks their agent: a push to the customer's own agent ("contact your customer") and one to the other customer's agent ("someone is interested"), plus an `AGENT_REQUEST` entry in the organization's ops notification feed (MySQL enum extended in V55; PostgreSQL needs no change).

**Sent requests and withdraw.** In an agent-led organization `GET /interests/sent` also lists the customer's requests in interest shape (PENDING while open, ACCEPTED when married, DECLINED when it ended; withdrawn ones are left out) and `DELETE /interests/{id}` withdraws one while it is still `REQUESTED`. After the agents have started, the customer is told to ask their agent (`INVALID_PROPOSAL`).
