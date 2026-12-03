# rider Maps, Booking, and Live Tracking Delivery Document

This document describes the completed end-to-end pickup/drop map search, route calculation, fare calculation, ride request, booking storage, driver assignment, OTP start, live tracking, trip completion, and booking history flow across:

- `Rider_BookingsAPI`
- `Rider_CustomerApp`
- `Rider_DriverApp`
- `Rider_AdminAPI`
- `Rider_AdminWeb`

## Open Source Stack

| Need | Tool | Usage |
| --- | --- | --- |
| Address/place search | Photon | Backend calls Photon using OpenStreetMap data. |
| Route distance and ETA | OSRM | Backend calls OSRM route API and returns route geometry. |
| Mobile map rendering | `flutter_map` | Customer and driver apps render OpenStreetMap tiles. |
| Coordinates | `latlong2` | Flutter latitude/longitude model. |
| GPS | `geolocator` | Driver app streams live location. |
| Realtime events | Spring STOMP WebSocket | Backend sends ride requests and driver location updates. |

## Realtime Transport

rider uses both REST and STOMP WebSocket:

| Flow | Transport | Why |
| --- | --- | --- |
| Search pickup/drop | REST | Request/response lookup. |
| Route and fare calculation | REST | Deterministic calculation response. |
| Customer creates booking | REST | Persists booking and returns `rideId`. |
| Backend sends ride request to nearby drivers | STOMP WebSocket | Drivers receive requests immediately. |
| Driver accepts ride | REST | Atomic backend status change and OTP generation. |
| Backend confirms accepted driver to customer | STOMP WebSocket | Customer sees assignment immediately. |
| Backend removes request from other drivers | STOMP WebSocket | Prevents stale request cards after another driver accepts. |
| Driver GPS live tracking | REST publish + STOMP fanout | Driver app posts GPS; backend forwards it to customer topic. |
| OTP verified, ride cancelled, ride completed | REST action + STOMP event | Driver action changes status; customer sees realtime event. |
| Customer/driver/admin history screens | REST | Stored booking list/detail retrieval. |

## Runtime Configuration

BookingsAPI configuration:

```properties
rider.maps.photon-base-url=https://photon.komoot.io
rider.maps.osrm-base-url=https://router.project-osrm.org
rider.maps.user-agent=rider/1.0 maps-integration
```

Flutter app local URLs:

```dart
static String get localOrigin => 'http://35.154.15.238:9005';
static String get bookingOrigin => 'http://35.154.15.238:9006';
static String get bookingBaseUrl => '$bookingOrigin/booking';
static String get websocketUrl => 'ws://35.154.15.238:9006/ws/websocket';
static const String mapTileUrl = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png';
```

For Android emulator, `localHost` resolves to `localhost`. For desktop/iOS simulator, it resolves to `localhost`.

AdminAPI booking visibility configuration:

```properties
rider.bookings.mongodb.uri=${BOOKINGS_MONGO_URI:mongodb://admin:Siva123@35.154.15.238:27017/rider?authSource=admin}
```

AdminAPI keeps its own admin database, but the ride management screen reads real customer/driver booking data from the BookingsAPI database. Set `BOOKINGS_MONGO_URI` to the same database used by BookingsAPI in each environment.

## Backend API Summary

Base URL:

```text
http://35.154.15.238:9006/booking
```

| API | Method | Purpose |
| --- | --- | --- |
| `/maps/search` | `GET` | Search pickup/drop locations. |
| `/maps/route` | `GET` | Calculate road route, distance, ETA, geometry. |
| `/calculate-fare` | `POST` | Calculate fares from distance or pickup/drop coordinates. |
| `/nearby-vehicles` | `GET` | Return online, active, available vehicles near pickup. |
| `/request-ride` | `POST` | Create ride and notify nearby drivers. |
| `/accept-ride` | `POST` | Driver accepts ride and user is notified. |
| `/update-location` | `POST` | Driver app sends GPS updates. |
| `/ride-status/{rideId}` | `GET` | Customer checks ride status. |
| `/driver-location/{driverId}` | `GET` | Customer fetches latest stored driver location. |
| `/otp-verification` | `POST` | Driver verifies passenger OTP and starts ride. |
| `/driver/end-ride` | `POST` | Driver completes ride. |
| `/user/cancel-ride` | `POST` | Customer cancels ride. |
| `/driver/cancel-ride` | `POST` | Driver cancels accepted ride. |
| `/user/{userId}/bookings` | `GET` | Customer active bookings and history. |
| `/driver/{driverId}/bookings` | `GET` | Driver active rides and history. |

Admin base URL:

```text
http://35.154.15.238:9005/api/v1
```

