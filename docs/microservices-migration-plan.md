# Rider_BookingsAPI → Microservices: Migration Reference

Status: planning reference, not yet started. Written against the `Rider_BookingsAPI` monolith
as of 2026-09. Re-read the "Current package inventory" section against the live codebase before
acting on this — package contents will drift.

## 1. Why this is easier than it looks today

Two things already done in this codebase make this migration much cheaper than a typical
"split the monolith" project:

1. **Every persisted entity already sits behind a port.** All 26 entities have a
   `XRepositoryPort` interface with a Mongo adapter and a JPA adapter
   (`<module>/repository/XRepositoryPort.java`, `<module>/persistence/mongo/...`,
   `<module>/persistence/jpa/...`), selected by `rider.persistence.provider`. This means no
   service method talks to Mongo or Postgres directly — it talks to an interface. When a module
   becomes its own service, its repository adapters and database move with it with **no service-
   layer code changes**, and the "one shared Mongo instance" question becomes "point each
   service's existing adapter config at its own database instead."
2. **There's already an event-bus abstraction that isn't Mongo/HTTP-shaped.** `EventBusPublisher`
   (`events/EventBusPublisher.java`) fans domain events out to RabbitMQ or Kafka today, purely
   for analytics. It is the natural backbone for real inter-service messaging once services
   split — the work is widening its usage, not inventing it.

Everything else below assumes you build on these two facts rather than re-architecting them.

## 2. Current package inventory (mapped to the six target services)

The user's target decomposition is **Ride, Matching, Location, Pricing, Payment, Notify**. Two
more bounded contexts fall out of the codebase whether or not they're named explicitly —
**Identity/Profile** (auth, customer, driver) and **Analytics** — see §2.7. Treat the six as the
first wave, not the whole picture.

### 2.1 Ride — the aggregate root / orchestrator

Owns the ride lifecycle state machine and is the system of record for a ride. Everything else is
either a collaborator Ride calls out to, or a fact-emitter Ride reacts to.

| Kind | Current location |
|---|---|
| Domain model | `booking/model/{RideRequest,RideStatus,RideLifecycleEntry,TripHistory,SosAlert}.java` |
| State machine | `booking/statemachine/{RideStateMachine,RideTransition}.java` |
| Core services | `booking/service/{DriverRideService,UserBookingService,RideCancellationHelper,RideRequestFactory,RideLockService,RideStatusTransitionValidator,ScheduledRideService,RideLifecycleLogger,RideLifecycleEventBridge,SosService,SosEscalationScheduler,InvoiceService,DriverBookingService}.java` |
| Controllers | `booking/controller/{DriverBookingController,UserBookingController,RideLifecycleController,ScheduledRideController,SosController}.java` |
| Events (produced) | `booking/event/{RideLifecycleEvent,RideStatusChangedEvent}.java` |
| Sub-features to fold in or spin out later | `splitfare/*` (bill-splitting on a ride), `feedback/*` (post-ride rating), `booking/chat/*` (in-trip chat — could also land in Notify/Realtime, see §2.6) |

**Why this is the anchor service**: `RideRequest.status` is the field every other candidate
service either reads or wants to write. Whoever owns the write path to that field owns the
service boundary. Put it here and make every other service's influence on ride state arrive
**only** via an event Ride consumes and reacts to — never a direct write from another service
into Ride's database.

### 2.2 Matching — dispatch and driver assignment

| Kind | Current location |
|---|---|
| Core services | `booking/service/{RideDispatchService,IRideDispatchService,PendingRideDispatchService,DriverAcceptanceRateService,DispatchProperties}.java` |
| Queue-based dispatch | `station/{StationQueue,StationQueueService}.java` (persistence in `station/persistence/`) |
| Offer/decline telemetry | `driveractivity/*` (`DriverRideRequestEvent` + its port/adapters) |

Matching currently **writes directly onto `RideRequest`** (`currentOfferedToDriverId`,
`currentOfferedDriverIds`, `currentOfferExpiresAt`, `declinedByDriverIds`, and ultimately
`status = DRIVER_ASSIGNED`). That's the sharpest edge in this whole decomposition — see §4.1.

