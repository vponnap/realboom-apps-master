# Food Delivery Backend API Documentation

## Admin API

Every admin endpoint requires a bearer token for an account with the `ADMIN` role. The development profile seeds `admin@fooddelivery.com`; replace the development password outside local use.

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/api/v1/admin/dashboard` | Cached operational, revenue, trend and breakdown dashboard |
| `GET` | `/api/v1/admin/{resource}` | Page, search, filter, and sort a resource |
| `GET` | `/api/v1/admin/{resource}/{id}` | Fetch one resource |
| `POST` | `/api/v1/admin/{resource}` | Create an allowed resource |
| `PUT` | `/api/v1/admin/{resource}/{id}` | Update an allowed resource |
| `DELETE` | `/api/v1/admin/{resource}/{id}` | Delete an allowed resource |
| `PATCH` | `/api/v1/admin/orders/{id}/status` | Validate and apply an order status transition |
| `GET` | `/api/v1/admin/analytics` | Platform analytics summary |
| `GET` | `/api/v1/admin/reports/{report}` | Filtered report data |
| `GET` | `/api/v1/admin/reports/{report}/csv` | Stream a filtered CSV report |
| `GET` | `/api/v1/admin/audit-logs?page=0&size=20` | Paged admin mutations |
| `PATCH` | `/api/v1/admin/{resource}/{id}/status` | Restaurant/category/food/customer/delivery status |
| `POST` | `/api/v1/admin/payments/{paymentId}/refund` | Initiate an eligible Razorpay refund |
| `POST` | `/api/v1/admin/orders/{orderId}/assign-delivery` | Assign an available delivery partner |
| `PATCH` | `/api/v1/admin/reviews/{id}/status` | Hide or restore a review |
| `POST` | `/api/v1/admin/support-tickets/{id}/reply` | Reply and update ticket status/priority |
| `POST` | `/api/v1/admin/notifications/send` | Send selected, city or global notifications |
| `POST` | `/api/v1/admin/uploads/images` | Upload an admin catalog image |
| `GET/PUT` | `/api/v1/admin/profile` | Read or update the admin profile |
| `PUT` | `/api/v1/admin/profile/password` | Change the admin password |

Supported resources are `restaurants`, `categories`, `foods`, `customers`, `admin-users`, `orders`, `payments`, `coupons`, `offers`, `refunds`, `reviews`, `delivery-partners`, `support-tickets`, `notifications`, and `settings`. List parameters include `page`, `size` (maximum 100), `search`, `status`, `sort`, `direction`, `restaurantId`, `customerId`, `categoryId`, `foodType`, `paymentMethod`, `paymentStatus`, `orderStatus`, `city`, `available`, `active`, `minimumAmount`, `maximumAmount`, `startDate`, and `endDate`.

Order-status updates persist an audit entry, create a customer notification, and publish the existing WebSocket update. Invalid transitions return HTTP `409`.

### Admin login

```http
POST /api/v1/auth/admin/login
Content-Type: application/json

{"identifier":"admin@fooddelivery.com","password":"Admin@123"}
```

Admin accounts are stored in the separate `admin_users` collection. The response contains `role`, `roles`, `accessToken`, `refreshToken`, and expiry. All following examples require `Authorization: Bearer <accessToken>`.

Admin registration uses `POST /api/v1/auth/admin/register` with `firstName`, `lastName`, `email`, `mobile`, and `password`. Admin refresh and logout use `/api/v1/auth/admin/refresh` and `/api/v1/auth/admin/logout`. Customer authentication remains under `/api/v1/auth/register`, `/login`, `/refresh`, and `/logout`.

### Paging and filtering example

```http
GET /api/v1/admin/orders?page=0&size=20&search=FD-2026&orderStatus=PREPARING&paymentStatus=SUCCESS&minimumAmount=200&startDate=2026-08-01T00:00:00Z&endDate=2026-08-31T23:59:59Z&sort=createdAt&direction=desc
```

### Order status

```http
PATCH /api/v1/admin/orders/{orderId}/status
Content-Type: application/json

{"status":"READY_FOR_PICKUP"}
```

### Refund

```http
POST /api/v1/admin/payments/{paymentId}/refund
Content-Type: application/json