| API | Method | Purpose |
| --- | --- | --- |
| `/admin/rides` | `GET` | Admin list of booking-backed rides. |
| `/admin/rides/{rideId}` | `GET` | Admin full booking-backed ride details. |
| `/admin/rides/{rideId}/force-complete` | `POST` | Admin updates booking status to completed. |
| `/admin/rides/{rideId}/override-fare` | `POST` | Admin overrides completed booking total fare. |
| `/admin/rides/{rideId}/reassign` | `POST` | Admin assigns another driver and stores that driver's vehicle details. |
| `/admin/rides/{rideId}/cancel` | `POST` | Admin updates booking status to cancelled. |

## Delivered Scope

### BookingsAPI

Implemented:

- Map search API using Photon/OpenStreetMap.
- Route API using OSRM.
- Fare calculation from pickup/drop coordinates.
- Backend-owned fare calculation during ride request. The persisted price is not trusted from the customer app.
- Tip support during ride booking. The backend stores `fareAmount`, `tipAmount`, and final `totalAmount`.
- Nearby vehicle discovery using online driver location, active driver status, vehicle type, and active booking locks.
- Ride request storage in `ride_requests`.
- Driver accept flow with OTP generation, one-active-ride-per-driver validation, and one-active-ride-per-vehicle validation.
- Confirmed driver vehicle number/model stored on `ride_requests` and `trip_history`.
- Trip history storage in `trip_history`.
- OTP verification and start ride status sync.
- Driver live location update and forwarding to customer topic.
- Ride completion and driver payment record creation.
- Customer booking list API.
- Driver booking list API.

### Customer App

Implemented:

- Pickup/drop search UI.
- Route preview map.
- Nearby available vehicle markers on pickup/route map.
- Vehicle fare selection.
- Confirm ride screen.
- Tip selection on confirm ride screen to increase total payable.
- Driver assignment screen with driver name, vehicle number, and OTP.
- Live tracking map with nearby vehicle markers while waiting, then confirmed driver marker after assignment.
- Realtime ride lifecycle display for OTP verified, driver cancellation, and ride completion events.
- My Trips screen with active bookings and trip history.
- Home recent trips connected to real booking data.

### Driver App

Implemented:

- STOMP ride request listener.
- `ride_taken` STOMP cleanup so requests disappear when another driver accepts.
- Ride request cards with pickup/drop, fare, distance.
- Ride request cards show tip when customer adds one.
- Accept ride flow.
- Trip details screen.
- OTP verification screen connected to backend.
- Live trip map with pickup/drop markers, driver GPS marker, route line, fare, distance, ride ID, and GPS publishing state.
- Complete ride button connected to backend.
- My Rides screen with active rides and history.

### AdminAPI and AdminWeb

Implemented:

- Admin ride management reads from BookingsAPI booking collections: `ride_requests`, `trip_history`, `users`, and `drivers`.
- Admin list merges active bookings and historical trips by `rideId`.
- Admin list/detail shows passenger, driver, pickup/drop, pickup/drop coordinates, distance, vehicle type, confirmed vehicle number/model, fare, tip, OTP state, status, and timestamps.
- Admin filters accept `driver_id`, `user_id`, `vehicle_type`, and `status`.
- Admin ride actions update booking records: force complete, override fare, reassign driver, and cancel.

Admin limitation:

- Admin action endpoints update booking records but do not publish STOMP events to already-open customer/driver apps. Customer and driver apps see admin changes through booking/status reload APIs.

## 1. Search Pickup or Drop Location

Endpoint:

```http
GET /booking/maps/search?q={query}&lat={optionalLatitude}&lng={optionalLongitude}
```

Example request:

```http
GET http://35.154.15.238:9006/booking/maps/search?q=Secunderabad%20Railway%20Station&lat=17.3850&lng=78.4867
```

Example response:

```json
{
  "status": true,
  "object": [
    {
      "name": "Secunderabad Junction",
      "label": "Secunderabad Junction, Hyderabad, Telangana, India",
      "city": "Hyderabad",
      "state": "Telangana",
      "country": "India",
      "latitude": 17.4337,
      "longitude": 78.5016
    }
  ],
  "errorMsg": null
}
```

Frontend usage:

- Customer enters pickup text.
- Customer app calls `/maps/search`.
- User selects a result.
- App stores `label`, `latitude`, and `longitude`.
- Same flow is used for drop location.

## 2. Calculate Route

Endpoint:

```http
GET /booking/maps/route?pickupLat={lat}&pickupLng={lng}&dropLat={lat}&dropLng={lng}
```

Example request:

```http
GET http://35.154.15.238:9006/booking/maps/route?pickupLat=17.4337&pickupLng=78.5016&dropLat=17.4474&dropLng=78.3762
```

Example response:

```json
{
  "status": true,
  "object": {
    "distanceKm": 18.42,
    "durationMinutes": 34.71,
    "geometry": [
      { "latitude": 17.4337, "longitude": 78.5016 },
      { "latitude": 17.4351, "longitude": 78.4969 },
      { "latitude": 17.4474, "longitude": 78.3762 }
    ]
  },
  "errorMsg": null
}
```

