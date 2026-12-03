# Driver franchise, subscription and payment collection: plan (2026-11)

Branch `feat/driver-franchise-subscription`. Built by five parallel streams (A–E) in their own worktrees and merged here.
Rules of CLAUDE.md apply to all of them (privileges, organizations, i18n in 7 languages, coverage, audit, clean architecture,
service boundaries, `ResilientCaller` for service-to-service calls).

## 1. Decisions (taken with the product owner)

| # | Decision |
|---|---|
| D1 | A driver belongs to one **organization** and, in a franchise-model organization, optionally one **franchise**. The link lives in `Rider_FranchiseService` as a `franchise_member` row with `member_type = 'DRIVER'`. A driver with no franchise is company-run. |
| D2 | **Self-registration** in the Driver app: pick **city → franchise** from the active franchises of that city, or "Company-run". **A franchise owner** onboards a driver straight into their own franchise (organization and franchise preset, not editable). Staff (AdminWeb) choose organization and franchise. Drivers never land in `default` by accident: the submission carries the organization. |
| D3 | **UPI id** is asked during onboarding (optional field, validated like the profile's), stored in the driver's payout account (`Rider_DispatchService`, `driver_payout_accounts.upi_id`). |
| D4 | **Vehicle types** in driver onboarding and in the customer app come from the Config catalogue (`config_vehicle_type`, `active` only, tenant/city overrides) through `GET /api/v1/config/public/vehicle-types`. The customer app shows the **seat capacity** (`passengerCapacity`) on each vehicle card and in its detail when tapped. |
| D5 | **Driver subscription**: plans per organization (optionally per franchise) with a period **DAILY / WEEKLY / MONTHLY**, a price (default ₹100 per day) and a **cashback percentage** (default 50%). The driver picks a plan; it **auto-renews** at the end of each period. |
| D6 | The subscription is **paid from the driver's ride earnings** (`DRIVER_EARNINGS`); what earnings cannot cover becomes **dues** (`DRIVER_DUES`) recovered from later rides, like cash-ride commission. |
| D7 | **Cashback**: the next day (Asia/Kolkata calendar day after the charge), `cashback %` of the price is credited back to the driver's `DRIVER_EARNINGS`, **paid by the platform** (a platform promotion account in Wallet), so it is available to pay the next renewal. Idempotent per charge. |
| D8 | The subscription money (event `DRIVER_SUBSCRIPTION`, vertical `BESTRIDE_RIDER_APP`) is split by the **commission plan for that event**: **franchise owner and platform only** (OWNER + PLATFORM lines). A company-run driver's subscription goes wholly to the platform. |
| D9 | **Ride fare** (event `RIDE_COMPLETED`): in a franchise-model organization the plan is chosen by **the driver's franchise** (not the pickup point's), and the default franchise ride plan is **PROVIDER 100%**: the whole fare goes to the driver's `DRIVER_EARNINGS`. Wallet rides debit the rider's wallet; cash/UPI rides are kept by the driver (nothing to move, the sale is still journaled). |
| D10 | Commission plans may carry an **event type at every scope** (franchise, linked named plan, city, vertical), so one franchise can have a ride plan and a subscription plan side by side. |
| D11 | **No active subscription ⇒ the driver cannot go online** (only when the organization has an active driver subscription plan; organizations without plans are unaffected). Reminder notification before expiry; an auto-renew that fails because dues exceed the limit (default ₹300, per organization) blocks going online until dues are paid. |
| D12 | **Cash and UPI are both "pay the driver directly"**: the customer app's UPI option no longer opens the gateway; the ride is a direct-collection ride. At the end the **driver app shows its UPI QR for both**, the customer app shows "Pay ₹X to <driver>" (a `upi://pay` link) for UPI, and the driver taps **Payment received** (cash or UPI). Card stays on the gateway; Wallet stays the wallet. |
| D13 | **Every payment updates the accounts**: a direct collection creates a Payment record (`Rider_PaymentService`, method CASH or UPI_DIRECT, status CAPTURED) and the ride's sale carries the collection channel to the ledger and the Wallet journal metadata. |
| D14 | New privileges are granted to SUPER_ADMIN only; the hand-over lists them per role. |

## 2. Ownership (service boundaries)

- Franchise: driver↔franchise membership, franchise list per city, subscription plans and driver subscriptions, their charge and cashback scheduling, commission plans per event, plan choice by the driver's franchise.
- Wallet: the money only: the EARNINGS-source charge (earnings then dues), the platform-funded cashback credit, journals. No subscription logic.
- Dispatch: the driver profile and payout account (UPI), the **go-online gate** (asks Franchise, cached, fail-open only when Franchise is unreachable for a driver whose last known state was active).
- Onboarding: the submission carries organization and franchise; on approval it provisions the UAM login in that organization, the Dispatch profile with the tenant and the Franchise DRIVER membership.
- Ride: direct collection for CASH and UPI; payment record request; channel on the sale posting; driver id on the split request.
- Payment: records direct collections.
- Config: the vehicle-type catalogue (already exists).
No call cycles: Franchise → Wallet, Dispatch → Franchise, Ride → Franchise/Payment/Wallet, Onboarding → UAM/Dispatch/Franchise. Franchise never calls Dispatch, Onboarding or Ride.