{"amount":499.00,"reason":"Order cancelled by restaurant"}
```

Omit `amount` to refund the complete payment. Duplicate refunds return the existing persisted refund.

### Delivery assignment

```http
POST /api/v1/admin/orders/{orderId}/assign-delivery
Content-Type: application/json

{"deliveryPartnerId":"partner-id"}
```

### Notification broadcast

```http
POST /api/v1/admin/notifications/send
Content-Type: application/json

{
  "targetType":"CITY",
  "city":"Bengaluru",
  "customerIds":[],
  "title":"Service update",
  "message":"Delivery times may be longer tonight.",
  "type":"ADMIN",
  "referenceId":"campaign-2026-08"
}
```

### Support reply

```http
POST /api/v1/admin/support-tickets/{ticketId}/reply
Content-Type: application/json

{"reply":"The refund has been initiated.","status":"IN_PROGRESS","priority":"HIGH"}
```

### Reports

Supported report names are `orders`, `payments`, `customers`, `restaurants`, `refunds`, and `coupon-usages`.

```http
GET /api/v1/admin/reports/payments?startDate=2026-08-01T00:00:00Z&endDate=2026-08-31T23:59:59Z&paymentStatus=SUCCESS
GET /api/v1/admin/reports/payments/csv?startDate=2026-08-01T00:00:00Z&endDate=2026-08-31T23:59:59Z
```

### Image upload

```http
POST /api/v1/admin/uploads/images
Content-Type: multipart/form-data

image=<JPEG, PNG or WebP file>
```

### Common admin errors

| HTTP | Code | Meaning |
|---|---|---|
| 400 | `ADMIN_PAYLOAD_INVALID` | Request data cannot be mapped |
| 400 | `INVALID_ORDER_STATUS` | Unknown order status |
| 400 | `REFUND_AMOUNT_INVALID` | Refund amount is outside the payment range |
| 401 | `UNAUTHORIZED` | Missing, invalid or expired authentication |
| 403 | `ACCOUNT_INACTIVE` | Account is suspended/deactivated or lacks admin access |
| 404 | `ADMIN_ENTITY_NOT_FOUND` | Requested resource does not exist |
| 409 | `INVALID_STATUS_TRANSITION` | Order transition is not permitted |
| 409 | `PAYMENT_NOT_REFUNDABLE` | Payment is not successful/refundable |
| 409 | `DELIVERY_PARTNER_UNAVAILABLE` | Partner is inactive or unavailable |

## 1. Basics

Default local base URL:

```text
http://localhost:8080
```

API prefix:

```text
/api/v1
```

Unless marked public, endpoints require:

```http
Authorization: Bearer <access-token>
Content-Type: application/json
X-Correlation-ID: optional-client-correlation-id
```

Checkout, order creation and payment creation also require:

```http
Idempotency-Key: <unique-operation-key>
```

## 2. Response envelopes

Success:

```json
{
  "success": true,
  "message": "Success message",
  "data": {},
  "timestamp": "2026-08-30T10:00:00Z"
}
```

Error:

```json
{
  "success": false,
  "code": "BUSINESS_ERROR_CODE",
  "message": "Human-readable message",
  "details": {},
  "timestamp": "2026-08-30T10:00:00Z"
}
```

Paged data uses Spring page fields including `content`, `number`, `size`, `totalElements`, `totalPages`, `first` and `last`.

## 3. Authentication — public

### `POST /api/v1/auth/register`

```json
{
  "firstName": "Asha",
  "lastName": "Rao",
  "email": "asha@example.com",
  "mobile": "9876543210",
  "password": "StrongPassword123"
}
```

Returns `customerId`, `firstName`, `accessToken`, `refreshToken`, token type and expiry.

### `POST /api/v1/auth/login`

`identifier` accepts email or mobile.

```json
{
  "identifier": "asha@example.com",
  "password": "StrongPassword123"
}
```

### `POST /api/v1/auth/refresh`

```json
{ "refreshToken": "<refresh-token>" }
```

Rotates the refresh token and returns a new authenticated session.

### `POST /api/v1/auth/logout`

```json
{ "refreshToken": "<refresh-token>" }
```

Revokes the supplied refresh session.

### Account recovery

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/v1/auth/forgot-password` | Send password-reset OTP |
| POST | `/api/v1/auth/otp/request` | Request email/mobile verification OTP |
| POST | `/api/v1/auth/otp/verify` | Verify OTP and receive verification token |
| POST | `/api/v1/auth/reset-password` | Set new password using verification token |

