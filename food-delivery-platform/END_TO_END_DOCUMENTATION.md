# Food Delivery Customer Platform — End-to-End Documentation

## 1. Purpose

This repository contains an original food-delivery customer product implemented as one Flutter application and one Spring Boot modular monolith. It supports customer identity, restaurant discovery, location selection, cart pricing, coupons, checkout snapshots, Razorpay payments, orders, refunds, tracking, reviews, favorites, notifications, and profile management.

The implementation does not copy branding or proprietary assets from any existing delivery platform.

## 2. Repository layout

```text
food-delivery-platform/
├── backend/                 Spring Boot API
│   ├── src/main/java/com/fooddelivery/customer/
│   ├── src/main/resources/
│   ├── src/test/
│   ├── Dockerfile
│   └── pom.xml
├── mobile/                  Flutter customer application
│   ├── lib/core/
│   ├── lib/features/
│   ├── lib/shared/
│   ├── android/
│   ├── ios/
│   └── test/
├── docker-compose.yml
└── README.md
```

## 3. Technology

Backend:

- Java 21 target and Spring Boot 3
- Spring Web, Security, Validation and Actuator
- Spring Data MongoDB
- Spring Data Redis for active carts, OTPs, refresh sessions and checkout snapshots
- Spring Kafka for asynchronous events where enabled
- STOMP/WebSocket order updates
- JWT access and refresh tokens
- BCrypt password hashing
- Razorpay REST integration and HMAC verification
- Maven and Docker

Mobile:

- Flutter and Dart
- Riverpod state management
- Dio HTTP client
- Flutter Secure Storage
- Razorpay Flutter checkout
- Flutter Map, OpenStreetMap, Photon, OSRM and Geolocator
- Image Picker

## 4. Backend architecture

The backend is one deployable application with module boundaries under `com.fooddelivery.customer`:

```text
auth → customer/profile → address
catalog → category/restaurant/food/search/favorite
cart → coupon → checkout → order → payment
order → delivery/review/notification
common/security/config/exception
redis/kafka/maps
```

Controllers own HTTP contracts, services enforce business rules, repositories own MongoDB access, and DTOs prevent controller responses from exposing internal persistence fields.

## 5. End-to-end customer journeys

### 5.1 First launch and authentication

1. Flutter displays a splash screen.
2. First-time users see persistent onboarding.
3. A customer registers with name, email, mobile and password, or logs in with email/mobile and password.
4. The backend hashes passwords with BCrypt and returns access and refresh JWTs.
5. Flutter stores tokens in secure storage and Dio attaches the access token to authenticated requests.
6. Refresh tokens are rotated and can be revoked during logout.
7. Password recovery requests an OTP, verifies it, receives a short-lived verification token, and resets the password.

### 5.2 Location and address

1. The customer grants foreground location permission or searches manually.
2. Flutter displays OpenStreetMap tiles and a movable pin.
3. Search calls the backend Photon proxy; current/map coordinates call reverse geocoding.
4. The customer completes house, street, area and postal information.
5. The backend saves customer-owned coordinates and address fields in MongoDB.
6. A customer can keep multiple addresses and select one default address.

### 5.3 Discovery

1. Home loads categories, recommended, popular, top-rated and nearby restaurants, offers, popular foods, previous foods and favorites.
2. Restaurant listing supports paging, rating, vegetarian and delivery-time filters plus sorting.
3. Universal search returns restaurants, foods and categories.
4. Restaurant details show menu items, offers and reviews.
5. Food details include effective price, type, variants, add-ons and reviews.

### 5.4 Cart and coupon

1. The customer selects a food item.
2. Customizable foods open variant and add-on selection.
3. The backend loads current food prices and calculates every item amount.
4. A cart may contain food from only one restaurant.
5. The backend calculates subtotal, discount, tax, delivery, packing, platform fee and grand total.
6. Coupon validation checks activity dates, restaurant, minimum order, global usage and per-customer usage.
7. Coupon usage is recorded only after successful payment and is idempotent per order.

Flutter never supplies or decides the final payable total.

### 5.5 Checkout and order creation

1. Flutter selects an address and calls `POST /api/v1/checkout` with an idempotency key.
2. The backend verifies address ownership, non-empty cart, restaurant state, food availability, prices and coupon validity.
3. A 15-minute checkout snapshot is created with a session ID and calculated cart.
4. Flutter sends that session ID to `POST /api/v1/orders`.
5. The backend rejects expired sessions, changed addresses or carts changed after review.
6. A unique internal order is stored in `PAYMENT_PENDING` state.

