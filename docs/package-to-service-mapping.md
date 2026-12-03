# Package → Service Mapping (precise reference)

Source: `Rider_BookingsAPI/src/main/java/com/rider/bookingsapi/**`. Companion to
`microservices-migration-plan.md` — this file is only the mapping, no rationale/phasing.
Package paths are relative to that root. "Split" rows mean the package is not a 1:1 move —
individual classes go to different services.

## Ride

| Package | Classes |
|---|---|
| `booking.model` | `RideRequest`, `RideStatus`, `RideLifecycleEntry`, `TripHistory`, `SosAlert` |
| `booking.statemachine` | `RideStateMachine`, `RideTransition` |
| `booking.event` | `RideLifecycleEvent`, `RideStatusChangedEvent` |
| `booking.controller` | `DriverBookingController`, `UserBookingController`, `RideLifecycleController`, `ScheduledRideController`, `SosController` |
| `booking.service` *(split — see below)* | `DriverRideService`, `UserBookingService`, `RideCancellationHelper`, `RideRequestFactory`, `RideLockService`, `RideStatusTransitionValidator`, `ScheduledRideService`, `RideLifecycleLogger`, `RideLifecycleEventBridge`, `SosService`, `SosEscalationScheduler`, `InvoiceService`, `DriverBookingService` |
| `booking.mapper` | `BookingDetailsMapper` |
| `booking.dto` | all (ride request/response DTOs) |
| `booking.persistence.*` for RideRequest/TripHistory/SosAlert | `RideRequestDocument`/`RideRequestEntity` + adapters, `TripHistoryDocument`/`Entity` + adapters, `SosAlertDocument`/`Entity` + adapters |
| `booking.repository` for RideRequest/TripHistory/SosAlert | `RideRequestRepositoryPort`, `TripHistoryRepositoryPort`, `SosAlertRepositoryPort` |
| `splitfare.*` | `SplitFareRequest`, `SplitParticipant`, `SplitFareService`, `SplitFareController`, persistence/dto |
| `feedback.*` | `DriverRatingFeedback`, persistence/repository/dto |

## Matching

| Package | Classes |
|---|---|
| `booking.service` *(split)* | `RideDispatchService`, `IRideDispatchService`, `PendingRideDispatchService`, `DriverAcceptanceRateService`, `DispatchProperties` |
| `station.*` | `StationQueue`, `StationQueueService`, persistence |
| `driveractivity.*` | `DriverRideRequestEvent`, persistence/repository/dto |

## Location

| Package | Classes |
|---|---|
| `geo.*` | `GeoIndex`, `RedisH3GeoIndex`, `H3CoreConfig`, `GeoIndexProperties`, `LocationFilterService`, `LocationFilterProperties`, `FilteredLocation` |
| `booking.service` *(split)* | `DriverLocationFlushService` |
| `shared.websocket` *(split)* | `DriverLocationMessage` |
| `maps.*` | `MapsService`, `IMapsService`, `MapsController`, `MapsProperties`, `GoogleMapsProperties`, `MapsWebClientConfig`, `maps.dto.*` |
| `maps.route.*` | `RouteProvider`, `AbstractRouteProvider`, `OsrmRouteProvider`, `GoogleRoutesRouteProvider`, `RouteMath`, `RouteProviderConfig` |

## Pricing

| Package | Classes |
|---|---|
| `booking.service` *(split)* | `FareCalculationService`, `SurgeService`, `FareQuoteService`, `FareQuoteProperties`, `PromoCodeService` |
| `booking.discount.*` | `DiscountStrategy`, `FlatDiscountStrategy`, `PercentageDiscountStrategy` |
| `booking.model` *(split)* | `FareConfig`, `PromoCode`, `PromoCodeUsage` |
| `booking.persistence.*` for FareConfig/PromoCode/PromoCodeUsage | corresponding Document/Entity + adapters |
| `booking.repository` for FareConfig/PromoCode/PromoCodeUsage | `FareConfigRepositoryPort`, `PromoCodeRepositoryPort`, `PromoCodeUsageRepositoryPort` |

## Payment