Forgot password:

```json
{ "destination": "asha@example.com" }
```

OTP verification:

```json
{
  "destination": "asha@example.com",
  "purpose": "PASSWORD_RESET",
  "otp": "123456"
}
```

Reset password:

```json
{
  "destination": "asha@example.com",
  "verificationToken": "<verification-token>",
  "newPassword": "NewStrongPassword123"
}
```

## 4. Profile

| Method | Path | Description |
|---|---|---|
| GET | `/api/v1/profile` | Current profile |
| PUT | `/api/v1/profile` | Update profile |
| PUT | `/api/v1/profile/password` | Change password |
| POST | `/api/v1/profile/image` | Upload profile image |

Update profile:

```json
{
  "firstName": "Asha",
  "lastName": "Rao",
  "dateOfBirth": "1995-04-12",
  "gender": "FEMALE",
  "profileImage": "https://example/image.jpg"
}
```

Password change:

```json
{
  "currentPassword": "CurrentPassword123",
  "newPassword": "NewPassword123"
}
```

Image upload uses `multipart/form-data` with part name `image`. Allowed types: JPEG, PNG, WebP. Maximum: 5 MB.

## 5. Addresses

| Method | Path | Description |
|---|---|---|
| GET | `/api/v1/addresses` | All customer addresses |
| GET | `/api/v1/addresses/{id}` | One owned address |
| POST | `/api/v1/addresses` | Add address |
| PUT | `/api/v1/addresses/{id}` | Update address |
| DELETE | `/api/v1/addresses/{id}` | Delete address |
| PUT | `/api/v1/addresses/{id}/default` | Make default |

```json
{
  "addressType": "HOME",
  "houseNumber": "12-34",
  "building": "Lake View",
  "street": "Main Road",
  "landmark": "Near Metro",
  "area": "Madhapur",
  "city": "Hyderabad",
  "state": "Telangana",
  "country": "India",
  "postalCode": "500081",
  "latitude": 17.4483,
  "longitude": 78.3915,
  "isDefault": true
}
```

`addressType`: `HOME`, `WORK`, `OTHER`.

## 6. Home, category, restaurant and food

| Method | Path | Description |
|---|---|---|
| GET | `/api/v1/home?lat=&lng=` | Dashboard sections |
| GET | `/api/v1/categories` | Active categories |
| GET | `/api/v1/categories/{id}` | Category details |
| GET | `/api/v1/categories/{id}/restaurants` | Category restaurants |
| GET | `/api/v1/categories/{id}/foods` | Category foods |
| GET | `/api/v1/restaurants` | Filtered paged restaurants |
| GET | `/api/v1/restaurants/{id}` | Restaurant and menu |
| GET | `/api/v1/restaurants/{id}/menu` | Available menu |
| GET | `/api/v1/restaurants/{id}/offers` | Applicable offers |
| GET | `/api/v1/restaurants/{id}/reviews` | Reviews |
| GET | `/api/v1/restaurants/nearby` | Geo-near restaurants |
| GET | `/api/v1/foods/{id}` | Food, restaurant and food reviews |

Restaurant query parameters:

```text
page=0
size=20
rating=4.0
veg=true
deliveryTime=30
cuisine=South Indian
sort=rating|delivery_time|price_asc|price_desc|popularity
```

Nearby query:

```text
/api/v1/restaurants/nearby?lat=17.4483&lng=78.3915&radius=5
```

Radius is capped at 25 km.

## 7. Search

| Method | Path | Description |
|---|---|---|
| GET | `/api/v1/search?q=biryani&city=Hyderabad` | Universal results |
| GET | `/api/v1/search/suggestions?q=bir&city=Hyderabad` | Suggestions |
| GET | `/api/v1/search/popular?city=Hyderabad` | Popular searches |

