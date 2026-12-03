# Food Delivery Admin Web and Backend — End-to-End Documentation

## 1. Architecture

The platform contains one Flutter customer application, one Angular admin application, and one shared Spring Boot modular-monolith backend:

```text
Flutter Customer App ---- REST/WebSocket ----+
                                             |
Angular Admin Web ------ REST/JWT -----------+--> Spring Boot Backend
                                                   |-- MongoDB
                                                   |-- Redis
                                                   |-- Kafka
                                                   `-- Razorpay
```

No separate admin backend, API gateway, Eureka, Config Server, or separate database is used. Admin code is located under `com.fooddelivery.customer.admin` and reuses customer-domain models and infrastructure.

## 2. Applications

| Application | Location | Technology |
|---|---|---|
| Backend | `food-delivery-platform/backend` | Java 21, Spring Boot, Spring Security, MongoDB, Redis, Kafka, WebSocket |
| Customer mobile | `food-delivery-platform/mobile` | Flutter/Dart |
| Admin web | `food-delivery-platform/admin-web` | Angular 17, TypeScript, Angular Material, Reactive Forms, RxJS, Signals, SCSS |

## 3. Running locally

Start MongoDB, Redis, and Kafka using `docker-compose.yml`, then build the backend with Java 21:

```powershell
cd food-delivery-platform/backend
mvn -Pdev clean test package
java -jar target/customer-backend-0.0.1-SNAPSHOT.jar
```

Run the admin web application:

```powershell
cd food-delivery-platform/admin-web
npm ci
npm start
```

The frontend expects the backend at `http://localhost:8080/api/v1`. Change `src/app/core/environment.ts` for another deployment URL.

Development admin credentials are seeded only under the `dev` Spring profile:

```text
Email: admin@fooddelivery.com
Password: Admin@123
```

Replace or disable this account outside development.

## 4. Authentication and authorization

Admin login uses `POST /api/v1/auth/login`. The response contains `accessToken`, `refreshToken`, `role`, and `roles`. The Angular application rejects sessions without `ADMIN`, protects authenticated routes with `adminGuard`, adds bearer tokens through `authInterceptor`, and attempts one refresh after an HTTP 401. Failed refresh clears the session and returns to login.

Spring Security independently enforces `ROLE_ADMIN` for every `/api/v1/admin/**` endpoint. Angular protection is not considered a security boundary.

## 5. Admin modules

The Angular sidebar and shared backend support:

- Dashboard and 30-day charts
- Restaurants and restaurant status
- Categories and ordering/status
- Food items, availability, recommendation and bestseller fields
- Customers and account status
- Orders, valid status transitions, cancellation, delivery assignment and WebSocket updates
- Payments and Razorpay refunds
- Coupons, offers and coupon-usage reporting
- Review visibility moderation
- Delivery partners and availability
- Support tickets, replies, status and priority
- Targeted, city-wide and global notifications
- Reports, analytics and streamed CSV downloads
- Application settings
- Audit logs
- Admin profile and password changes
- Image upload for catalog forms

## 6. Dashboard and analytics

`GET /api/v1/admin/dashboard` calculates customer, restaurant, order, payment, refund and revenue summaries. It also returns order/payment breakdowns, payment-method distribution, daily orders, revenue trend, top restaurants, top food items, recent orders, recent customers and recent payments.

Dashboard results are cached in Redis under `admin:dashboard:summary` for two minutes. MongoDB remains the source of truth. Admin writes evict the dashboard cache, and dashboard requests fall back to MongoDB when Redis is unavailable.

`GET /api/v1/admin/analytics` accepts optional ISO-8601 `startDate` and `endDate` values and returns GMV, platform revenue, average order value, repeat-customer rate, cancellation rate, payment-failure rate and trend/breakdown data.

## 7. Resource management and filtering

Resource list APIs use server-side paging and accept `page`, `size`, `search`, `sort`, `direction`, `status`, `restaurantId`, `customerId`, `categoryId`, `foodType`, `paymentMethod`, `paymentStatus`, `orderStatus`, `city`, `available`, `active`, `minimumAmount`, `maximumAmount`, `startDate`, and `endDate` where applicable.

The maximum page size is 100. The Angular list screens never load the complete collection for normal browsing.

## 8. Order status integration

Valid delivery progression is enforced by the backend:

```text
PAYMENT_PENDING -> PLACED -> CONFIRMED -> PREPARING
-> READY_FOR_PICKUP -> PICKED_UP -> OUT_FOR_DELIVERY -> DELIVERED
```

Cancellation is permitted only from supported pre-delivery states. Refund progression uses `REFUND_PENDING` and `REFUNDED`. An accepted admin status change:

1. Updates MongoDB.
2. Evicts cached dashboard data.
3. Persists an admin audit record.
4. Persists a customer notification.
5. Publishes `ORDER_STATUS_CHANGED` to Kafka.
6. Publishes the order update to `/topic/orders/{orderId}` over WebSocket.

Invalid transitions return HTTP 409 with `INVALID_STATUS_TRANSITION`.

## 9. Razorpay refund workflow

`POST /api/v1/admin/payments/{paymentId}/refund` validates that the payment succeeded, prevents duplicate refunds, validates the refund amount, calls Razorpay using the existing configured credentials, persists a refund, updates payment/order state, notifies the customer, publishes a Kafka event, emits a WebSocket update, evicts cached statistics and writes an audit record.

Razorpay secrets are backend-only and never returned to Angular. A real refund requires a successful Razorpay payment ID and network access.

## 10. Notifications and FCM preparation

Admin notifications support `ALL`, `CITY`, and selected-customer targeting. Each recipient receives a MongoDB notification and Kafka notification event. `PushNotificationGateway` is the replaceable FCM boundary. It is disabled by `app.firebase.enabled=false` until Firebase Admin credentials and an adapter are supplied.

## 11. Reports and CSV

Reports are available for orders, payments, customers, restaurants, refunds, and coupon usage. Filters are applied on the backend. CSV responses use a streaming response so the full export is not assembled in browser memory.

## 12. Audit and security

Audit records contain `adminId`, action, module, entity ID, sanitized old/new values, remote IP address and timestamp. Passwords, tokens and provider secrets are removed before persistence. Backend security also includes BCrypt, stateless JWT authentication, CORS configuration, rate limiting, secure headers, validation and correlation IDs.

## 13. Build and test verification

The verified development state is:

- Backend: Java compilation passed; 11 tests passed.
- Admin web: Angular production build passed; 4 headless Chrome tests passed.
- Java formatting: Spotless/Google Java Format passed.
- Angular formatting: Prettier passed.

Runtime integration requires MongoDB, Redis and Kafka to be running. At the last verification Docker Desktop and ports 27017, 6379 and 9092 were unavailable, so external-service runtime verification was not claimed. A real Razorpay refund was not executed without an eligible successful payment.

## 14. Deployment checklist

1. Select the Maven profile (`dev`, `local`, or `prod`) during packaging.
2. Review the matching `application.<profile>.properties` file.
3. Replace development admin credentials.
4. Confirm MongoDB, Redis and Kafka connectivity.
5. Configure valid Razorpay keys and webhook secret.
6. Configure allowed origins for the deployed Angular domain.
7. Build Angular with `npm ci && npm run build`.
8. Build and test the backend with `mvn clean test package`.
9. Serve Angular over HTTPS and proxy `/api` and WebSocket traffic to Spring Boot.
10. Perform login, CRUD, order-status, notification, refund and report smoke tests.
