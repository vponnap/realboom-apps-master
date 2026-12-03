# Ride arrival and completion radius, early drop, live trip sharing, support chat and calls, cash completion

Status: **analysed 2026-11-04, built 2026-11-05, uncommitted.** Four items asked for together. Each section states what the code does
today (with file references), what the big ride apps do (general knowledge, not verified against their sources),
and what we build. Section 0 records the owner's decisions; where it differs from later sections, section 0 wins.

## 0. Decisions (2026-11-04)

1. **Early drop fare = the original estimate** (plus any long-pickup fee already on the ride). No fare recompute;
   the driver app's `finalFare` is ignored for drivers (estimate is always charged) and kept for admin corrections
   only. `traveled_km` and the Pricing re-quote are **not** built.
2. **AdminAPI owns support tickets** (its Mongo `support_tickets`, existing staff endpoints and privileges 220-228
   unchanged). Customers and drivers use new self-service endpoints in AdminAPI under `/api/v1/helpdesk/tickets`
   (privileges 1136-1140, `HELPDESK_TICKET_CREATE/LIST/READ/MESSAGE_LIST/MESSAGE_CREATE`), routed by the gateway to
   AdminAPI. Requester id, type (CUSTOMER/DRIVER) and organization come from the token; a requester only sees own
   tickets and only non-internal messages. Staff replies notify the requester through NMS. The Customer service
   ticket API (privileges 528-531) is **deprecated**: a one-off copy script moves its stored tickets into AdminAPI,
   the apps stop using it, and it is removed after the copy is verified. `docs/SERVICE_BOUNDARIES.md` is updated.
3. **Public tracking page is an open route inside Rider_Web** (`/track`, no auth guard, like `vendor`), not a
   separate app. The share URL is `{ride.share.baseUrl}/track#<token>`.
4. **Privileges added** (both copies, identical): 1130 `CONFIG_SERVICEABILITY_READ` (city work), 1131-1135
   `RIDE_EARLY_DROP_CREATE`, `RIDE_EARLY_DROP_ACCEPT_CREATE`, `RIDE_EARLY_DROP_DECLINE_CREATE`,
   `RIDE_SHARE_LINK_CREATE`, `RIDE_SHARE_LINK_DELETE`, and 1136-1140 above (renumbered on 2026-11-05 when merging master, which had already released 1126-1129). The section 5 support entries under
   `/api/v1/customer/...` are **not** used. Driver/customer roles must be granted them by an admin.

It fits with `docs/CITY_SERVICE_AREA_RADIUS_AND_FARES.md` (rides now carry `city_code`; settings are read per city
through `RideSettings`; `GeoMath` / `CityLocator` from `config-client`).

---

## 1. Arrival and completion radius, early drop with customer approval

### Today
- Endpoints (all POST, `Rider_RideService/.../controller/RideController.java`): `/{rideId}/driver-arriving` (:183),
  `/driver-arrived` (:197), `/start?otp=` (:215), `/complete?finalFare=` (:229). States in
  `statemachine/RideStateMachine.java:84-100`.
- **No location check anywhere.** The driver app sends "arrived" automatically when the driver taps "Enter OTP &
  Start" (`Rider_DriverApp/.../trip_details_screen.dart:57-69,306-309`, comment says there is no geofence). Complete
  is a confirm dialog that sends the *estimated* fare as `finalAmount` (`live_trip_screen.dart:132-160`).
- GPS off: the background ping just returns (`location_task_handler.dart:76-80`); arrive and complete still work.
- No early-drop flow and no customer confirmation. `complete` stores the driver's `finalFare` unchecked
  (`RideService.java:398-400`). Distance travelled is never recorded.
- **Security gap:** `driver-arrived`, `start`, `complete` do not check the caller is the ride's driver
  (`RideController.java:198,216,230`); only `confirm-cash` does.
- The latest driver position is only in Rider_LocationService Redis (`GET /api/v1/location/drivers/{id}`); Location
  has no internal endpoint for it.