Search results contain restaurant, food and category DTO lists.

## 8. Maps

| Method | Path | Description |
|---|---|---|
| GET | `/api/v1/maps/search?q=&lat=&lng=` | Photon place search |
| GET | `/api/v1/maps/reverse?lat=&lng=` | Reverse geocode |
| GET | `/api/v1/maps/route?fromLat=&fromLng=&toLat=&toLng=` | OSRM driving route |

Route responses include `distanceKm`, `durationMinutes` and geometry points.

## 9. Favorites

| Method | Path |
|---|---|
| POST | `/api/v1/favorites/restaurants/{restaurantId}` |
| DELETE | `/api/v1/favorites/restaurants/{restaurantId}` |
| GET | `/api/v1/favorites/restaurants` |
| POST | `/api/v1/favorites/foods/{foodId}` |
| DELETE | `/api/v1/favorites/foods/{foodId}` |
| GET | `/api/v1/favorites/foods` |

Add operations are idempotent for the customer/target/type combination.

## 10. Cart and coupons

| Method | Path | Description |
|---|---|---|
| GET | `/api/v1/cart` | Calculated active cart |
| POST | `/api/v1/cart/items` | Add/configure item |
| PUT | `/api/v1/cart/items/{foodId}` | Change quantity/customization |
| DELETE | `/api/v1/cart/items/{foodId}` | Remove item |
| DELETE | `/api/v1/cart` | Clear cart |
| POST | `/api/v1/cart/apply-coupon` | Apply coupon |
| DELETE | `/api/v1/cart/coupon` | Remove coupon |
| GET | `/api/v1/coupons` | Available coupons |

Add item:

```json
{
  "foodItemId": "food-id",
  "quantity": 2,
  "variant": "Large",
  "addons": ["Extra Cheese"]
}
```

Update item:

```json
{
  "quantity": 3,
  "variant": "Large",
  "addons": ["Extra Cheese", "Extra Sauce"]
}
```

Apply coupon:

```json
{ "code": "WELCOME50" }
```

Cart responses contain server-calculated `subtotal`, `discount`, `tax`, `deliveryFee`, `packingCharge`, `platformFee` and `grandTotal`.

## 11. Checkout

### `POST /api/v1/checkout`

Requires `Idempotency-Key`.

```json
{ "addressId": "address-id" }
```

Returns:

- `checkoutSessionId`
- restaurant DTO
- immutable reviewed cart values
- address snapshot
- estimated delivery minutes
- 15-minute expiry

### `GET /api/v1/checkout`

Returns the active checkout session or `CHECKOUT_EXPIRED`.

## 12. Orders

| Method | Path | Description |
|---|---|---|
| POST | `/api/v1/orders` | Create payment-pending order |
| GET | `/api/v1/orders?page=0&size=20` | Customer order history |
| GET | `/api/v1/orders/{id}` | Order details |
| POST | `/api/v1/orders/{id}/cancel` | Cancel/initiate refund |
| POST | `/api/v1/orders/{id}/reorder` | Restore items to cart |

Order creation requires `Idempotency-Key`:

```json
{
  "checkoutSessionId": "checkout-session-id",
  "addressId": "address-id",
  "specialInstructions": "Call on arrival"
}
```

Order statuses:

```text
PAYMENT_PENDING, PLACED, CONFIRMED, PREPARING,
READY_FOR_PICKUP, PICKED_UP, OUT_FOR_DELIVERY,
DELIVERED, CANCELLED, REFUND_PENDING, REFUNDED
```

Payment statuses: `PENDING`, `SUCCESS`, `FAILED`, `REFUNDED`.

## 13. Payments and refunds

### `POST /api/v1/payments/create`

Requires `Idempotency-Key`.

```json
{ "internalOrderId": "order-id" }
```

Returns internal payment ID, Razorpay order ID, paise amount, `INR`, and public Razorpay key ID.

### `POST /api/v1/payments/verify`

```json
{
  "razorpayPaymentId": "pay_xxx",
  "razorpayOrderId": "order_xxx",
  "razorpaySignature": "signature"
}
```

### `GET /api/v1/payments/history?page=0&size=20`