Matching also needs a live view of "which drivers are online/eligible/nearby," which today comes
from `driver/service/DriverCacheService` (a read-through cache over the Driver profile store) and
`geo/GeoIndex` (nearby-driver search — logically Location's, see §2.3). Post-split, Matching
should hold a **read-only projection** of driver availability (kept fresh via events from Driver
and Location), not query their databases directly.

### 2.3 Location — geospatial state and routing

| Kind | Current location |
|---|---|
| H3 index + GPS ingestion | `geo/{GeoIndex,RedisH3GeoIndex,H3CoreConfig,GeoIndexProperties,LocationFilterService,LocationFilterProperties,FilteredLocation}.java` |
| Location flush job | `booking/service/DriverLocationFlushService.java` |
| Live location push | `shared/websocket/DriverLocationMessage.java` |
| Routing/ETA | `maps/{MapsService,IMapsService,MapsController,MapsProperties,GoogleMapsProperties,MapsWebClientConfig}.java`, `maps/route/{RouteProvider,AbstractRouteProvider,OsrmRouteProvider,GoogleRoutesRouteProvider,RouteMath,RouteProviderConfig}.java` |

This is close to a clean extraction already: the H3/Redis index and the OSRM/Google routing
abstraction don't own any Mongo-persisted aggregate — Redis geospatial state and stateless HTTP
calls to routing providers. The only coupling in is "driverId/rideId as an opaque string," which
is the easy kind.

### 2.4 Pricing — fare, surge, promo

| Kind | Current location |
|---|---|
| Core services | `booking/service/{FareCalculationService,SurgeService,FareQuoteService,FareQuoteProperties,PromoCodeService}.java` |
| Strategy pattern | `booking/discount/{DiscountStrategy,FlatDiscountStrategy,PercentageDiscountStrategy}.java` |
| Domain model | `booking/model/{FareConfig,PromoCode,PromoCodeUsage}.java` |

Already the most "pure function"-shaped module in the codebase: given ride distance/vehicle
type/time/promo code, return a fare. `FareQuoteService`'s JWT-signed quote-locking mechanism
(quote now, charge that exact price later within a TTL) is exactly the right shape for a service
boundary — it's already designed to be called once and trusted later without a live round-trip.

### 2.5 Payment — wallet, cash, payouts, invoicing

| Kind | Current location |
|---|---|
| Wallet | `wallet/{controller,service,model,dto,persistence,repository}/*` (`WalletService`, `WalletTransaction`) |
| Cash | `booking/service/CashPaymentService.java`, `booking/controller/CashPaymentController.java` |
| Driver payouts/earnings | `driver/model/{DriverPayment,DriverPayout,DriverSafetyDeposit}.java`, `booking/service/DriverEarningsService.java` |
| Invoicing | `booking/service/InvoiceService.java` |
| Corporate billing | `corporate/*` (`CorporateAccount`, `CorporateEmployee`) |
| Gateway integration | Razorpay client usage inside `WalletService` |

Highest blast-radius-if-wrong service to extract: money. Reuse the existing `@Idempotent`
annotation (`shared/annotation`) pattern for every cross-service payment call, and design refunds
as an explicit compensating event (`payment_refund_requested` → `payment_refunded` /
`payment_refund_failed`), never a synchronous call chain back into Ride.

### 2.6 Notify — push, WebSocket, realtime signaling

| Kind | Current location |
|---|---|
| FCM | `shared/notification/{FcmService,FcmConfig,FcmProperties,IRideNotificationService,DeviceTokenService,DeviceTokenController,DeadTokenCleanupListener,DeadFcmTokensEvent}.java` |
| STOMP/WebSocket | `shared/websocket/{DriverWebSocketController,UserWebSocketController,RideEventMessage,DriverAssignedMessage,NewRideMessage,RegisterMessage}.java` |
| Call signaling | `shared/signaling/{RideSignalingService,RideSignalingWebSocketHandler,SignalingMessage,SignalingWebSocketConfig}.java` |
| The glue that turns Ride/Matching events into pushes | `booking/event/RideEventNotificationListener.java` — **this whole class moves to Notify** |
| In-trip chat (candidate) | `booking/chat/{RideChat,ChatService,CallController}.java` — realtime-shaped, arguably belongs here rather than in Ride |

Notify is the safest first extraction: it owns no aggregate any other service needs to read, and
every trigger into it is already expressed as a domain event
(`RideLifecycleEvent`/`RideStatusChangedEvent`). See Phase 1 in §5.

### 2.7 Not in the six, but real bounded contexts already

Call these out explicitly so nobody assumes "6 services" is the finish line:

- **Identity/Auth** — `auth/*` (JWT, Google sign-in for both rider types). Every other service
  needs to verify a caller's identity; this becomes the token issuer everyone trusts.
- **Customer** — `customer/*` (profile, KYC-lite, saved places, trusted contacts, search history,
  emergency contacts, wallet-balance-adjacent fields living on the Customer aggregate today).
- **Driver** — `driver/*`, `driver/incentive/*` (profile, bank details, KYC docs, incentives,
  online/offline status). Matching and Location both need a live read of "is this driver
  eligible/online" — that's a projection sourced from here, not a foreign-key join.
- **Analytics** — `analytics/*`. Already has its own provider abstraction
  (`AnalyticsStore`, Mongo/ClickHouse) independent of `rider.persistence.provider` — this one is
  nearly a service already; it just needs its own deployable unit and topic subscriptions instead
  of an in-process bean.
- **IRCTC / train integration** — `irctc/*`. Unrelated bounded context bolted onto this API opportunistically. Candidate for its own service regardless of how the cab-booking split goes, or for removal if the mocked implementation was never being extended toward a real API.

## 3. Target architecture shape

```
                        ┌─────────────┐
   Flutter apps ───────▶│  Gateway /  │
  (Customer, Driver)    │  BFF        │
                        └──────┬──────┘
                               │ sync (REST/gRPC) — request/response only
              ┌────────────────┼────────────────────────┐
              ▼                ▼                         ▼
        ┌──────────┐    ┌────────────┐            ┌────────────┐
        │  Ride    │◀──▶│  Matching  │            │  Pricing   │
        │ (owns    │    │ (owns      │            │ (stateless │
        │  status) │    │  offers)   │            │  quote svc)│
        └────┬─────┘    └─────┬──────┘            └────────────┘
             │                │
             │  async events (Kafka/Rabbit — EventBusPublisher, widened)
             ▼                ▼
        ┌────────────────────────────────────────────────────────┐
        │                    Event bus (topics)                   │
        │ ride.created / ride.status_changed / offer.* / loc.*    │
        │ payment.* / driver.* / customer.*                       │
        └───┬──────────┬───────────┬────────────┬────────────────┘
            ▼          ▼           ▼            ▼
      ┌──────────┐ ┌────────┐ ┌─────────┐ ┌───────────┐
      │ Location │ │ Notify │ │ Payment │ │ Analytics │  ...+ Identity, Customer, Driver
      └──────────┘ └────────┘ └─────────┘ └───────────┘
```

Rules of thumb baked into that diagram:
- **Sync calls only for a request that needs an answer right now** (Ride asking Matching "who's
  nearby", Ride asking Pricing "what's the fare"). Everything else — status propagation, location
  updates, notification triggers — is a published event, consumed independently.
- **No service reads another service's database.** Not even for a "quick join." If Matching needs
  driver-online-status, it subscribes to a `driver.status_changed` event and keeps its own
  projection, or calls Driver's API — it never opens a connection to Driver's Mongo/Postgres.
- **The gateway is where the Flutter apps' existing single base URL
  (`server.servlet.context-path=/api/v1`) survives the transition** — see §6.

## 4. The hard parts — read these before starting

### 4.1 `RideRequest` is a shared-write aggregate today, and that has to stop

Right now `RideDispatchService` (Matching) and `DriverRideService` (Ride) both call
`rideRequestRepository.save(ride)` on the same document. That's fine inside one process; it's the
first thing that breaks in two.

**Fix pattern**: Matching stops writing to `RideRequest` directly. Instead:
1. Ride publishes `ride.created` (already does, as `RideLifecycleEvent.rideCreated`).
2. Matching consumes it, runs the dispatch loop entirely in its **own** store (an `Offer`
   aggregate: `rideId`, `candidateDriverIds`, `expiresAt`, `declinedDriverIds` — this is
   substantially what `RideRequest`'s offer fields already are, just relocated).
3. When a driver accepts, Matching publishes `driver.offer_accepted { rideId, driverId, otp }`.
4. Ride consumes that event and is the **only** thing that ever calls
   `ride.setStatus(DRIVER_ASSIGNED)` and saves.

This is a bigger change than it sounds, because `RideRequestRepositoryPort` currently exposes
`currentOfferedToDriverId`/`currentOfferedDriverIds`/`currentOfferExpiresAt`/
`declinedByDriverIds` as first-class fields other code reads (e.g.
`CustomerController`'s active-ride checks, `DriverRideService.getPendingOffer`). Budget time to
find every reader of those fields and decide whether it becomes an event subscriber or an API
call to Matching.

### 4.2 The state machine (`RideStateMachine`) has to move with Ride, not get copied

`RideStateMachine` is deliberately the single source of truth for legal transitions
(`booking/statemachine/RideStateMachine.java`'s own doc comment says so). Every other service —
Matching included — currently calls into it indirectly through `RideStatusTransitionValidator`.
Post-split, **only Ride may validate/execute a status transition**. Matching, Payment, etc. ask
for a transition by publishing an event; Ride decides whether it's legal and does it. Do not
duplicate the state machine into Matching "for convenience" — that's how two services disagree
about what state a ride is in.

### 4.3 Idempotency across a network boundary is not the same problem `@Idempotent` solves today

`shared/annotation`'s `@Idempotent` aspect dedupes retried HTTP requests to a single Spring Boot
process today. Once Matching→Ride and Payment→Ride become network calls (or async events with
at-least-once delivery, which Kafka/Rabbit both are), you need:
- Idempotency keys carried through **event payloads**, not just HTTP headers.
- Consumers that dedupe on `(rideId, eventType, idempotencyKey)` before acting — a small table or
  Redis set per consuming service, checked before applying an event's effect.
- This is required reading before Phase 4/5 in §5 — payment and matching are exactly where
  duplicate delivery causes real damage (double-charge, double-assign).

### 4.4 Fan-out consistency: `TripHistory`, `DriverRideRequestEvent`, and analytics all get written from multiple triggers today

`TripHistory.status` is set from three different services today (`DriverRideService` on accept,
start, and end). Decide up front: does `TripHistory` become Ride-owned with other services
reading it via events (recommended), or does it become its own small "trip ledger" service that
every other service writes into via events (more work, more correct if you expect it to outlive
Ride's schema churn)? Either is defensible; **picking neither and leaving multi-writer as-is is
the one wrong answer**.

## 5. Suggested extraction order (safest/highest-value first)

Do **not** attempt a big-bang split. Each phase below should ship independently and run in
production before starting the next one.

### Phase 0 — Modularize in place (no new processes yet)
- Split the Gradle build into modules that mirror the target services (`:ride`, `:matching`,
  `:location`, `:pricing`, `:payment`, `:notify`, `:platform-shared`), each depending only on
  `:platform-shared` and its own persistence adapters — not on each other's internals.
- Enforce it with `ArchUnit` or Gradle's `dependencies { }` visibility rules so a compile failure
  catches a stray cross-module import, not a code review.
- This alone forces every hidden coupling in §4 to surface as a build error before you've spent a
  single hour on network infrastructure.

### Phase 1 — Extract Notify
Lowest risk: owns no aggregate anyone reads, every trigger is already an event
(`RideLifecycleEvent`/`RideStatusChangedEvent`). Move `RideEventNotificationListener`,
`FcmService`, the WebSocket controllers, and signaling wholesale. Replace the in-process
`@EventListener`/`@TransactionalEventListener` wiring with real Kafka/Rabbit consumers subscribed
to topics the monolith now also publishes to via the widened `EventBusPublisher`. This phase
proves the event-bus-as-integration-backbone pattern end-to-end before anything with real data
ownership depends on it.

### Phase 2 — Extract Location
Self-contained: Redis H3 index + GPS ingestion + stateless routing-provider calls. Minimal
coupling in (`driverId`/`rideId` as opaque strings), minimal coupling out (publishes
`driver.location_updated`, serves ETA/route queries synchronously). Good second phase because it
validates a **synchronous** cross-service call pattern (Ride/Matching asking Location for ETA)
without touching money or ride state.

### Phase 3 — Extract Pricing
Nearly a pure function today. Extract as a synchronous quote service: Ride/UserBookingService
calls Pricing for a signed fare quote (the JWT quote-locking mechanism already in
`FareQuoteService` needs no redesign — it was already built to be called once and trusted later).
`PromoCodeService`'s atomic increment (`incrementUsedCount`) moves with it.

### Phase 4 — Extract Payment
Highest financial risk, so do it after the team has proven the idempotency/event patterns on two
lower-stakes services. Design refunds and payouts as explicit sagas (§4.3). Corporate billing
(`corporate/*`) moves here too since it's fundamentally a billing concern.

### Phase 5 — Extract Matching
Do this last among the "hard" ones — it has the deepest coupling into Ride (§4.1) and depends on
Location (Phase 2) already being a stable API for nearby-driver queries. This phase is really
"finish the `RideRequest` shared-write fix from §4.1," with the dispatch loop's new home being the
proof that the fix works.

### Phase 6 — What's left is Ride
By this point `booking/service` should contain only lifecycle orchestration, the state machine,
cancellation, and SOS — everything else has moved out. This is the point where "Ride" stops being
"the monolith with some things removed" and becomes an actual bounded service with a clean API
surface, at which point extracting Identity/Customer/Driver/Analytics (§2.7) — which were never
tightly coupled to ride state in the first place — becomes the easy remaining work.

## 6. What has to exist before any of this ships

- **API gateway / BFF**, so `Rider_CustomerApp` and `Rider_DriverApp` keep calling one base URL
  (`/api/v1`) while requests get routed to whichever service now owns that endpoint. Cheapest
  version: keep the monolith's controllers alive as thin proxies during the transition (classic
  strangler-fig at the routing layer) rather than making the Flutter apps multi-target from day
  one.
- **Widened `EventBusPublisher` usage.** Today it's a one-way fan-out to analytics. It needs to
  become the thing every extracted service actually subscribes to — which means defining real
  topic/schema ownership (§7) before Phase 1, not during it.
- **Per-service `rider.persistence.provider` config**, reusing exactly the mechanism built this
  session. Cheapest rollout: every extracted service starts on Mongo (same physical cluster,
  service-owned collections) so the *process* split ships without also forcing a *database*
  migration; move to dedicated databases (Postgres via the already-built JPA adapters, or
  Mongo-per-service) opportunistically per service afterward.
- **Distributed tracing** (a request ID that survives Ride → Matching → Location → back to Ride)
  before Phase 5 — debugging a multi-hop dispatch failure without one is miserable.
- **ShedLock's distributed-lock guarantee still needs to hold** — `PendingRideDispatchService`'s
  scheduled jobs rely on it today to run on exactly one instance. Once Matching is its own
  deployment with N replicas, confirm the ShedLock backing store (currently Mongo-based) is
  reachable from wherever Matching's replicas run, or swap to a lock provider that fits the new
  topology.

## 7. Event catalog to define before Phase 1 (starter list, not exhaustive)

Define these as versioned schemas (even just committed JSON Schema / Avro files in
`:platform-shared`) before the first service extraction, so producers and consumers built in
different phases don't silently drift.

| Topic | Producer | Key consumers |
|---|---|---|
| `ride.created` | Ride | Matching, Analytics |
| `ride.status_changed` | Ride | Notify, Analytics, Payment (on `COMPLETED`) |
| `ride.cancelled` | Ride | Matching (stop dispatching), Notify, Payment (refund check) |
| `offer.sent` / `offer.expired` / `offer.declined` | Matching | Analytics, Ride (only for the terminal "assigned" case, see §4.1) |
| `driver.offer_accepted` | Matching | Ride (the one write path into `DRIVER_ASSIGNED`) |
| `driver.location_updated` | Location | Matching (dispatch ranking), Notify (live tracking push) |
| `driver.status_changed` (online/offline/active) | Driver | Matching, Location |
| `payment.captured` / `payment.failed` / `payment.refunded` | Payment | Ride, Notify, Analytics |
| `fare.quoted` | Pricing | Ride (consumed synchronously as the call response; published mainly for Analytics) |

## 8. Testing/rollback strategy per extraction

- **Contract tests** at each service boundary (consumer-driven, e.g. Pact) so Phase *N+1* can't
  silently break an event schema Phase *N* already shipped a consumer for.
- **Shadow traffic** before cutover: run the new service consuming real production events
  read-only, diff its decisions against the monolith's for a week, before it's given write
  authority over anything.
- **Feature-flag the routing layer**, not the business logic — the gateway from §6 should be able
  to send a given ride's traffic to "monolith path" or "new service path" per request, so a bad
  extraction is a config flip, not a redeploy-and-pray.
- **Keep the monolith's code path alive and dark until the new service has run in production for
  a full billing cycle** (payment) or a full week of peak-hour dispatch (matching) — don't delete
  the old implementation on the same PR that ships the new one.