### Industry pattern
Arrival allowed within ~100-500 m of pickup (some apps mark it automatically); ending early is allowed anywhere, but
far from the drop the rider gets "Driver wants to end the trip here" with accept/decline and a timeout; fare is
recomputed on distance/time actually travelled; a GPS failure is overridden with a reason that ops can review.

### What we build
- Per-city settings (all city-overridable; enforcement off by default):
  `ride.arrival.radiusMeters` 500, `ride.completion.radiusMeters` 500, `ride.locationCheck.enforce` false,
  `ride.location.maxAgeSeconds` 60, `ride.locationOverride.allowed` true,
  `ride.earlyDrop.confirmTimeoutSeconds` 60, `ride.earlyDrop.timeoutAction` ENUM `ACCEPT,REJECT` = ACCEPT.
- Position used: the fresh Location ping (new internal `GET /api/v1/location/internal/drivers/{driverId}` style
  endpoint, service token) else the fix the driver app sends in the body `{lat, lng, accuracyMeters, capturedAt}`.
  No usable fix → `overrideReason` (`GPS_UNAVAILABLE`, `PICKUP_PIN_WRONG`, `OTHER` + note) required when
  `locationOverride.allowed`, logged and flagged. Too far with `enforce=true` → 422 `RIDE_NOT_AT_PICKUP` /
  `RIDE_NOT_AT_DROP` with `distanceMeters`. With `enforce=false` it is logged only.
- Early drop: new state `EARLY_DROP_REQUESTED` (RIDE_STARTED → EARLY_DROP_REQUESTED → RIDE_COMPLETED on accept /
  timeout-accept, back to RIDE_STARTED on decline / timeout-reject; cancels allowed). Driver `POST
  /{rideId}/early-drop`; customer `POST /{rideId}/early-drop/accept` and `/decline`. Completing far from the drop
  goes through this flow. WebSocket `EARLY_DROP_REQUESTED/ACCEPTED/DECLINED` on `/topic/rides/{id}` plus an NMS push
  (origin `rider-ride`, event code `EARLY_DROP_REQUESTED`) to the customer; a ShedLock sweep applies the timeout
  action.
- Fare: the driver's `finalFare` is no longer trusted from the app (kept for admin only). On completion the ride
  service recomputes through Pricing with the distance travelled (running total of relay pings with a jump filter,
  `traveled_km`; fallback: Location route pickup → actual drop) and the real duration. Early drop charges
  `min(recomputed, original estimate)`; normal completion charges the recomputed fare when the distance travelled
  is known, else the estimate. Stored: `actual_drop_lat/lng`, `traveled_km`, `fare_source`
  (`ESTIMATE`,`RECOMPUTED`,`OVERRIDE`), arrival/completion distances, override reason, early-drop times.
- Fix in passing: `driver-arrived`, `start`, `complete` require the assigned driver.
- Driver app: distance to pickup/drop on screen, Arrived/Complete enabled inside the radius ("x m away"
  otherwise), reason picker when GPS is off, "Rider wants to get down here" + waiting sheet with countdown.
  Customer app: accept/decline sheet with the recomputed fare.

---

## 2. Live trip sharing (WhatsApp or any app)

### Today
- Only a text snapshot is shared (`Rider_CustomerApp/.../live_navigation_screen.dart:459-471`,
  `safety_center_screen.dart:73-101`, `Share.share`, English, no link). `share_plus` is already a dependency.
- Live position goes driver app → `POST /api/v1/ride/rides/{rideId}/location` → `DriverLocationRelayService` →
  `/topic/rides/{id}/location`; only ride participants may subscribe; nothing stores the last position in Ride.
- No public web app exists (Rider_Web is the staff portal). Gateway public paths are `pathmatchers.*` entries
  (`GatewaySecurityConfig.resolvePublicPaths`, `ReactiveJwtAuthenticationFilter`, `PrivilegeBasedAccessFilter`,
  `PathMatchersConfig`).
- Audit path normalisation does not mask random tokens in a path, so the token must not be in the URL path/query.

