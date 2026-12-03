# Ride flow fixes and new ride features (November 2026)

Status: in development, 2026-11-08. This file is the **shared contract** for the work: every service and app builds
against the names below, so the pieces connect without guessing. Change a name here first, then in the code.

## 1. What is being fixed and built

| # | Problem / feature | Root cause | Owner of the fix |
|---|---|---|---|
| B1 | Driver app: no navigation to pickup before OTP; pickup nav appears only after OTP | Pre-OTP screen `trip_details_screen.dart` has no map or nav; pickup nav lives on the post-OTP `live_trip_screen.dart` | Rider_DriverApp |
| B2 | Refresh token fails in both apps | Session wiped even when refresh succeeded but the retried call failed; auth state not told; driver background isolate never refreshes; socket reconnects with expired token; UAM has no rotation grace window | both apps + Rider_UAM |
| B3 | WhatsApp live-location share fails | Config `ride.share.baseUrl` is empty, Ride answers 503 `RIDE_SHARE_NOT_CONFIGURED` | Ops config (no code), app shows a clear message |
| B4 | Cash ride: customer app not updated after completion | NMS pushes carry no `type`/`rideId` data; app does not restore the active ride after being killed; no push for payment pending/completed/closed | Rider_NMS + Rider_RideService + Rider_CustomerApp |
| B5 | Customer support call/WhatsApp/ticket | Config `support.phone/whatsapp/email` empty; app swallows load errors | Ops config + both apps |
| B6 | Early drop: customer never notified; driver can complete away from drop without approval | Same push gap as B4; 60 s window with auto-ACCEPT; drop check off by default; no ops alert | Rider_RideService + Rider_NMS + apps + AdminAPI/AdminWeb |
| F1 | "Driver is near you" alert (within radius, default 1000 m) | new | Rider_RideService + apps |
| F2 | Waiting charge: 3 free minutes after the driver arrives at pickup, then per started minute | new (Pricing already has `waitingChargePerMin` per vehicle) | Rider_RideService + Rider_PricingService + apps |
| F3 | Escalation for an unapproved early drop: push + in-app + SMS, then an automated IVR call, then an ops dispute queue | new | Rider_RideService + Rider_NMS (VOICE channel, Exotel) + AdminAPI + AdminWeb |

## 2. Push data contract (NMS -> apps)

Every FCM push NMS sends carries a `data` map built in `NotificationDispatchService` from the `NotificationRequest`:

| Key | Value |
|---|---|
| `type` | `request.event`, upper case (e.g. `DRIVER_NEARBY`) |
| `eventCode` | `request.eventCode` when set |
| `entityType` | `request.entityType` when set (rides send `RIDE`) |
| `entityId` | `request.entityId` when set |
| `rideId` | `entityId` when `entityType == RIDE`, else `variables.rideId` when present |
| `url` | `/notifications` (kept for Rider_Web's service worker) |
| every template variable | copied as a string, **except** keys whose name contains (case-insensitive) `otp`, `password`, `secret`, `token`, `pin`, `cvv`; each value capped at 512 chars; the whole map capped at 3500 bytes (variables dropped last-in first when over) |

Android: `priority=HIGH`; pushes with `entityType == RIDE` use notification channel id **`ride_updates`** (both apps create
this channel with high importance at startup).

## 3. Ride events (Ride -> NMS event name = push `type` = STOMP frame `event` on `/topic/rides/{id}`)

Existing names stay. The apps map these aliases: `DRIVER_ARRIVING` = driver en route, `BOOKING_CANCELLED` = ride cancelled.

| Event | When | Variables (strings) | Channels |
|---|---|---|---|
| `DRIVER_NEARBY` (new) | first driver location ping within `ride.driverNearby.radiusMeters` of pickup while DRIVER_ASSIGNED / DRIVER_ACCEPTED / DRIVER_ARRIVING; once per ride | `rideId`, `distanceMeters`, `driverName`, `vehicleNumber` | FCM_PUSH, IN_APP |
| `DRIVER_ARRIVED` (existing, extended) | driver marks arrived | adds `arrivedAtPickupAt` (ISO-8601 UTC), `freeWaitingMinutes`, `waitingChargePerMin` | FCM_PUSH, IN_APP |
| `WAITING_CHARGE_STARTED` (new) | free waiting minutes are over and the ride has not started (sent once, by a scheduler) | `rideId`, `waitingChargePerMin` | FCM_PUSH, IN_APP |
| `RIDE_STARTED` (existing, extended) | OTP accepted | adds `waitingMinutes`, `waitingCharge` | FCM_PUSH, IN_APP |
| `PAYMENT_PENDING` (new push) | ride enters PAYMENT_PENDING | `rideId`, `finalFare`, `paymentMethod`, `waitingCharge` | FCM_PUSH, IN_APP |
| `PAYMENT_COMPLETED` (new push) | payment result COMPLETED (cash, wallet, gateway) | `rideId`, `finalFare`, `paymentMethod` | FCM_PUSH, IN_APP |
| `RIDE_CLOSED` (new push) | ride CLOSED | `rideId`, `finalFare` | FCM_PUSH, IN_APP |
| `EARLY_DROP_REQUESTED` (existing, extended) | driver asks to end away from the drop | `rideId`, `finalFare`, `earlyDropExpiresAt` (ISO UTC) | FCM_PUSH, IN_APP, **SMS** (toPhone = customer phone) |
| `EARLY_DROP_CONFIRM_CALL` (new) | no answer `ride.earlyDrop.voiceCallAfterSeconds` after the request | `rideId`, `finalFare`, `dropAddress` | **VOICE** (toPhone) |
| `RIDE_DISPUTE_OPENED` (new) | early drop escalated (timeout, IVR "2", or override completion) | `rideId`, `reason` | to customer: FCM_PUSH, IN_APP; to ops: IN_APP to `userIds` of ops staff is out of scope, ops see the AdminWeb queue |
| `RIDE_DISPUTE_RESOLVED` (new) | ops resolve | `rideId`, `resolution`, `finalFare` | FCM_PUSH, IN_APP |

STOMP frames on `/topic/rides/{id}` use the same `event` names and carry the same fields plus `status`.
`DRIVER_AT_PICKUP` frames carry `arrivedAtPickupAt`, `freeWaitingMinutes`, `waitingChargePerMin` so the apps show a live
waiting timer.

## 4. Ride data (Rider_RideService Flyway `V18__waiting_nearby_dispute.sql`, plus `V19__ride_search_started_at.sql`)

New columns on `ride_requests` (and the JPA entity): `arrived_at_pickup_at TIMESTAMPTZ`, `driver_nearby_notified_at
TIMESTAMPTZ`, `waiting_charge_started_notified_at TIMESTAMPTZ`, `free_waiting_minutes INT`, `waiting_charge_per_min
NUMERIC(12,4)`, `waiting_minutes INT`, `waiting_charge NUMERIC(12,2)`, `early_drop_voice_call_at TIMESTAMPTZ`,
`dispute_status VARCHAR(32)` (`OPEN`, `RESOLVED_ACCEPTED`, `RESOLVED_ADJUSTED`, `RESOLVED_REFUNDED`; null = none),
`dispute_reason VARCHAR(64)` (`EARLY_DROP_TIMEOUT`, `EARLY_DROP_DISPUTED_BY_CALL`, `COMPLETED_WITH_OVERRIDE`),
`dispute_opened_at`, `dispute_resolved_at TIMESTAMPTZ`, `dispute_resolved_by VARCHAR(64)`, `dispute_note VARCHAR(500)`.
Index on `(tenant_id, dispute_status)`. All JSON ride responses expose these fields (camelCase).

Waiting charge: on `driver-arrived` Ride stores `arrived_at_pickup_at`, `free_waiting_minutes` (Config
`ride.waiting.freeMinutes`, default 3, per city) and `waiting_charge_per_min` (snapshot from Pricing
`GET /api/v1/internal/pricing/waiting-rate?cityCode=&vehicleType=` -> `{waitingChargePerMin}`). On `start`:
`waiting_minutes = max(0, ceil((startedAt - arrivedAt) / 60 s) - freeMinutes)`, `waiting_charge = minutes x rate`
(HALF_UP, 2 dp), added to `estimated_fare` the same way `longPickupFee` is, so every payment path charges it. Time comes
from an injected `Clock`.

Early drop policy (Config, per city): `ride.locationCheck.enforce` default **true**; `ride.earlyDrop.confirmTimeoutSeconds`
default **180**; `ride.earlyDrop.voiceCallAfterSeconds` default **45**; `ride.earlyDrop.timeoutAction` gains **`ESCALATE`**
and it becomes the default. ESCALATE completes the trip at the chargeable fare with `dispute_status=OPEN`; the wallet
settlement scheduler skips rides with an OPEN dispute; ops resolve it. A completion with a location-override reason also
opens a dispute (`COMPLETED_WITH_OVERRIDE`).

IVR answer: NMS publishes Kafka topic **`nms-voice-responses`** `{eventId, entityType:"RIDE", entityId:<rideId>,
eventCode:"EARLY_DROP_CONFIRM_CALL", digit:"1"|"2"|null, outcome:"ANSWERED"|"NO_ANSWER"|"FAILED", occurredAt}`. Ride
consumes it (idempotent on `eventId`): `1` = customer accepts the early drop, `2` = escalate to dispute
(`EARLY_DROP_DISPUTED_BY_CALL`), anything else = leave it to the timeout.

While a ride's dispute is OPEN, `confirm-cash` is refused (409, "fare is under review"), so an ops refund or fare change
can still be applied; it is allowed again once the dispute is resolved. A wallet ride whose dispute is resolved after the
48 h settlement window is still settled (the window also counts from `dispute_resolved_at`). Known limit: a gateway
(card/UPI) payment captured before ops resolve is not refunded automatically; the resolution is recorded with
`fareApplied=false` and a refund must be raised with Payment.

Voice answers: NMS reports an answer only for a call it placed (matched by CallSid), with the ride and organization from
its own record (the provider's CustomField is ignored); Ride refuses an answer whose organization is missing or differs
from the ride's.

`GET /api/v1/ride/rides/active`: a CUSTOMER caller's id comes from the token (the `customerId` parameter is ignored for
them); the service token may still pass `customerId`.

## 5. Ops dispute API

| Layer | Method and path | Notes |
|---|---|---|
| Ride (service token) | `GET /api/v1/internal/admin/rides/disputes?status=OPEN&page=&size=` | tenant filtered, page size capped at 100, newest first |
| Ride (service token) | `PATCH /api/v1/internal/admin/rides/{rideId}/dispute` body `{resolution: ACCEPT|ADJUST|REFUND, finalFare?, note}` | ADJUST requires `finalFare`; REFUND sets fare 0 for cash/wallet not yet settled; actor from `X-User-Id` |
| AdminAPI (gateway) | `GET /api/v1/admin/rides/disputes` -> privilege **`RIDE_DISPUTE_LIST`** (LIST) | facade to Ride |
| AdminAPI (gateway) | `PATCH /api/v1/admin/rides/disputes/{rideId}` -> privilege **`RIDE_DISPUTE_UPDATE`** (UPDATE) | facade to Ride |

New privileges go to SUPER_ADMIN only; grant them to the ops roles that handle disputes.
AdminWeb screen: `/admin/ride-disputes`, permission key `view_ride_disputes`, screen key `operations.ride-disputes`
(the audit service accepts lower-case screen keys only), i18n namespace `adminRideDisputes.*` in all 7 languages,
QA test case `ROU_AW_062`. Privilege ids: 1183 `RIDE_DISPUTE_LIST`, 1184 `RIDE_DISPUTE_UPDATE` (renumbered from 1157/1158 when merged with master, whose franchise entries took 1157-1182).

## 6. NMS VOICE channel

`NotificationChannel.VOICE`, recipient = `toPhone`. Provider SPI `VoiceProvider`, implementation `ExotelVoiceProvider`
(Exotel Connect/IVR applet flow). Selected by `nms.provider.voice` (`exotel` | `none`, default **none** = channel off,
attempts recorded as `NOT_CONFIGURED`). Credentials from env: `EXOTEL_ACCOUNT_SID`, `EXOTEL_API_KEY`, `EXOTEL_API_TOKEN`,
`EXOTEL_SUBDOMAIN`, `EXOTEL_CALLER_ID`, `EXOTEL_FLOW_ID`, `EXOTEL_STATUS_CALLBACK_URL`. Exotel calls back
`POST|GET /api/v1/nms/callbacks/voice/exotel` (public at the gateway), authenticated by its own voice-only secret
`NMS_VOICE_CALLBACK_SECRET` (header `X-NMS-Callback-Secret` or HTTP basic credentials in the callback URL; never the
shared receipt secret). NMS maps the digit and publishes `nms-voice-responses`.

## 7. Ops configuration needed after deploy (no code)

Set on the admin Settings screen for each environment: `ride.share.baseUrl` (the Rider_Web origin, also in the gateway
`CORS_ORIGINS`), `support.phone`, `support.whatsapp` (E.164), `support.email`. For IVR: the Exotel variables above and
`nms.provider.voice=exotel`.

## 8. Driver app QA fixes (2026-11-08)

| Layer | Method and path | Privilege (id) | Notes |
|---|---|---|---|
| CustomerService | `POST /api/v1/customer/rides/{rideId}/customer-rating` body `{rating 1..5, comment?<=500}` | `RIDER_CUSTOMER_CUSTOMER_RATING_CREATE` (1185, CREATE) | driver from the token, must be the ride's driver, ride finished (RIDE_COMPLETED, PAYMENT_PENDING, PAYMENT_COMPLETED, CLOSED, PAYMENT_FAILED), once per ride (409) |
| Dispatch | `GET /api/v1/dispatch/drivers/{driverId}/payout-account` | `DISPATCH_DRIVER_PAYOUT_ACCOUNT_READ` (1186, READ) | `{accountHolderName, accountNumberMasked, accountNumberLast4, ifscCode, bankName, updatedAt}`; a driver reads only its own |
| Dispatch | `PUT /api/v1/dispatch/drivers/{driverId}/payout-account` | `DISPATCH_DRIVER_PAYOUT_ACCOUNT_UPDATE` (1187, UPDATE) | full number accepted, never returned or logged |

All three are granted to the DRIVER structural role (BootstrapRoleConstants v10). Driver profile (`/dispatch/drivers`) gains
`dateOfBirth` (yyyy-MM-dd, minimum age `dispatch.driver.min-age-years`, default 18) and, on create, an optional
`payoutAccount`; onboarding provisioning sends both. Ride history is newest first (createdAt DESC, size <= 100) and scoped
to the calling driver/customer. Scheduled rides are quoted (estimatedFare, distanceKm) when scheduled, and at activation
if still missing.

## 9. Booking UX round (November 2026, branch feat/rider-booking-ux)

Shared names for this round; change them here first.

| # | Item | Contract |
|---|---|---|
| 9.1 | Place search, reverse geocode, route | Rider_LocationService answers `/api/v1/location/geocode` (search), `/reverse-geocode` and `/route` with real names and a real `durationMinutes`. When the configured Google provider fails or returns nothing it falls back to the free providers (Photon / OSRM) instead of answering empty; the fallback is logged once per minute, never per request. |
| 9.2 | Recent searches | Customer app keeps and shows at most **3** recent pickups and **3** recent drops (newest first, de-duplicated by place). |
| 9.3 | Booking flow | Home: pickup = current location (reverse-geocoded name, never raw coordinates). Tapping the pickup pill, "Where to?", a recent drop or a favorite opens the **trip planner** (`/place-search?mode=pickup|drop`, mode = field focused first): pickup and drop fields both always visible, swap button, and for the focused field favorites, last 3 recents, search-as-you-type, "Use current location" (pickup) and "Choose on map". Picking a place fills the focused field and moves to the other while it is empty; nothing navigates by itself. "Continue" (only when both are set and ≥ 50 m apart, else "Pickup and drop are the same place") → vehicle selection → book. Home and `/book-ride` (and `?new=1`) start a new trip, so an earlier drop is never carried over. |
| 9.4 | Choose on map | Fixed centre pin; the map moves under it; on camera idle the address under the pin is reverse-geocoded; "Confirm pickup/drop" uses that point. |
| 9.5 | Favorites | Saved places from Rider_CustomerService (existing saved-places API), labels Home / Work / custom (e.g. Hostel), shown first as chips on Home and on the search page; add from the search result or the map pin. |
| 9.6 | Vehicle selection | Always shows every vehicle type with its fare from Pricing; the last chosen type is only pre-selected. |
| 9.7 | Finding your driver | Map with the pickup pin and nearby drivers, elapsed time, and a **Cancel ride** button on the screen itself. |
| 9.8 | Cancel with reason | Every customer cancel first asks a reason from `GET /api/v1/ride/cancellation-reasons` (+ "Other" with text), sent as `cancellationReason`. Done: the value is the catalog `code` (RIDER/BOTH entries) or the customer's own text for Other; Ride's `CancelRideRequest` accepts `cancellationReason` as an alias of `reason` (only one of the two names per body), so Ride must be deployed before the app. From DRIVER_ARRIVING the sheet warns about the fee and the toast shows the `cancellationFee` returned. |
| 9.9 | Rating popup | Shown once per ride: never again after Submit or Skip (stored per rideId), and never for rides finished before the app started unless the user opens them. Done: the restore reopens only rides in flight and unpaid finished ones (RIDE_COMPLETED / PAYMENT_PENDING / PAYMENT_FAILED, not paid); PAYMENT_COMPLETED and CLOSED are never reopened (Ride's `rides/active` still returns PAYMENT_COMPLETED). Handled ride ids live in SharedPreferences and rides rated on the server (`GET /api/v1/customer/customers/{id}/ratings`) count as handled. |
| 9.10 | Help from a ride | "Need help with this ride" on ride summary, trip history and live ride opens the ticket form with `rideId` filled (helpdesk `POST /api/v1/helpdesk/tickets` with `rideId`). |
| 9.11 | Driver UPI QR for cash | Dispatch payout account gains `upiId` (VPA, validated `name@bank`); `GET/PUT /api/v1/dispatch/drivers/{id}/payout-account` carry it. Driver app trip summary of a CASH ride in PAYMENT_PENDING shows a QR of `upi://pay?pa=<upiId>&pn=<driverName>&am=<fare>&cu=INR&tn=BestRide ride <first 8 of rideId>` plus "Payment received" (calls the existing confirm-cash with body `{"collectedVia":"UPI"}` or `"CASH"`; Ride records it in the lifecycle metadata). No UPI ID saved → cash only, with a prompt to add one. Done: column `driver_payout_accounts.upi_id` (Dispatch V12), returned unmasked, stored lower-case; on PUT an absent `upiId` keeps the stored one (null/blank clears it) and `accountNumber` may be left out when an account exists (keeps the stored number, so the app can set the UPI ID with only the masked number). Ride records `collectedVia` in the payment lifecycle metadata, the PAYMENT_COMPLETED frame and push variables; unknown value → 400; the 409 while a dispute is OPEN is unchanged. |
| 9.12 | Share link without manual config | Ride's `ride.share.baseUrl` falls back to property `rider.share.default-base-url=${RIDE_SHARE_BASE_URL:https://ops.pasupukumkuma.net}` when the setting is empty; an admin value still wins. |
| 9.13 | Support contacts without manual config | Config's support contacts fall back to `SUPPORT_PHONE`, `SUPPORT_WHATSAPP`, `SUPPORT_EMAIL` environment values when the admin settings are empty; an admin value still wins. |
| 9.14 | Cache hygiene | New booking, logout and app start clear stale ride / vehicle / fare state; nothing from a finished ride is shown as current. |