| Package | Classes |
|---|---|
| `wallet.*` | `WalletService`, `WalletTransaction`, controller/dto/persistence/repository — all of it |
| `booking.service` *(split)* | `CashPaymentService`, `DriverEarningsService`, `InvoiceService`\* |
| `booking.controller` *(split)* | `CashPaymentController` |
| `driver.model` *(split)* | `DriverPayment`, `DriverPayout`, `DriverSafetyDeposit` |
| `driver.persistence.*` / `driver.repository` for those three | corresponding Document/Entity + adapters, `DriverPaymentRepositoryPort`, `DriverPayoutRepositoryPort`, `DriverSafetyDepositRepositoryPort` |
| `corporate.*` | `CorporateAccount`, `CorporateEmployee`, persistence/dto |

\* `InvoiceService` is listed under both Ride and Payment above — pick one owner; it reads
`TripHistory` (Ride) and produces a payment-facing document (Payment). Recommend Payment.

## Notify

| Package | Classes |
|---|---|
| `shared.notification.*` | `FcmService`, `FcmConfig`, `FcmProperties`, `IRideNotificationService`, `DeviceTokenService`, `DeviceTokenController`, `DeadTokenCleanupListener`, `DeadFcmTokensEvent`, `notification.dto.*` |
| `shared.websocket` *(split)* | `DriverWebSocketController`, `UserWebSocketController`, `RideEventMessage`, `DriverAssignedMessage`, `NewRideMessage`, `RegisterMessage` |
| `shared.signaling.*` | `RideSignalingService`, `RideSignalingWebSocketHandler`, `SignalingMessage`, `SignalingWebSocketConfig` |
| `booking.event` *(split)* | `RideEventNotificationListener` |
| `booking.chat.*`\* | `RideChat`, `ChatService`, `CallController`, persistence |

\* `booking.chat.*` could instead go to Ride (it's ride-scoped data) — listed here because its
runtime shape (WebSocket push, no ride-state writes) matches Notify better. Pick one.

## Not part of the six — separate bounded contexts

| Target | Package | Classes |
|---|---|---|
| Identity/Auth | `auth.*` | `AuthController`, `auth.dto.*`, `auth.google.*` |
| Customer | `customer.*` | controller/dto/model/persistence/repository/service — all of it |
| Driver | `driver.*` *(minus the three Payment-owned models above)* | dto/model/persistence/repository/service |
| Driver (incentives) | `driver.incentive.*` | `DriverIncentive`, service, persistence/repository |
| Analytics | `analytics.*` | `AnalyticsEventRecord`, `AnalyticsStore`, `MongoAnalyticsStore`, `ClickHouseAnalyticsStore`, `AnalyticsStoreConfig`, `AnalyticsProperties`, `AnalyticsIndexInitializer`, `KafkaAnalyticsListener`, `RabbitAnalyticsListener`, `IAnalyticsEventRepository` |
| IRCTC | `irctc.*` | `irctc.config.*`, `irctc.dto.*` |

## Platform / shared-kernel — not a service, stays a shared library

| Package | Classes |
|---|---|
| `events.*` | `EventBusPublisher`, `EventBusPublisherConfig`, `EventBusProperties`, `KafkaEventBusPublisher`, `RabbitEventBusPublisher`, `RabbitEventsConfig` — the bus itself; every service depends on this |
| `shared.config` | cross-cutting `@Configuration` classes |
| `shared.exception` | `BookingException` and friends |
| `shared.otp` | `OtpGenerator` |
| `shared.aspect` | `@Idempotent` aspect |
| `shared.annotation` | `@Idempotent` |
| `shared.enums` | `VehicleType`, `PaymentStatus`, `AccountStatus`, etc. |
| `shared.dto` | `ResponseObject` and other cross-module response shapes |
| `shared.state` | (check contents — small, likely shared enums/constants) |
| `shared.storage` | S3/local profile-image storage abstraction — used by Customer/Driver only, not truly cross-cutting; could move to Customer or Driver instead of staying shared |
| `shared.client` | outbound HTTP client config |
| `security.*` | JWT filter chain, Spring Security config — becomes gateway-layer concern |