Returns paged payment DTOs.

### `POST /api/v1/payments/orders/{orderId}/refund`

Refunds a successfully paid owned order and records the Razorpay refund ID. Repeated calls are idempotent after success.

### `POST /api/v1/webhooks/razorpay` — public webhook

Required header:

```http
X-Razorpay-Signature: <webhook-hmac>
X-Razorpay-Event-Id: <optional-provider-event-id>
```

Handled events include captured/paid and failed payments. Event IDs or payload hashes prevent duplicate processing.

## 14. Reviews

| Method | Path |
|---|---|
| POST | `/api/v1/reviews` |
| PUT | `/api/v1/reviews/{id}` |
| DELETE | `/api/v1/reviews/{id}` |
| GET | `/api/v1/restaurants/{restaurantId}/reviews` |

```json
{
  "orderId": "delivered-order-id",
  "foodItemId": "optional-food-id",
  "rating": 5,
  "comment": "Fresh and well packed",
  "images": []
}
```

Only delivered orders can be reviewed. Updates/deletes require ownership.

## 15. Notifications

| Method | Path |
|---|---|
| GET | `/api/v1/notifications?page=0` |
| PUT | `/api/v1/notifications/{id}/read` |
| PUT | `/api/v1/notifications/read-all` |

Notification responses contain ID, title, message, type, reference ID, read state and creation time.

## 16. Delivery and real-time status

| Method | Path | Access |
|---|---|---|
| GET | `/api/v1/delivery/orders/{orderId}` | Owning customer |
| POST | `/api/v1/delivery/orders/{orderId}/assign` | Admin/restaurant owner |
| PUT | `/api/v1/delivery/orders/{orderId}/location` | Admin/delivery partner |

Assignment:

```json
{
  "partnerId": "partner-id",
  "name": "Ravi",
  "mobile": "9876543210"
}
```

Location:

```json
{
  "latitude": 17.4483,
  "longitude": 78.3915,
  "state": "OUT_FOR_DELIVERY"
}
```

STOMP endpoint:

```text
/ws/orders
```

Customer subscription destination:

```text
/topic/orders/{orderId}
```

Status events contain order ID, order status, payment status and timestamp.

## 17. Health and operations

Public:

```text
GET /actuator/health
GET /actuator/info
```

Configured actuator exposure also includes metrics, subject to Spring Security rules.

## 18. Common error codes

Representative codes:

```text
VALIDATION_FAILED
INVALID_CREDENTIALS
INVALID_REFRESH_TOKEN
ADDRESS_NOT_FOUND
RESTAURANT_NOT_FOUND
RESTAURANT_CLOSED
FOOD_NOT_FOUND
CART_RESTAURANT_CONFLICT
EMPTY_CART
INVALID_COUPON
COUPON_EXPIRED
COUPON_USAGE_LIMIT_REACHED
CHECKOUT_EXPIRED
CHECKOUT_SESSION_INVALID
CART_CHANGED
IDEMPOTENCY_KEY_REQUIRED
ORDER_NOT_FOUND
ORDER_CANNOT_BE_CANCELLED
PAYMENT_NOT_FOUND
PAYMENT_SIGNATURE_INVALID
PAYMENT_NOT_REFUNDABLE
WEBHOOK_SIGNATURE_INVALID
ORDER_NOT_DELIVERED
REVIEW_NOT_FOUND
MAPS_UNAVAILABLE
INVALID_COORDINATES
RATE_LIMIT_EXCEEDED
INTERNAL_ERROR
```

Typical HTTP mapping:

- `400` invalid input/signature
- `401` missing or invalid authentication
- `403` insufficient role/ownership
- `404` resource not found
- `409` business-state conflict
- `410` expired checkout
- `429` rate limit
- `502/503` external provider unavailable
- `500` unexpected server failure

## 19. Build and configuration

```powershell
mvn clean verify -Pdev
mvn clean verify -Plocal
mvn clean verify -Pprod
```

The Maven profile filters `application.properties` and selects the matching dotted environment properties file. Java 21 is the production target.

Razorpay key ID/secret are imported during the current build from the configured rail backend properties path. Never return, log, or place the secret in Flutter.
