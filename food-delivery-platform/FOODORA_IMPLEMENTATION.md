# Foodora customer experience

The Flutter customer app now uses the reference's green primary buttons, orange accents, white surfaces, rounded food cards, branded splash, and three onboarding pages. Static branding is drawn in Flutter code. Restaurant, category, dish, cart, order, and profile photos are API data rather than a fixed mobile asset catalog.

## Implemented changes

- Home with live offers, categories, recommended restaurants, popular dishes, and saved-address selection.
- Category grid and category restaurant listings.
- Restaurant cover photos, dish photos, customization sheet, and cart navigation. The menu provider remains stable during rebuilds.
- Coupon selection from the API, cart images, and checkout using the existing Razorpay integration.
- Order filters, reorder confirmation, order images, cancellation confirmation, and delivery coordinates shown on a map.
- Profile image upload/preview, profile editing, logout confirmation, support ticket creation/history/replies, and persisted notification preferences.
- Shared base64/data-URI/URL image rendering with graceful missing-image fallback.
- Cart quantity updates retain variants/add-ons. Repeated additions of an identical item increase quantity. Invalid carts are validated before Redis writes.

## Dynamic image flow

1. An administrator uploads a JPEG, PNG, or WebP using `POST /api/v1/admin/uploads/images` with multipart field `image` and an admin bearer token. The existing admin interface can use this endpoint.
2. The backend validates the MIME type, signature, and 5 MB maximum, then stores `{_id, contentType, base64, createdAt}` in MongoDB collection `media_images`.
3. The upload response contains `url`. Save it through the existing admin create/update API as `imageUrl` for categories/foods or `coverImage`/`logo` for restaurants.
4. Customer catalog APIs return those references. `GET /api/v1/media/images/{id}` reads MongoDB, decodes the base64, and returns image bytes with the correct content type and cache headers. The mobile app renders the result.
5. Customer profile uploads use `POST /api/v1/profile/image` and the same MongoDB storage service. The mobile picker sends bytes, so it does not depend on a device filesystem path.

Set `app.upload.public-base-url` to the backend URL reachable by the device. `localhost` refers to the device itself; use the host address or deployed API URL. Existing disk-upload URLs remain supported for previously saved data; this change does not migrate old files or external image URLs into MongoDB.

Cart and new order snapshots include `imageUrl`; older orders without it display the shared fallback. No catalog records have been inserted into a live database by this development session.

## Added customer endpoints

| Method | Endpoint | Behavior |
|---|---|---|
| GET | `/api/v1/media/images/{id}` | Public image bytes for an opaque image ID |
| GET | `/api/v1/support/tickets` | Latest 50 tickets owned by the authenticated customer |
| POST | `/api/v1/support/tickets` | Create a ticket using `subject` and `description` |
| GET | `/api/v1/profile/preferences` | Read saved `orderUpdates` and `offers` preferences |
| PUT | `/api/v1/profile/preferences` | Save those preferences for the authenticated customer |

Support tickets use the existing admin support collection so staff replies appear in the mobile app. Preferences are persisted; connecting them to push-provider delivery rules remains separate work.

## Build and verification

No dependencies were added to `mobile/pubspec.yaml` or `backend/pom.xml`.

Backend compilation and unit tests run with Java 21 and cached Maven dependencies:

```powershell
$env:JAVA_HOME = 'C:/Program Files/Java/jdk-21.0.10'
mvn -o test
```

The new image tests check byte-preserving MongoDB base64 storage/retrieval, MIME response, invalid content, oversized upload, and missing media. The cart regression test checks that quantity updates preserve customization, pricing, and image references.

Dart formatting parses the mobile source successfully. Full Flutter analysis/build/tests could not run without downloading the existing dependencies: offline resolution reports missing `flutter_lints`. Per the request, no further downloads are performed. The executable Spring Boot JAR packaging step also needs uncached `spring-boot-buildpack-platform` and `spring-boot-loader-tools`; backend compilation/tests do not require these packaging artifacts.

For a machine with the existing Flutter dependencies already available:

```powershell
flutter analyze
flutter test
flutter build apk --dart-define=API_BASE_URL=https://your-api.example
```

## Remaining reference coverage and integration limits

This is a substantial update to the existing customer flow, not verified complete parity with every reference panel. Separate wallet/top-up screens, OTP login/SMS delivery, standalone payment-method selection, and dedicated maintenance/permission screens are not implemented by this change. Existing password recovery/verification still requires an SMS/email delivery adapter. Payment methods are selected through the existing Razorpay checkout; live payments, push delivery, MongoDB connectivity, and device rendering have not been exercised here. No production deployment or live database mutation was performed.