Frontend usage:

- Customer app calls route API after pickup and drop are selected.
- `geometry` is rendered as route polyline on `flutter_map`.
- `distanceKm` is used for fare calculation and booking payload.
- `durationMinutes` is shown as estimated travel time.

## 3. Calculate Fare

Endpoint:

```http
POST /booking/calculate-fare
```

Option A: calculate fare from pickup/drop coordinates.

Request:

```json
{
  "pickupLat": 17.4337,
  "pickupLng": 78.5016,
  "dropLat": 17.4474,
  "dropLng": 78.3762
}
```

Response:

```json
{
  "status": true,
  "object": {
    "distanceKm": 18.42,
    "fares": {
      "Bike": 162.36,
      "Auto": 204.2,
      "Cab Economy": 261.04,
      "Cab Premium": 391.56,
      "Battery Cab": 540.5
    }
  },
  "errorMsg": null
}
```

Option B: calculate fare from known distance.

Request:

```json
{
  "distanceKm": 18.42,
  "vehicleType": "Cab Economy"
}
```

Response:

```json
{
  "status": true,
  "object": {
    "distanceKm": 18.42,
    "fares": {
      "Cab Economy": 261.04
    }
  },
  "errorMsg": null
}
```

## 4. Request Ride

Endpoint:

```http
POST /booking/request-ride
```

Request:

```json
{
  "userId": "user-1001",
  "pickupLocation": "Secunderabad Junction, Hyderabad, Telangana, India",
  "dropLocation": "HITEC City, Hyderabad, Telangana, India",
  "pickupLat": 17.4337,
  "pickupLng": 78.5016,
  "dropLat": 17.4474,
  "dropLng": 78.3762,
  "distanceKm": 18.42,
  "vehicleType": "Cab Economy",
  "tipAmount": 50.0,
  "totalAmount": 261.04
}
```

Response:

```json
{
  "status": true,
  "object": {
    "rideId": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
    "matchedDriverCount": 2
  },
  "errorMsg": null
}
```

Backend behavior:

- Creates `RideRequest`.
- Validates user, vehicle, pickup coordinates, and drop coordinates.
- Recalculates route distance using OSRM.
- Recalculates base `fareAmount` on the backend using `FareCalculationService`.
- Adds non-negative `tipAmount`.
- Stores `totalAmount = fareAmount + tipAmount`.
- Matches online drivers within `5 km` of pickup.
- Sends new ride request to each matching driver topic.

Driver WebSocket event:

```text
/topic/driver/{driverId}
```

Payload:

```json
{
  "rideId": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
  "pickup": "Secunderabad Junction, Hyderabad, Telangana, India",
  "drop": "HITEC City, Hyderabad, Telangana, India",
  "pickupLat": 17.4337,
  "pickupLng": 78.5016,
  "dropLat": 17.4474,
  "dropLng": 78.3762,
  "vehicle": "Cab Economy",
  "fareAmount": 261.04,
  "tipAmount": 50.0,
  "amount": 311.04,
  "distanceKm": 18.42,
  "status": "PENDING",
  "userId": "user-1001"
}
```

## 5. Driver Accepts Ride

Endpoint:

```http
POST /booking/accept-ride
```

Request:

```json
{
  "rideId": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
  "driverId": "driver-2001"
}
```

Response:

```json
{
  "status": true,
  "object": {
    "rideId": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
    "otp": "4821",
    "userId": "user-1001"
  },
  "errorMsg": null
}
```

Backend behavior:

- Ride status becomes `DRIVER_ASSIGNED`.
- OTP is generated.
- Trip history record is created.
- Customer receives driver assignment event.

Customer WebSocket event:

```text
/topic/user/{userId}
```

Payload:

```json
{
  "rideId": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
  "driverId": "driver-2001",
  "driverName": "Ravi Kumar",
  "vehicleType": "Cab Economy",
  "vehicleNumber": "TS09AB1234",
  "otp": "4821",
  "driverLat": 17.4312,
  "driverLng": 78.4981,
  "event": "driver_assigned"
}
```

## 6. Driver Sends Live Location

Endpoint:

```http
POST /booking/update-location
```

Request:

```json
{
  "driverId": "driver-2001",
  "rideId": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
  "latitude": 17.435,
  "longitude": 78.492,
  "speedMetersPerSecond": 8.3,
  "heading": 92.5,
  "accuracyMeters": 7.8
}
```

Response:

```json
{
  "status": true,
  "object": "Location updated successfully",
  "errorMsg": null
}
```

Backend behavior:

- Updates driver latest latitude/longitude in DB.
- If `rideId` is present, forwards location to the ride user.

Customer WebSocket event:

```text
/topic/user/{userId}
```

Payload:

```json
{
  "rideId": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
  "driverId": "driver-2001",
  "latitude": 17.435,
  "longitude": 78.492,
  "speedMetersPerSecond": 8.3,
  "heading": 92.5,
  "accuracyMeters": 7.8,
  "event": "driver_location_update",
  "timestamp": 1781029384000
}
```

Customer app behavior:

- Receives `driver_location_update`.
- Updates `driverLocation` in booking state.
- Moves driver marker on live tracking map.

## 7. Get Ride Status

Endpoint:

```http
GET /booking/ride-status/{rideId}
```

Example request:

```http
GET http://35.154.15.238:9006/booking/ride-status/4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d
```

Example response:

```json
{
  "status": true,
  "object": {
    "rideId": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
    "status": "DRIVER_ASSIGNED",
    "driverId": "driver-2001",
    "driverName": "Ravi Kumar",
    "vehicleNumber": "TS09AB1234",
    "vehicleType": "Cab Economy",
    "totalAmount": 261.04,
    "pickupLat": 17.4337,
    "pickupLng": 78.5016,
    "dropLat": 17.4474,
    "dropLng": 78.3762,
    "pickupLocation": "Secunderabad Junction, Hyderabad, Telangana, India",
    "dropLocation": "HITEC City, Hyderabad, Telangana, India",
    "otp": "4821"
  },
  "errorMsg": null
}
```

## 8. Get Latest Driver Location

Endpoint:

```http
GET /booking/driver-location/{driverId}
```

Example response:

```json
{
  "status": true,
  "object": {
    "driverId": "driver-2001",
    "latitude": 17.435,
    "longitude": 78.492
  },
  "errorMsg": null
}
```

Use this as fallback when WebSocket reconnects or the customer opens live tracking after assignment.

## 9. Verify OTP and Start Ride

Endpoint:

```http
POST /booking/otp-verification
```

Request:

```json
{
  "rideId": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
  "otp": "4821"
}
```

Response:

```json
{
  "status": true,
  "object": "OTP verified successfully. Ride started.",
  "errorMsg": null
}
```

Customer WebSocket event:

```json
{
  "event": "otp_verified",
  "rideId": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
  "message": "OTP verified. Ride has started."
}
```

## 10. End Ride

Endpoint:

```http
POST /booking/driver/end-ride
```

Request:

```json
{
  "rideId": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
  "driverId": "driver-2001",
  "finalAmount": 261.04
}
```

Response:

```json
{
  "status": true,
  "object": {
    "rideId": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
    "finalAmount": 261.04,
    "status": "COMPLETED"
  },
  "errorMsg": null
}
```

Customer WebSocket event:

```json
{
  "event": "ride_completed",
  "rideId": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
  "message": "Ride completed successfully",
  "finalAmount": 261.04
}
```

## 11. Cancel Ride

Customer cancel endpoint:

```http
POST /booking/user/cancel-ride
```

Request:

```json
{
  "rideId": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
  "userId": "user-1001"
}
```

## 12. Customer Booking List

Endpoint:

```http
GET /booking/user/{userId}/bookings
```

Example request:

```http
GET http://35.154.15.238:9006/booking/user/user-1001/bookings
```

Example response:

```json
{
  "status": true,
  "object": {
    "activeBookings": [
      {
        "rideId": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
        "userId": "user-1001",
        "driverId": "driver-2001",
        "status": "STARTED",
        "pickupLocation": "Secunderabad Junction, Hyderabad, Telangana, India",
        "dropLocation": "HITEC City, Hyderabad, Telangana, India",
        "pickupLat": 17.4337,
        "pickupLng": 78.5016,
        "dropLat": 17.4474,
        "dropLng": 78.3762,
        "distanceKm": 18.42,
        "vehicleType": "Cab Economy",
        "fareAmount": 261.04,
        "tipAmount": 50.0,
        "totalAmount": 311.04,
        "otp": "4821",
        "otpVerified": true,
        "createdAt": "2026-06-09T21:30:00",
        "completedAt": null
      }
    ],
    "tripHistory": [
      {
        "rideId": "old-ride-1",
        "userId": "user-1001",
        "driverId": "driver-2001",
        "status": "COMPLETED",
        "pickupLocation": "HITEC City",
        "dropLocation": "Airport",
        "distanceKm": 31.8,
        "vehicleType": "Cab Premium",
        "fareAmount": 582.4,
        "tipAmount": 50.0,
        "totalAmount": 632.4,
        "createdAt": "2026-06-08T10:20:00",
        "completedAt": "2026-06-08T11:05:00"
      }
    ]
  },
  "errorMsg": null
}
```

Customer UI:

- `MyTripsScreen` reads this endpoint.
- Active rides are shown separately from history.
- Home screen recent trips reads this same endpoint and shows the latest two bookings.

## 13. Driver Booking List

Endpoint:

```http
GET /booking/driver/{driverId}/bookings
```

Example request:

```http
GET http://35.154.15.238:9006/booking/driver/driver-2001/bookings
```

Example response:

```json
{
  "status": true,
  "object": {
    "activeBookings": [
      {
        "rideId": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
        "userId": "user-1001",
        "driverId": "driver-2001",
        "status": "STARTED",
        "pickupLocation": "Secunderabad Junction, Hyderabad, Telangana, India",
        "dropLocation": "HITEC City, Hyderabad, Telangana, India",
        "distanceKm": 18.42,
        "vehicleType": "Cab Economy",
        "fareAmount": 261.04,
        "tipAmount": 50.0,
        "totalAmount": 311.04,
        "otp": "4821",
        "createdAt": "2026-06-09T21:30:00"
      }
    ],
    "tripHistory": []
  },
  "errorMsg": null
}
```

Driver UI:

- `MyRidesScreen` reads this endpoint.
- Active rides and completed/cancelled rides are separated.
- Each card shows fare, status, pickup/drop, distance, vehicle type, and OTP if applicable.

## 14. Admin Ride Visibility

Endpoint:

```http
GET /api/v1/admin/rides?page=0&size=20&status=in_progress&vehicle_type=Cab%20Economy
```

Example response:

```json
{
  "status": true,
  "data": {
    "content": [
      {
        "ride_id": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
        "user_id": "user-1001",
        "driver_id": "driver-2001",
        "user": {
          "id": "user-1001",
          "name": "Customer Name",
          "phone": "9999999999"
        },
        "driver": {
          "id": "driver-2001",
          "name": "Ravi Kumar",
          "phone": "9888888888",
          "vehicle_number": "TS09AB1234",
          "vehicle_model": "Swift Dzire"
        },
        "pickup_location": "Secunderabad Junction, Hyderabad, Telangana, India",
        "drop_location": "HITEC City, Hyderabad, Telangana, India",
        "pickup_lat": 17.4337,
        "pickup_lng": 78.5016,
        "drop_lat": 17.4474,
        "drop_lng": 78.3762,
        "distance_km": 18.42,
        "vehicle_type": "Cab Economy",
        "vehicle_number": "TS09AB1234",
        "vehicle_model": "Swift Dzire",
        "fare_amount": 261.04,
        "tip_amount": 50.0,
        "fare": 311.04,
        "total_amount": 311.04,
        "status": "in_progress",
        "otp": "4821",
        "otp_verified": false,
        "created_at": "2026-06-09T21:30:00",
        "source": "ride_requests"
      }
    ],
    "totalElements": 1,
    "totalPages": 1,
    "currentPage": 0,
    "pageSize": 20,
    "first": true,
    "last": true
  }
}
```

Admin status mapping:

| Booking status | Admin UI status |
| --- | --- |
| `PENDING` | `scheduled` |
| `DRIVER_ASSIGNED` | `in_progress` |
| `STARTED` | `in_progress` |
| `COMPLETED` | `completed` |
| `CANCELLED` | `cancelled` |

Admin action examples:

```http
POST /api/v1/admin/rides/{rideId}/force-complete
```

```json
{
  "reason": "Driver app closed after payment collected",
  "overrideFare": 311.04
}
```

```http
POST /api/v1/admin/rides/{rideId}/reassign
```

```json
{
  "newDriverId": "driver-3002",
  "reason": "Original driver unavailable"
}
```

```http
POST /api/v1/admin/rides/{rideId}/cancel
```

```json
{
  "reason": "Customer requested admin cancellation"
}
```

Response:

```json
{
  "status": true,
  "object": "Ride cancelled successfully",
  "errorMsg": null
}
```

Driver cancel endpoint:

```http
POST /booking/driver/cancel-ride
```

Request:

```json
{
  "rideId": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
  "driverId": "driver-2001"
}
```

Response:

```json
{
  "status": true,
  "object": "Ride cancelled successfully",
  "errorMsg": null
}
```

## STOMP WebSocket Contract

Endpoint:

```text
ws://35.154.15.238:9006/ws/websocket
```

Application destination prefix:

```text
/app
```

Topic prefix:

```text
/topic
```

### Customer Register

Send:

```text
destination: /app/user/register
```

Body:

```json
{
  "id": "user-1001"
}
```

Subscribe:

```text
/topic/user/user-1001
```

Receives:

- `driver_assigned`
- `driver_location_update`
- `otp_verified`
- `ride_cancelled_by_driver`
- `ride_completed`

Customer app behavior:

- `driver_assigned` stores confirmed driver, vehicle, OTP, and driver starting location.
- `driver_location_update` moves the live driver marker.
- `otp_verified` updates live status to `STARTED`.
- `ride_cancelled_by_driver` updates live status to `CANCELLED`.
- `ride_completed` updates live status to `COMPLETED` and shows final amount when present.

### Driver Register

Send:

```text
destination: /app/driver/register
```

Body:

```json
{
  "id": "driver-2001"
}
```

Subscribe:

```text
/topic/driver/driver-2001
```

Receives:

- New ride request payload
- `ride_cancelled_by_user`
- `ride_taken`

## End-to-End Flow

1. Customer opens `BookRideScreen`.
2. Customer searches pickup using `/booking/maps/search`.
3. Customer searches drop using `/booking/maps/search`.
4. Customer app calls `/booking/maps/route`.
5. Customer app calls `/booking/calculate-fare`.
6. Customer selects vehicle.
7. Customer confirms ride using `/booking/request-ride`.
8. Backend finds nearby online drivers.
9. Backend sends new ride event to `/topic/driver/{driverId}`.
10. Driver accepts ride using `/booking/accept-ride`.
11. Backend sends `driver_assigned` to `/topic/user/{userId}`.
12. Driver app opens live trip screen and starts GPS stream.
13. Driver app posts GPS to `/booking/update-location`.
14. Backend forwards `driver_location_update` to `/topic/user/{userId}`.
15. Customer app updates live driver marker.
16. Driver verifies OTP using `/booking/otp-verification`.
17. Driver completes ride using `/booking/driver/end-ride`.
18. Customer receives `ride_completed`.

## Screen-to-API-to-Storage Linkage

This section is the practical checklist for whether the feature is truly connected end to end.

| Step | App screen/service | API/Event | Stored/Updated data | Shown to |
| --- | --- | --- | --- | --- |
| Pickup search | Customer `BookRideScreen` | `GET /booking/maps/search` | Not stored yet | Customer search results |
| Drop search | Customer `BookRideScreen` | `GET /booking/maps/search` | Not stored yet | Customer search results |
| Route preview | Customer `PickupMapScreen` | `GET /booking/maps/route` | Not stored yet | Customer route polyline, distance, ETA |
| Fare preview | Customer `VehicleScreen` | `POST /booking/calculate-fare` | Not stored yet | Customer vehicle fares |
| Confirm ride | Customer `ConfirmDetailsScreen` | `POST /booking/request-ride` | `ride_requests` | Customer ride ID, driver matching starts |
| Driver request | Driver `driver_socket_service.dart` | `/topic/driver/{driverId}` | Reads ride request payload | Driver ride request card |
| Driver accepts | Driver `RideRequestsScreen` | `POST /booking/accept-ride` | `ride_requests`, `trip_history` | Driver trip details, customer assignment event |
| Customer assigned | Customer `socket_service.dart` | `/topic/user/{userId}` event `driver_assigned` | Updates in-app booking state | Customer `LocateDriverScreen` |
| Driver OTP verify | Driver `StartTripScreen` | `POST /booking/otp-verification` | `ride_requests.status`, `trip_history.status` | Driver proceeds to live trip, customer receives started event |
| Driver GPS | Driver `LiveTripScreen` | `POST /booking/update-location` | Driver latest lat/lng | Customer live tracking marker |
| Customer tracking | Customer `LiveNavigationScreen` | `/topic/user/{userId}` event `driver_location_update` | Updates in-app booking state | Customer moving driver marker |
| Driver completes | Driver `LiveTripScreen` | `POST /booking/driver/end-ride` | `ride_requests`, `trip_history`, `driver_payment` | Customer completion event, driver history |
| Customer trips | Customer `MyTripsScreen` | `GET /booking/user/{userId}/bookings` | Reads `ride_requests`, `trip_history` | Customer active/history list |
| Driver rides | Driver `MyRidesScreen` | `GET /booking/driver/{driverId}/bookings` | Reads `ride_requests`, `trip_history` | Driver active/history list |
| Admin rides | Admin `Rides` page | `GET /api/v1/admin/rides` | Reads BookingsAPI `ride_requests`, `trip_history`, `users`, `drivers` | Admin ride list/detail |

## Booking Data Mapping

Customer selected pickup and drop are stored in `ride_requests` when `/booking/request-ride` is called:

```json
{
  "pickupLocation": "Secunderabad Junction, Hyderabad, Telangana, India",
  "dropLocation": "HITEC City, Hyderabad, Telangana, India",
  "pickupLat": 17.4337,
  "pickupLng": 78.5016,
  "dropLat": 17.4474,
  "dropLng": 78.3762,
  "distanceKm": 18.42,
  "vehicleType": "Cab Economy",
  "fareAmount": 261.04,
  "tipAmount": 50.0,
  "totalAmount": 311.04,
  "status": "PENDING"
}
```

Important: the backend recalculates `distanceKm` using OSRM and recalculates `fareAmount` using `FareCalculationService`. The customer app can send a non-negative `tipAmount`; persisted `totalAmount` is calculated as `fareAmount + tipAmount`.

When a driver accepts, the same booking details are copied into `trip_history` with:

```json
{
  "rideId": "4e0b42c5-8c62-4a47-a0a8-ff80a7b7250d",
  "userId": "user-1001",
  "driverId": "driver-2001",
  "otp": "4821",
  "status": "DRIVER_ASSIGNED",
  "timestamp": "2026-06-09T21:30:00"
}
```