### 5.6 Razorpay payment

1. Flutter calls the backend payment-create endpoint for the internal order.
2. The backend creates a Razorpay order using backend-only credentials.
3. Flutter receives the public key ID, provider order ID, paise amount and currency.
4. Razorpay native checkout handles UPI/card/net-banking payment.
5. Flutter sends payment ID, order ID and signature to the backend.
6. The backend performs constant-time HMAC-SHA256 signature verification.
7. Only successful backend verification marks payment `SUCCESS` and order `PLACED`.
8. Duplicate creation, verification and webhook delivery are handled idempotently.
9. Webhooks validate `X-Razorpay-Signature` and persist processed event IDs.

The build currently imports the shared Razorpay test key ID and secret from the rail backend properties. The mobile application never contains the secret.

### 5.7 Order lifecycle and tracking

```text
PAYMENT_PENDING → PLACED → CONFIRMED → PREPARING
→ READY_FOR_PICKUP → PICKED_UP → OUT_FOR_DELIVERY → DELIVERED
```

- Flutter shows order success after backend payment verification.
- Order detail refreshes order and delivery state periodically.
- Backend also publishes status messages to `/topic/orders/{orderId}`.
- Delivery assignment and coordinate updates are role-restricted.
- Only the owning customer can retrieve an order or its tracking record.

### 5.8 Cancellation and refund

- An unpaid cancellable order moves to `CANCELLED`.
- Cancelling a successfully paid order moves it to `REFUND_PENDING`.
- Refund creation calls Razorpay using the captured provider payment ID.
- Successful refund stores the provider refund ID and moves payment/order to `REFUNDED`.
- Repeated refund requests return the existing refunded payment.

### 5.9 Reviews and account

- Only delivered orders can be reviewed.
- Ratings must be 1–5.
- Customers can create, update and delete their own reviews.
- Profile supports editable customer details, password changes and JPEG/PNG/WebP image upload up to 5 MB.
- Profile navigation includes orders, addresses, favorites, coupons, payment history, notifications, help and settings.

## 6. Security and reliability

- Stateless Spring Security
- JWT authentication and role authorization
- BCrypt work factor 12
- Request validation and centralized errors
- CORS currently allows all origin patterns as requested for development
- Correlation IDs and secure response headers
- Rate limiting backed by the configured Redis implementation
- Idempotency keys for checkout, order and payment creation
- Constant-time payment signature comparison
- Durable Razorpay webhook deduplication
- Customer ownership checks for addresses, orders, reviews, notifications and delivery tracking
- Secrets are not returned by APIs or logged

## 7. Persistence

MongoDB collections include:

```text
customers, addresses, categories, restaurants, food_items,
coupons, coupon_usages, favorites, orders, payments,
payment_webhook_events, reviews, notifications,
delivery_tracking, processed_events
```

Redis keys include active cart, OTP, refresh-token, checkout, search and rate-limit data. Kafka consumers are disabled in development/local configuration unless explicitly enabled.

## 8. Configuration and build

Maven selects configuration while packaging:

```powershell
mvn clean verify -Pdev
mvn clean verify -Plocal
mvn clean verify -Pprod
```

The default Maven profile is `dev`. Filtered `application.properties` activates and imports one of:

```text
application.dev.properties
application.local.properties
application.prod.properties
```

The configured rail credential property file must exist while packaging because the Maven properties plugin reads the shared Razorpay values from it.

Flutter:

```powershell
flutter pub get
flutter analyze
flutter test
flutter run --dart-define=API_BASE_URL=http://10.0.2.2:8080
```

## 9. Docker

`docker-compose.yml` defines MongoDB, Redis, Kafka and the backend. The backend Dockerfile packages the production Maven profile and runs on Java 21.

```powershell
docker compose up --build
```

## 10. Verification status

At the latest verification:

- Backend compiled and produced an executable JAR.
- Seven backend unit tests passed.
- Flutter analyzer reported no issues.
- Flutter widget tests passed.
- Shared Razorpay credentials authenticated successfully through a read-only request.
- Photon search and OSRM routing returned live results.
- No real customer payment was created during verification.
- Kafka and Redis expansion/integration testing was intentionally excluded from the latest work scope.

