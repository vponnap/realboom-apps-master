# Best Purchase: `PURCHASE_COMPLETED` event contract

Status: contract only, 2026-11-09 (docs/FRANCHISE_PLAN.md, step 12). **No Best Purchase (e-commerce) service exists in the repo yet.**
This file fixes what that service must send to the franchise ledger when it is built, so it plugs in like Best Ride
(`RIDE_COMPLETED`), Pasupu Kumkuma (matrimony sales) and Royal Food (`FOOD_ORDER_DELIVERED`, see
`food-delivery-platform/README.md`, "Franchise sales journal"). No code, privilege or migration is added by this document.

## 1. Rule

Best Purchase computes **no commission and keeps no balance**. For every completed purchase it posts one business event to
Rider_FranchiseService, which shares the gross by the commission plan in force (platform, franchise owner, agent, referrer,
seller, tax) and books every share in Rider_WalletService as one journal. Money has one writer (Wallet), splits have one
owner (Franchise) — see `docs/SERVICE_BOUNDARIES.md`.

## 2. Call

`POST /api/v1/franchise/internal/ledger/postings` (internal: service token only, blocked at the gateway for external callers).

Headers:

| Header | Value |
|---|---|
| `X-Rider-Service-Token` | the shared internal service token (`RIDER_INTERNAL_SERVICE_TOKEN`) |
| `Idempotency-Key` | the `eventId` |
| `X-Correlation-ID` | the request's correlation id (forwarded) |

Body:

| Field | Required | Value for Best Purchase |
|---|---|---|
| `tenantId` | yes | the organization of the purchase, from the buyer's token (`tenantId` claim), never a default |
| `franchiseId` | no | omit; the franchise service resolves it from the place (city / delivery point) |
| `eventId` | yes | `purchase-completed:<orderId>` — stable, never reused; the ledger stores it once |
| `eventType` | yes | `PURCHASE_COMPLETED` (seeded in the franchise event catalogue, step 5) |
| `vertical` | yes | the Best Purchase application code in UAM's `ApplicationCatalogue` (to be registered with the service; none exists today) |
| `gross` | yes | `{ "code": "INR", "value": 1499.00 }` — what the buyer paid for the order (BigDecimal, scale 2; after discounts, including tax and delivery charges) |
| `occurredOn` | yes | ISO day (`YYYY-MM-DD`) the purchase completed, in the organization's time zone |
| `providerUserId` | when known | the seller's platform (UAM) user id — gets the PROVIDER share; required for `CASH` |
| `cityCode` | when known | the delivery city code (the code franchise plans are scoped by) |
| `customerUserId` | yes | the buyer's platform user id, so the franchise service attributes the agent and referrer (step 6) |
| `agentUserId`, `referrerUserId` | no | only for an explicit, caller-known attribution; normally left to the franchise service |
| `payment` | yes | `{ "source": "WALLET" \| "GATEWAY" \| "CASH", "payerUserId": "<buyer, only for WALLET>" }` |

Example:

```json
{
  "tenantId": "default",
  "eventId": "purchase-completed:ord_8812",
  "eventType": "PURCHASE_COMPLETED",
  "vertical": "<BEST_PURCHASE_APP_CODE>",
  "gross": { "code": "INR", "value": 1499.00 },
  "occurredOn": "2026-11-09",
  "providerUserId": "seller-uam-id",
  "cityCode": "HYDERABAD",
  "customerUserId": "buyer-uam-id",
  "payment": { "source": "GATEWAY" }
}
```

## 3. When to post

- **Completed** means delivered (or picked up) **and** paid: gateway payment captured (Rider_PaymentService), wallet payment
  taken, or cash on delivery collected. A purchase that is still returnable is still posted on completion; a later return is a
  reversal (section 5), not a reason to hold the sale.
- Cancelled before completion: nothing is posted.

## 4. Answer handling (same as Ride, matrimony and Royal Food)

| Answer | Meaning | What Best Purchase does |
|---|---|---|
| 200, `responseObject.wallet = SALE_BOOKED` | every share booked in Wallet (now, or before under the same `eventId`) | mark the sale booked; never send again |
| 200, any other `wallet` (`SALES_JOURNAL_DISABLED`, `SALE_REVERSED`, `ORGANIZATION_SALE`, `CREDITED`, …) | not booked as a sale journal; with `payment` sent only `SALE_BOOKED` counts | keep it pending, retry with backoff |
| 409 with `SALE_REFUSED` | Wallet refused the payment (buyer cannot pay, wallet frozen) | retry with backoff; alert after the attempt limit |
| 400 / 404 / 409 / 422 | a refusal about the sale (no plan or franchise yet, invalid) | retry with backoff (a plan created later books it) |
| 401 / 403 / 5xx / timeout | outage or token problem | `DownstreamUnavailableException`; retry with backoff, stop the current run |

Reliability requirements:

- **Outbox.** Record the sale in the service's own outbox table in the same transaction that marks the order completed; a
  poller posts due rows oldest first, claims each atomically (safe on several instances), backs off exponentially (for example
  1 min doubling to 6 h) and parks a row after a fixed number of attempts for an operator. Nothing is posted from the request
  thread.
- **Idempotency.** The `eventId` is the key end to end (franchise ledger and Wallet), so a repeat after a timeout books nothing
  twice.
- **Calls** go through `Rider_ResilientClient` (`ResilientCaller`, `Idempotency.SAFE`) with explicit timeouts.
- **Flag.** A `best-purchase.sales-journal.enabled` switch, off by default, until the franchise plans for the vertical exist.

## 5. Returns and refunds

A refunded purchase (full or partial) posts `POST /api/v1/franchise/internal/ledger/reversals` with
`{tenantId, eventId: "purchase-completed:<orderId>", refundEventId: "purchase-refunded:<refundId>", vertical, amount: {code, value}}`.
The franchise service gives back every share in proportion and books one Wallet `SALE_REFUND` journal; it is idempotent on
`refundEventId`. `409 SALE_REFUSED` (a party already spent their share) is retried later the same way.

## 6. Before the service is built

- Register the application code in UAM's `ApplicationCatalogue` and the `PURCHASE_COMPLETED` event type in the franchise event
  catalogue (location-based: yes).
- Create the organization's commission plan for the vertical in the franchise admin (Rider_AdminWeb → franchise rules).
- Add a row to `docs/SERVICE_BOUNDARIES.md` for the new service (owns orders and catalogue; does not own money, splits,
  identity) and its gateway routes and privileges in `privilege.json`.