When OTP is verified, both `ride_requests.status` and `trip_history.status` become `STARTED`.

When the ride completes, both records become `COMPLETED`, `trip_history.completedAt` is set, and a `driver_payment` record is created.

## Customer UI Mapping

| Customer UI | Source |
| --- | --- |
| Pickup/drop search result | `/booking/maps/search` |
| Route line on map | `/booking/maps/route` geometry |
| Fare list | `/booking/calculate-fare` |
| Confirm details | `bookingFlowProvider` pickup/drop/route/fares |
| Tip selection | `ConfirmDetailsScreen` stores `tipAmount` in `bookingFlowProvider` |
| Finding driver | `rideId` returned by `/booking/request-ride` |
| Driver assigned card | `driver_assigned` STOMP event |
| OTP shown to customer | `driver_assigned.otp` |
| Live driver marker | `driver_location_update` STOMP event |
| OTP/start status | `otp_verified` STOMP event |
| Driver cancellation status | `ride_cancelled_by_driver` STOMP event |
| Completion/final amount | `ride_completed` STOMP event |
| Live tracking bottom panel | `bookingFlowProvider` route/fare + `driver_assigned` |
| Total payable | `fareAmount + tipAmount` |
| My Trips active/history | `/booking/user/{userId}/bookings` |
| Home recent trips | `/booking/user/{userId}/bookings` |

## Driver UI Mapping

| Driver UI | Source |
| --- | --- |
| Ride request list | `/topic/driver/{driverId}` STOMP payload |
| Remove accepted-by-other request | `/topic/driver/{driverId}` STOMP `ride_taken` |
| Pickup/drop in request card | New ride payload from backend |
| Fare/distance in request card | New ride payload from backend |
| Tip in request card | `tipAmount` from new ride payload |
| Trip details after accept | `/booking/accept-ride` response plus accepted ride payload |
| OTP verification | `/booking/otp-verification` |
| Live trip map | Accepted ride pickup/drop coordinates plus device GPS |
| Live GPS publishing | `/booking/update-location` |
| Live trip status panel | Accepted ride payload and device GPS state |
| Complete trip | `/booking/driver/end-ride` |
| My Rides active/history | `/booking/driver/{driverId}/bookings` |

## Customer Screen Flow

```text
HomeScreen
  -> BookRideScreen
    -> select pickup and drop
    -> PickupMapScreen
    -> VehicleScreen
    -> ConfirmDetailsScreen
    -> LocateDriverScreen
    -> RideScreen / LiveNavigationScreen
  -> MyTripsScreen
```

Customer screen responsibilities:

| Screen | Responsibility |
| --- | --- |
| `HomeScreen` | Entry point, quick actions, recent real cab bookings. |
| `BookRideScreen` | Pickup/drop text search and selection. |
| `PickupMapScreen` | Route preview with pickup/drop markers and route polyline. |
| `VehicleScreen` | Vehicle fare selection. |
| `ConfirmDetailsScreen` | Final pickup/drop/fare/distance confirmation and ride request. |
| `ConfirmDetailsScreen` tip controls | Preset tips `Rs 20`, `Rs 50`, `Rs 100`, or no tip. |
| `LocateDriverScreen` | Waiting/assigned driver state, vehicle number, OTP. |
| `LiveNavigationScreen` | Live map with pickup/drop markers, route, driver marker, driver details, fare, distance, OTP. |
| `MyTripsScreen` | Customer active bookings and trip history. |

## Driver Screen Flow

```text
DashboardScreen
  -> RideRequestsScreen
    -> TripDetailsScreen
    -> StartTripScreen
    -> LiveTripScreen
    -> TripSummaryScreen
  -> MyRidesScreen
```

Driver screen responsibilities:

| Screen | Responsibility |
| --- | --- |
| `DashboardScreen` | Online state, request count, earnings/trip quick actions. |
| `RideRequestsScreen` | Incoming booking request cards with pickup/drop/fare/distance. |
| `RideRequestsScreen` tip display | Shows customer tip when present. |
| `TripDetailsScreen` | Accepted ride summary and OTP display. |
| `StartTripScreen` | Passenger OTP verification. |
| `LiveTripScreen` | Driver map, pickup/drop markers, live GPS publishing, fare/distance panel, complete ride. |
| `MyRidesScreen` | Driver active rides and ride history. |

## Mobile App Files

Customer app:

- `lib/features/cab_booking/data/booking_repository.dart`
- `lib/features/cab_booking/domain/map_models.dart`
- `lib/features/cab_booking/providers/booking_flow_provider.dart`
- `lib/features/cab_booking/presentation/screens/book_ride_screen.dart`
- `lib/features/cab_booking/presentation/screens/pickup_map_screen.dart`
- `lib/features/cab_booking/presentation/screens/vehicle_screen.dart`
- `lib/features/cab_booking/presentation/screens/confirm_details_screen.dart`
- `lib/features/cab_booking/presentation/screens/locate_driver_screen.dart`
- `lib/features/cab_booking/presentation/screens/live_navigation_screen.dart`
- `lib/features/cab_booking/presentation/screens/my_trips_screen.dart`
- `lib/features/home/presentation/screens/home_screen.dart`
- `lib/core/socket/socket_service.dart`

Driver app:

- `lib/core/socket/driver_socket_service.dart`
- `lib/features/dashboard/data/dashboard_repository.dart`
- `lib/features/trips/domain/ride_request.dart`
- `lib/features/trips/domain/booking_details.dart`
- `lib/features/trips/presentation/screens/ride_requests_screen.dart`
- `lib/features/trips/presentation/screens/trip_details_screen.dart`
- `lib/features/trips/presentation/screens/start_trip_screen.dart`
- `lib/features/trips/presentation/screens/live_trip_screen.dart`
- `lib/features/trips/presentation/screens/my_rides_screen.dart`

BookingsAPI:

- `src/main/java/com/rider/bookingsapi/maps/MapsController.java`
- `src/main/java/com/rider/bookingsapi/maps/MapsService.java`
- `src/main/java/com/rider/bookingsapi/maps/MapsProperties.java`
- `src/main/java/com/rider/bookingsapi/booking/controller/FareController.java`
- `src/main/java/com/rider/bookingsapi/booking/controller/UserBookingController.java`
- `src/main/java/com/rider/bookingsapi/booking/controller/DriverBookingController.java`
- `src/main/java/com/rider/bookingsapi/booking/service/UserBookingService.java`
- `src/main/java/com/rider/bookingsapi/booking/service/DriverBookingService.java`
- `src/main/java/com/rider/bookingsapi/booking/dto/BookingDetailsResponse.java`
- `src/main/java/com/rider/bookingsapi/booking/dto/NearbyVehicleResponse.java`

AdminAPI:

- `src/main/java/com/rider/admin/shared/config/BookingsMongoConfig.java`
- `src/main/java/com/rider/admin/ride/dto/BookingRideView.java`
- `src/main/java/com/rider/admin/ride/controller/RideController.java`
- `src/main/java/com/rider/admin/ride/service/RideService.java`

AdminWeb:

- `src/app/rides/rides.ts`
- `src/app/rides/rides.html`
- `src/app/rides/ride-detail-dialog/ride-detail-dialog.ts`
- `src/app/rides/ride-detail-dialog/ride-detail-dialog.html`

## Verification Status

Completed in this environment:

- BookingsAPI compile/test passed with Java 17.
- AdminAPI `compileJava` passed.
- `git diff --check` passed.
- API contracts and STOMP destinations are wired through code.
- Customer, driver, and admin UI screens are connected to the booking APIs/events/read models.

Not completed in this environment:

- Flutter package refresh.
- Flutter static analysis.
- Emulator/device runtime testing.
- AdminWeb Angular build.
- AdminAPI full test run with MongoDB available.

Reason:

```text
flutter : The term 'flutter' is not recognized as the name of a cmdlet, function, script file, or operable program.
```

AdminWeb build was not run because `node_modules` is not installed in `Rider_AdminWeb`.

AdminAPI `test` was blocked because local MongoDB was not running on `localhost:27017`; `compileJava` passed.

Required mobile verification on a Flutter machine:

```powershell
cd Rider_CustomerApp
flutter pub get
flutter analyze
flutter run

cd ..\Rider_DriverApp
flutter pub get
flutter analyze
flutter run
```

## Development Commands

Backend:

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-17.0.16.8-hotspot'
.\gradlew.bat test
```

Customer app:

```powershell
cd Rider_CustomerApp
flutter pub get
flutter analyze
```

Driver app:

```powershell
cd Rider_DriverApp
flutter pub get
flutter analyze
```

Admin API:

```powershell
cd Rider_AdminAPI
$env:BOOKINGS_MONGO_URI='mongodb://admin:Siva123@35.154.15.238:27017/rider?authSource=admin'
.\gradlew.bat compileJava
```

Admin Web:

```powershell
cd Rider_AdminWeb
npm install
npm run build
```

## Production Notes

- Public Photon, OSRM, and OpenStreetMap tile endpoints are suitable for development/demo only.
- For production, use self-hosted or paid hosted services for geocoding, routing, and map tiles.
- Do not run customer-facing autocomplete directly against public Nominatim.
- Add rate limiting and caching to `/booking/maps/search`.
- Add permission entries when Android/iOS platform folders are generated:
  - Android: `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`
  - iOS: `NSLocationWhenInUseUsageDescription`
- For higher tracking quality, publish location every `5-10 seconds` or every `10-25 meters`, whichever comes first.
- For privacy, stop driver GPS streaming immediately after ride completion or cancellation.