### Industry pattern
Link with a long random token, live car on a map, driver first name/photo, vehicle/plate, ETA; ends with the trip;
the rider can stop sharing; no rider or payment data; page refreshes every few seconds; noindex, rate limited.

### What we build
- Owner: Rider_RideService. Table `ride_share_links` (`tenant_id`, `ride_id`, `customer_id`, `token_hash` SHA-256
  unique, `created_at`, `expires_at`, `revoked_at`, `version`). Token = 32 random bytes, base64url, never stored.
- Customer `POST /api/v1/ride/rides/{rideId}/share-links` (own ride, DRIVER_ASSIGNED…RIDE_STARTED/EARLY_DROP;
  returns the active link if one exists) → `{url, expiresAt}`; `DELETE` same path revokes.
- Public `GET /api/v1/ride/public/track` with header `X-Share-Token` (token travels after `#` in the link, so it is
  never sent in a URL). Returns status, driver first name and photo, vehicle model and plate, last position
  (relay writes `ride:lastloc:{rideId}` in Ride's Redis, TTL 120 s), pickup/drop labels and points, coarse ETA. No
  phone numbers (not even masked), no rider data, no OTP, no fare. Ended rides answer `{status: ENDED}` for 10 min,
  then 404; hard cap 6 h; unknown/revoked → 404. Tenant from the token row. Gateway public path + IP rate limit
  (~1 req/s, burst 5); `X-Share-Token` added to the audit redaction list. Domain audit events
  `RIDE_SHARE_LINK_CREATED/REVOKED`.
- Public tracking page: a small separate static web app (`realboom-track-web`, Leaflet like Rider_AdminWeb,
  polling every 5 s, 7 languages, `noindex`, `Referrer-Policy: no-referrer`), base URL from configuration
  (`ride.share.baseUrl`).
- Customer app: "Share live trip" creates the link and opens the share sheet; "Stop sharing".

---

## 3. Support chat and calls (customer and driver apps)

### Today (confirmed)
1. Customer tickets never reach support staff: the app posts to Rider_CustomerService
   (`POST /api/v1/customer/support/tickets`, Postgres) while the AdminWeb support screen reads Rider_AdminAPI's own
   Mongo `support_tickets`. Nothing connects them. `docs/SERVICE_BOUNDARIES.md` says CustomerService owns tickets.
2. Customer Support tab: "Raise Ticket" Submit only closes the sheet (`support_center_screen.dart:319-322`); "Track
   Ticket" opens the FAQ; "Chat with support" has no route.
3. No support chat exists: a ticket has one `message` field, no replies.
4. Driver app: no tickets at all, only FAQ; its call number `+919876543210` is a placeholder
   (`support_screen.dart:9`).
5. Numbers/emails are hardcoded and differ between the apps.
6. Likely: Android 11+ `<queries>` missing for `tel`, `mailto`, `https`, `whatsapp` in both manifests, so
   `canLaunchUrl` returns false (e.g. calling the emergency contact in `locate_driver_screen.dart:1243` does
   nothing); launch failures are never shown.
7. Ticket `customerId` is taken from the request body, not the token.
8. In-ride driver↔customer chat/call wiring is consistent end to end; failures are silently swallowed in both apps
   (customer `chat_screen.dart:155-166`, driver `chat_screen.dart:142`), the driver chat only polls.

### What we build
- Rider_CustomerService is the single owner of support tickets (customer and driver tickets), with a message thread:
  table `support_ticket_messages` (`tenant_id`), `requester_type` (CUSTOMER/DRIVER) on tickets, requester taken from
  the token. Self-service: list my tickets, ticket detail, list/post messages. Agent side: list (paginated,
  filters), detail, post reply, assign, status change. Replies notify the requester through NMS with an origin.
- Rider_AdminAPI `/api/v1/admin/support/**` becomes a facade over the CustomerService agent endpoints (no own
  ticket store); the AdminWeb support screen keeps its routes and gets a message thread and status control.
- Helpline: `support.phone`, `support.email`, `support.whatsapp` in Config public content per organization, read by
  both apps; buttons hidden when empty.
- Both apps: real ticket raise, "My tickets", ticket thread (chat with support), call/email/WhatsApp with error
  feedback, `<queries>` entries in both Android manifests, visible errors in in-ride chat/call.

---

## 4. Cash ride stays "pending" for the customer (bug)

### Root cause (confirmed)
- Driver app loses `paymentMethod` when a ride is accepted (`ride_request_dialog.dart:107-122`,
  `ride_requests_screen.dart:97-112`, `BookingDetails.toRideRequest()`), so it never shows "Confirm Cash
  Received" and never calls `POST /rides/{id}/confirm-cash`; the ride stays `PAYMENT_PENDING`. Its payment poll reads
  `data['object']` from a bare `RideResponse` and always times out (`payment_repository.dart:49-54`), while the
  screen still says "Trip Completed".
- Customer app ranks RIDE_COMPLETED / PAYMENT_PENDING / PAYMENT_COMPLETED / CLOSED equally and only moves forward on a
  higher rank, so it never leaves PAYMENT_PENDING (`booking_flow_provider.dart:354-420`); it does not read
  `paymentStatus`; the cash card is static; My Trips "Completed" only matches RIDE_COMPLETED.
- Backend cash path (`RideService.confirmCash` → PAYMENT_COMPLETED → CLOSED, `RIDE_CLOSED` frame) is correct.

### Fix
Both apps (no backend change needed). Optional backend hardening: also publish a `PAYMENT_COMPLETED` frame; make the
token's `role` claim deterministic for multi-role users.

---

## 5. Privileges (to be confirmed by the owner before adding)

| Name | Op | Method + path |
|---|---|---|
| `RIDE_EARLY_DROP_CREATE` | CREATE | POST `/api/v1/ride/rides/{rideId}/early-drop` |
| `RIDE_EARLY_DROP_ACCEPT_CREATE` | CREATE | POST `/api/v1/ride/rides/{rideId}/early-drop/accept` |
| `RIDE_EARLY_DROP_DECLINE_CREATE` | CREATE | POST `/api/v1/ride/rides/{rideId}/early-drop/decline` |
| `RIDE_SHARE_LINK_CREATE` | CREATE | POST `/api/v1/ride/rides/{rideId}/share-links` |
| `RIDE_SHARE_LINK_DELETE` | DELETE | DELETE `/api/v1/ride/rides/{rideId}/share-links` |
| `RIDER_CUSTOMER_SUPPORT_TICKET_MESSAGE_LIST` | LIST | GET `/api/v1/customer/support/tickets/{ticketId}/messages` |
| `RIDER_CUSTOMER_SUPPORT_TICKET_MESSAGE_CREATE` | CREATE | POST `/api/v1/customer/support/tickets/{ticketId}/messages` |
| `RIDER_CUSTOMER_ADMIN_SUPPORT_TICKET_LIST` | LIST | GET `/api/v1/customer/admin/support/tickets` |
| `RIDER_CUSTOMER_ADMIN_SUPPORT_TICKET_READ` | READ | GET `/api/v1/customer/admin/support/tickets/{ticketId}` |
| `RIDER_CUSTOMER_ADMIN_SUPPORT_TICKET_MESSAGE_CREATE` | CREATE | POST `/api/v1/customer/admin/support/tickets/{ticketId}/messages` |
| `RIDER_CUSTOMER_ADMIN_SUPPORT_TICKET_ASSIGN_CREATE` | CREATE | POST `/api/v1/customer/admin/support/tickets/{ticketId}/assign` |
| `RIDER_CUSTOMER_ADMIN_SUPPORT_TICKET_STATUS_UPDATE` | UPDATE | PATCH `/api/v1/customer/admin/support/tickets/{ticketId}/status` |

Public `GET /api/v1/ride/public/track` is a gateway public path (no privilege). Internal endpoints are not in the
catalogue. New privileges go to SUPER_ADMIN only; driver/customer/support roles must be granted them by an admin.

---

## 6. Build order

1. Cash fix in both apps (no backend dependency) — started.
2. After the city-radius Ride work lands: Ride service (arrival/completion radius, early drop, fare recompute,
   driver check, share links, last position), Location internal driver-position endpoint, Config keys, gateway
   public path + rate limit + redaction header.
3. In parallel: CustomerService support thread + agent API, AdminAPI facade, Config helpline content.
4. Apps: driver (radius UI, early drop, override reason, support tickets), customer (early-drop sheet, share link,
   support tickets/thread), AdminWeb support thread, new `realboom-track-web` page.
5. Privilege entries (after approval), QA screen rows, audit screen keys, docs.

---

## 7. API contract (binding for the Ride service, AdminAPI and the apps)

All Ride paths are under `/api/v1/ride/rides`. Error bodies use the Ride service's standard envelope with the code in
`errorCode` (as for `RIDE_NOT_SERVICEABLE`) plus the extra fields named below.

### 7.1 Location fix (request body, optional on every call below)
`{lat, lng, accuracyMeters, capturedAt (ISO-8601), overrideReason (GPS_UNAVAILABLE|PICKUP_PIN_WRONG|DROP_PIN_WRONG|OTHER), overrideNote}`.
The server uses Location's latest ping when it is newer than `ride.location.maxAgeSeconds`, else this fix when it is
that fresh, else no position.

### 7.2 Arrive, start, complete (existing endpoints, existing privileges)
- `POST /{rideId}/driver-arriving`, `POST /{rideId}/driver-arrived`, `POST /{rideId}/start?otp=`,
  `POST /{rideId}/complete`: caller must be the ride's assigned driver (403 `RIDE_NOT_ASSIGNED_DRIVER` otherwise).
- Arrived: distance to pickup > `ride.arrival.radiusMeters` and `ride.locationCheck.enforce` → 422
  `RIDE_NOT_AT_PICKUP` `{distanceMeters, radiusMeters}`. No position and enforce: with `overrideReason` and
  `ride.locationOverride.allowed` → proceeds, flagged; without → 422 `RIDE_LOCATION_REQUIRED`; override not allowed →
  422 `RIDE_LOCATION_OVERRIDE_NOT_ALLOWED`. Enforce off → always proceeds, distance logged.
- Complete: distance to drop > `ride.completion.radiusMeters` and enforce → 409 `EARLY_DROP_CONFIRMATION_REQUIRED`
  `{distanceMeters, radiusMeters}` (the driver app then offers the early-drop request). No-position rules as for
  arrived (`RIDE_LOCATION_REQUIRED`). The `finalFare` query parameter is ignored for drivers: the ride's
  `estimatedFare` (which already includes any long-pickup fee) is charged; an admin correction path keeps it.
- Every outcome is written to the lifecycle log with `{distanceMeters, radiusMeters, positionSource
  (LOCATION|CLIENT|NONE), positionAgeSeconds, overrideReason}`.

### 7.3 Early drop
- New status `EARLY_DROP_REQUESTED` (string, also in `RideResponse.status`).
- `POST /{rideId}/early-drop` (driver of the ride, ride RIDE_STARTED; body 7.1 + optional `reason`) → 200
  `RideResponse` with status `EARLY_DROP_REQUESTED`, `earlyDropRequestedAt`, `earlyDropExpiresAt`,
  `actualDropLat/Lng` (the requested point). Wrong state → 409 `RIDE_INVALID_STATE`.
- `POST /{rideId}/early-drop/accept` and `/early-drop/decline` (customer of the ride, ride EARLY_DROP_REQUESTED) →
  200 `RideResponse`. Accept (or timeout with action ACCEPT) → RIDE_COMPLETED → PAYMENT_PENDING exactly as a normal
  completion, fare = original estimate. Decline (or timeout REJECT) → back to RIDE_STARTED. A second call after the
  decision → 409 `RIDE_INVALID_STATE`.
- WebSocket `/topic/rides/{id}` events (same `RideEventMessage` shape plus the new fields):
  `EARLY_DROP_REQUESTED` `{status, earlyDropExpiresAt, dropLat, dropLng, finalFare}`, `EARLY_DROP_ACCEPTED`,
  `EARLY_DROP_DECLINED`, `EARLY_DROP_AUTO_ACCEPTED`, `EARLY_DROP_AUTO_DECLINED`. NMS push to the customer for
  `EARLY_DROP_REQUESTED` (origin `rider-ride`, entity RIDE) and to the driver for the decision. Apps also re-read
  `GET /{rideId}` every 3 s while waiting, so a lost frame never blocks them.
- `RideResponse` adds `earlyDropRequestedAt`, `earlyDropExpiresAt`, `actualDropLat`, `actualDropLng`,
  `arrivalDistanceMeters`, `completionDistanceMeters`, `locationOverrideReason`, `paymentMethod` (always present,
  upper case: `CASH`, `UPI`, `CARD`, `WALLET`, ...), `paymentStatus` (already present).
- After cash confirmation and after any payment result the service publishes `PAYMENT_COMPLETED` (or
  `PAYMENT_FAILED`) before `RIDE_CLOSED`, each frame carrying `paymentStatus`.
- The driver's new-ride offer (WebSocket `ride_offer` and its push) carries `paymentMethod`.

### 7.4 Live trip share
- `POST /{rideId}/share-links` (customer of the ride; status DRIVER_ASSIGNED..RIDE_STARTED or EARLY_DROP_REQUESTED) →
  200 `{url, expiresAt}`; returns the existing active link if there is one. Other status → 409 `RIDE_INVALID_STATE`.
  `ride.share.baseUrl` empty → 503 `RIDE_SHARE_NOT_CONFIGURED`.
- `DELETE /{rideId}/share-links` → 204 (idempotent).
- `url` = `{ride.share.baseUrl}/track#{token}`.
- Public `GET /api/v1/ride/public/track` with header `X-Share-Token: {token}` → 200
  `{status, driverFirstName, driverPhotoUrl, vehicleModel, vehicleNumber, vehicleType, lat, lng, heading,
  locationUpdatedAt, pickup:{lat,lng,label}, drop:{lat,lng,label}, etaMinutes}`; ride ended within the grace window →
  200 `{status: "ENDED"}`; anything else → 404 with no detail. Plain JSON (no envelope), `Cache-Control: no-store`.

### 7.5 Support (AdminAPI)
Self-service, requester from the token (user id, `CUSTOMER` or `DRIVER` from the role, organization):
- `POST /api/v1/helpdesk/tickets` `{subject, category (RIDE|PAYMENT|ACCOUNT|SAFETY|OTHER), message, rideId?}` → 201
  ticket.
- `GET /api/v1/helpdesk/tickets?page=&size=` (size max 50, newest first) → `{items:[ticket], page, size, total}`.
- `GET /api/v1/helpdesk/tickets/{ticketId}` → ticket (404 when not the caller's).
- `GET /api/v1/helpdesk/tickets/{ticketId}/messages` → `[{id, sender (REQUESTER|SUPPORT), senderName, body,
  createdAt}]` (internal staff notes never returned).
- `POST /api/v1/helpdesk/tickets/{ticketId}/messages` `{body}` (1..2000 chars) → 201 message; closed ticket → 409
  `TICKET_CLOSED`.
- Ticket: `{id, subject, category, status (OPEN|IN_PROGRESS|RESOLVED|CLOSED), rideId, createdAt, updatedAt,
  lastMessageAt, unreadForRequester}`.
- Responses use AdminAPI's existing response wrapper (the apps unwrap it the same way for every call).
- Staff replies (existing `POST /api/v1/admin/support/tickets/{id}/messages`) notify the requester via NMS (origin
  `rider-admin`, event `SUPPORT_TICKET_REPLY`, entity SUPPORT_TICKET).

### 7.6 Support contacts (Config, built)
`GET /api/v1/config/public/support-contacts` (send the normal bearer token) →
`{success, message, responseObject:{supportPhone, supportEmail, supportWhatsapp}}` (each nullable; hide the button
when null).