## 3. Build contract (reserved; never reuse)

| Stream | Scope | Privilege ids | Migrations |
|---|---|---|---|
| A | Driver organization + franchise at onboarding (D1–D3), owner onboarding, Franchise DRIVER membership + city franchise list + driver's franchise lookup | 1258–1265 | Franchise V30, Onboarding V10, Dispatch V13, UAM V41 |
| B | Subscription (D5–D8, D11): plans, subscribe/renew/auto-renew, charge, cashback, go-online gate, screens | 1266–1277 | Franchise V32, Wallet V23, Dispatch V14 |
| C | Commission per event at every scope (D10), `DRIVER_SUBSCRIPTION` event type, plan by driver's franchise (D9), default plans | 1278–1281 | Franchise V31, Ride V22 |
| D | Direct collection cash/UPI with QR (D12–D13) | 1282–1287 | Ride V21, Payment V27, Wallet V24 |
| E | Vehicle types from Config + capacity (D4) | 1288–1289 | Onboarding V11, Config V13 |

Shared names (all streams use exactly these):
- `FranchiseConstants.MEMBER_TYPE_DRIVER = "DRIVER"` (franchise_member.member_type).
- Event types: `DRIVER_SUBSCRIPTION` (vertical `BESTRIDE_RIDER_APP`, not location based). Cashback is not a commission event; its Wallet journal type is `PROMOTION_CREDIT`, reference `DRIVER_SUBSCRIPTION_CASHBACK`.
- Wallet sale source `EARNINGS` (payer = the driver: debits `DRIVER_EARNINGS`, the remainder to `DRIVER_DUES`).
- Event ids: charge `driver-subscription:<subscriptionId>:<periodStart yyyy-MM-dd>`, cashback `driver-subscription-cashback:<same>`.
- Franchise internal: `GET /internal/drivers/{userId}/franchise?tenantId=` (A), `GET /internal/drivers/{userId}/subscription-status?tenantId=` (B: `{required, active, validUntil, blockedReason}`).
- Ride payment methods: `Cash`, `UPI` (direct, new meaning), `Card`, `Wallet`; collection channel `CASH | UPI` on the sale posting `payment.channel`.

Each stream commits on its own branch, adds its privileges to both `privilege.json` copies (byte-identical), and does not touch another stream's scope. Merge order: C, A, E, B, D.

## 4. Stream C notes (commission per event, plan by the driver's franchise, default plans)

- **Precedence** (`RuleScope.precedence` + `RuleResolver`): the levels keep their order; at every level that names the vertical the row
  for the posting's event type comes right before the row without one: franchise+vertical+event, franchise+vertical, franchise (any
  vertical), linked named plan+event, linked named plan, city+event, city, place type in the country+event, place type in the country,
  place type anywhere+event, place type anywhere, `EVENT_TYPE_VERTICAL`, vertical, platform. VERTICAL and PLATFORM rows never carry an
  event type; an event type always needs a vertical (Franchise V31 constraint). So a franchise's own plan for every event still beats
  an organization-wide event plan; a franchise that needs a different subscription split gets its own `FRANCHISE + DRIVER_SUBSCRIPTION` row.
- **Driver's franchise** (D9): sale split (`/internal/sales/splits`, new `providerUserId`) and ledger posting (`/internal/ledger/postings`)
  use the franchise of the provider's ACTIVE `franchise_member` row with `member_type = 'DRIVER'` for the sale's application, in the
  same organization, on an ACTIVE franchise, for the plan and for OWNER; otherwise the franchise the caller named (pickup operator). Ride
  sends the driver and `RIDE_COMPLETED` on the split request. Stream A's DRIVER rows must use the ride app's application code
  (`BESTRIDE_RIDER_APP`).
- **Default plans**: an admin action, not a migration seed, so no organization gets plans silently:
  `POST /api/v1/franchise/commission-plans/defaults` (privilege `COMMISSION_PLAN_DEFAULTS_CREATE`, 1278; AdminWeb "Apply default plans"
  on the commission plans screen). Creates what is missing, as ordinary editable plans: the ride app's `DRIVER_SUBSCRIPTION` plan at
  `EVENT_TYPE_VERTICAL` (platform 100%, for company-run drivers: a company-run sale cannot pay an OWNER share), the ride app's
  `RIDE_COMPLETED` plan at `EVENT_TYPE_VERTICAL` (driver `rideProviderBp`, default 100%, platform the rest; for company-run drivers and
  drivers not linked to a franchise, whose wallet rides otherwise find no plan and stay `PAYMENT_PENDING`; skipped when the organization
  has its own ride-app plan for every event at `VERTICAL`), and per ACTIVE franchise of
  the ride app `FRANCHISE + RIDE_COMPLETED` (driver 100%, skipped when the franchise has its own plan for every event) and
  `FRANCHISE + DRIVER_SUBSCRIPTION` (owner 50%, platform 50%). Optional inputs: `effectiveFrom`, `rideProviderBp`, `subscriptionOwnerBp`.
  Repeat it after opening new franchises.
