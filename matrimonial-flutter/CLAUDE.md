# CLAUDE.md — Pasupu Kumkuma Matrimony (Flutter App)

## Project
- **App name:** Pasupu Kumkuma Matrimony
- **Purpose:** Customer-facing matrimony app — registration, profile, search/match, interests, realtime messaging, safety, success stories — consuming the `matrimonial-api` Spring Boot backend (see `../matrimonial-api/CLAUDE.md` for the full API contract this app implements against).
- **Target platforms:** Android / iOS / Web

## Stack
- Flutter 3.47.2 (stable), Dart 3.13.2 — SDK lives at `C:\src\flutter`, added to user PATH.
- State management: Riverpod with `riverpod_generator`/`@riverpod` codegen (`flutter_riverpod` + `riverpod_annotation`, `build_runner` dev dep) — every provider file with a `part '*.g.dart'` needs `dart run build_runner build` after editing.
- Navigation: `go_router`, auth-gated redirect driven by `authSessionProvider`.
- HTTP: `dio`, single `dioProvider` with one interceptor (`TokenRefreshInterceptor`: Bearer JWT + Accept-Language on every request; a 401 triggers a single-flight refresh-and-retry, and only a refused *refresh token* ends the session).
- Realtime: `stomp_dart_client` — STOMP over `/ws-raw`, auth via a native `Authorization` STOMP CONNECT header (not the HTTP handshake).
- Local storage: `flutter_secure_storage` (JWT, refresh token, locale), no `shared_preferences` usage yet.
- Push: `firebase_core`/`firebase_messaging`/`flutter_local_notifications` — **scaffold only**, no real Firebase project yet (`Firebase.initializeApp()` in `main.dart` is wrapped in try/catch and silently no-ops without one). Tap-to-deep-link is wired (see Session handling below).

## Folder structure
```
lib/
  core/           # config, network (dio + ApiException envelope), storage, router, theme, widgets, notifications, socket
  features/
    auth/         # Rider_UAM sign-in: mobile or email one-time code (+ authenticator code if MFA), session
    onboarding/   # registration: submits the wizard's answers to Rider_OnboardingService (MATRIMONY_MEMBER)
    account/      # language, deactivate, logout-all, delete
    profile/      # create/edit/view own + other profile, photos, blocked list, referrals
    search/       # filters + results, suggested matches
    interest/     # send/accept/decline/withdraw, received/sent lists
    messaging/    # REST + STOMP conversations/chat
    notifications/ # in-app notification inbox
    safety/       # report submission (block lives in profile/)
    platform_config/ # advisory dropdown options (community/religion/education/profession/motherTongue)
    success_stories/  # public wall + submit
    help/         # FAQ + links to the web app's Terms of Use / Privacy Policy (needs PKM_WEB_BASE_URL)
    monetization/ # subscription plans, purchase, and the member's plan history (GET /subscriptions/history)
    home/, splash/    # dashboard, splash screen
  main.dart
```
Each feature: `data/` (repository wrapping dio, returns domain models), `domain/` (plain model classes with hand-written `fromJson`/`toJson` — no `freezed`/`json_serializable`), `providers/` (`@riverpod` notifiers), `presentation/screens` + `presentation/widgets`.

## Design system
- `core/theme/app_colors.dart`: kumkum (vermilion, primary) `#A31621` / pasupu (turmeric, secondary) `#E8A33D` / haldi (gold accent) `#C9962B`, warm ivory neutrals — deliberately warm-toned (not the cool blue-gray of a generic Material palette).
- `core/theme/app_theme.dart`: `AppPalette` `ThemeExtension` (`context.palette`) is the source of truth for brand colors in widgets — don't reach for raw `AppColors` constants in feature code except inside the theme/logo files themselves.
- `core/widgets/app_logo.dart`: the brand mark is a `CustomPainter` (two overlapping turmeric/kumkum discs), not an image asset. `tool/generate_app_icon.dart` renders it to `assets/images/app_icon.png` for `flutter_launcher_icons` — rerun `flutter test tool/generate_app_icon.dart` then `dart run flutter_launcher_icons` if the logo painter ever changes.

## Session handling & push deep links
- **Never `saveToken` alone** — `SecureStorageService.saveSession(token:, refreshToken:)` stores both halves, and every login path must use it. Sign-in, refresh and logout are against Rider_UAM (`AppConfig.uamBaseUrl`, `uamDioProvider`, `X-Application-Code: PASUPU_KUMKUMA_MATRIMONY_APP`; override with `--dart-define=PKM_UAM_BASE_URL=...`). Logout goes through `authSessionProvider.logoutLocally()`, which revokes the session server-side (`POST /identity/auth/logout`, which UAM resolves from the Bearer access token, so an already-expired token cannot be revoked) and then `clearSession()` — deliberately *not* `clearAll()`, which used to wipe the saved language too.
- **The app used to sign itself out after ~30 minutes idle.** The cause was server-side: matrimonial-api's `SecurityPolicy.sessionTimeoutMinutes` (default 30) rejects an untouched session, and the old interceptor treated any 401 as "session over" and cleared storage. `TokenRefreshInterceptor` now redeems the refresh token instead; the session only really ends when the *refresh* is refused (revoked elsewhere, logout-all-devices, suspended account, refresh token expired), which is the only thing that bumps `unauthorizedEventProvider`.
  - A refresh failing for *network* reasons must never log out — the original error is propagated and the session left alone.
  - Refreshes are single-flight: the server rotates the token on every redemption, so parallel refreshes would each redeem a spent token and all be told the session is over.
  - `FormData` requests (photo/attachment uploads) can't be replayed — the stream is one-shot — so they surface the 401 after refreshing; the next attempt works.
  - Anything holding a copy of the token outside dio must rebuild when `sessionTokenRevisionProvider` bumps: `authHeadersProvider` (photo headers) watches it, and `MessagingSocketService` reconnects, since the JWT is baked into the STOMP CONNECT frame at activate() time.
- **Notification taps route through one mapping**, `notificationTargetFor(data)` in `core/notifications/notification_target.dart`, keyed on the `type` matrimonial-api attaches to every push: `NEW_MESSAGE` → `/chat/{profileId}`, `NEW_INTEREST` → `/interests`, `INTEREST_ACCEPTED`/`NEW_MATCH` → `/profile/{profileId}`, anything else → `/notifications`. The in-app inbox uses the same function, so tray and inbox can't disagree.
  - Three tap paths all have to be handled or tapping silently does nothing on that path: `onMessageOpenedApp` (backgrounded, FCM-rendered tray notification), `getInitialMessage` (cold start), and `NotificationService.taps` (foreground, notification rendered by us — which is why `_show` encodes the whole `data` map into the notification `payload`).
  - A tap is parked in `pendingNotificationTargetProvider` and only pushed once the router would keep it: while the splash/onboarding gates are unresolved every location redirects to `/splash`, and while signed out to `/login`.

## API integration notes (see matrimonial-api/CLAUDE.md for full backend context)
- One error envelope everywhere: `core/network/api_exception.dart`'s `ApiException` + `ApiErrorCodes` — every repository call is wrapped in `guardApi()` (`core/network/api_call.dart`), never hand-parse a `DioException` per call site.
- `PUT` endpoints (`profiles/me`, `profiles/me/preference`) are full-replace — always resend the complete current state (`MyProfile.toInput()`), never a partial diff.
- Photo GETs need the same Bearer header as any REST call — `core/network/auth_headers_provider.dart` + `ProfilePhoto` widget handle this for `cached_network_image`. The server decides blur-vs-full-res per viewer per request; don't try to infer that client-side.
- Search/match results carry no `photoIds` (only the full profile GET does) — `ProfileResultCard`/`ProfilePhoto` always show a placeholder there by design, not a bug.
- No total-count pagination metadata anywhere — `canLoadMore` heuristics in `SearchController`/`SuccessStoryList` treat only an *empty* page as "done".

## Registration and sign-in (Rider_UAM + Rider_OnboardingService)
- There are no passwords, change-password, email-verification or TOTP-enrolment screens: UAM owns credentials and MFA. Customers created by onboarding have no password, so sign-in is a one-time code to the mobile number or email (`/login`, `/email-login`, `/otp`); an account with MFA gets a second prompt for its authenticator code.
- Registration (`/register`) reuses `CreateProfileWizardScreen` to collect the answers, then `OnboardingRepository.submitApplication` patches them, uploads the selfie as the `selfie` document and submits. The onboarding endpoints are public (`onboardingDioProvider` sends no token); the submission id is kept in secure storage so an applicant can resume. The mobile answer must be `+91XXXXXXXXXX` (the onboarding PHONE rule).
- Google sign-in sends a *Firebase* ID token to UAM (`GoogleCredentialService`, `AuthRepository.signInWithGoogle`); it needs a real Firebase project (see the Firebase rule below).

## Payment gateway checkout (`core/payment/`)
Both purchase surfaces (`monetization/.../credit_packs_screen.dart`, `subscription_plans_screen.dart`) hand the server's `PurchaseCheckoutResponse` to one `CheckoutService`, which owns the gateway leg only — the feature controllers still call purchase/confirm.
- **Always branch on `completionMode`, never on `redirectUrl == null`.** Razorpay's widget checkout and the dev gateway's "nothing to pay" both come back without a redirect url; confirming the former grants purchases nobody paid for (the server rejects it with `PAYMENT_NOT_SUCCEEDED`).
- `AUTO_CONFIRM` (dev gateway) → confirm immediately. `CLIENT_SDK` (Razorpay) → the checkout widget, native via `razorpay_flutter` and on web via the `checkout.js` shim in `web/index.html` (`razorpay_launcher.dart` conditional export, same shape as the RailCab app). `REDIRECT` (Toucan) → `url_launcher` + a "tap Confirm when you're back" dialog. `FORM_POST` (PayU) → the `_postCheckoutForm` shim in `web/index.html`; **web only** — POSTing fields needs an in-app WebView on mobile and this app has no `webview_flutter` dependency.
- Confirmation is safe even though the return leg is customer-driven: `/api/{credits,subscriptions}/confirm/{txnId}` re-checks the real status with the gateway server-side. There is no signature round-trip from the client, unlike RailCab's `/wallet/verify-payment`.
- The widget's `keyId`/`orderId`/`amountInSubunits`/`currency` arrive in `PurchaseCheckout.clientParams` — publishable values only, added to `PurchaseCheckoutResponse` for exactly this. The Razorpay key **secret** never leaves the backend.
- Real Razorpay credentials (`app.payment.gateway.razorpay.key-id`/`key-secret`) are the **user's own follow-up action**, same dev-placeholder pattern as Google OAuth2 — unset credentials make Razorpay return 401 and surface as `PAYMENT_GATEWAY_UNAVAILABLE`, deliberately not a fake success.
- Android release builds still need `<uses-permission android:name="android.permission.INTERNET"/>` in `android/app/src/main/AndroidManifest.xml` (only the debug/profile manifests have it today) and, once `minifyEnabled` is turned on, Razorpay's R8 keep rules.

## Commands Claude should run to verify its own work
```
dart run build_runner build          # after any change to a file with `part '*.g.dart'`
flutter analyze
flutter test
dart format --set-exit-if-changed .
flutter run -d chrome                # or -d windows — no Android SDK cmdline-tools installed yet on this machine
```
Don't consider a slice done until `flutter analyze` is clean. Every service URL defaults to the shared ops gateway `https://ops.pasupukumkuma.net` (`AppConfig.gatewayOrigin`, override with `--dart-define=PKM_GATEWAY_ORIGIN=...`; each service also has its own `PKM_*_BASE_URL`). To smoke-test against a local stack instead, run `matrimonial-api` (`./gradlew bootRun`, `http://localhost:8080`) and pass the per-service overrides, e.g. `PKM_API_BASE_URL=http://localhost:8080/api/v1/matrimony` and `PKM_UAM_BASE_URL=http://localhost:9003/api/v1/uam` (see `core/config/app_config.dart` for the Android-emulator `10.0.2.2` host override).

## What NOT to do
- Don't add new pub packages without asking first.
- Don't introduce a second state-management approach alongside Riverpod.
- Don't bypass the repository layer to call `dioProvider` directly from a widget/provider outside `data/`.
- Don't hand-parse `DioException` per call site — always go through `guardApi()`/`ApiException`.
- Don't commit generated `*.g.dart` files unless the project convention says otherwise — check `.gitignore`.
- Don't wire real Firebase (`flutterfire configure`, `google-services.json`) without asking — it's deliberately scaffold-only for now.

## Testing expectations
- Unit tests for repositories/notifiers where business logic exists (e.g. interest mutual-auto-accept UI handling, search pagination heuristics).
- Widget tests for key screens (happy path + one error path minimum).
- `test/widget_test.dart` is currently just an app-boots-to-splash smoke test — expand per feature as slices stabilize.

## Notes / gotchas
- This machine had no Flutter/Dart/Android SDK before this project — Flutter was git-cloned to `C:\src\flutter` (stable channel) and added to the user PATH. Android SDK exists at the default location but is missing `cmdline-tools` (Android Studio SDK Manager install needed before `flutter run` on Android/emulator will work) — Chrome and Windows desktop targets work today without it.
- Windows desktop builds need Developer Mode enabled (`start ms-settings:developers`) for plugin symlink support — not yet enabled on this machine; Chrome is the easiest verification target in the meantime.
- Package majors were bumped once already (`flutter_riverpod` 2.x→3.x, `go_router` 14.x→18.x, `riverpod_generator` 2.x→4.x, etc., via `flutter pub upgrade --major-versions`) — the initially-pinned versions in the RailCab reference app's pubspec were incompatible with this machine's bleeding-edge Flutter 3.47.2/Dart 3.13 (a real `analyzer` crash on an unsupported new language-syntax node during the very first `build_runner` run). Don't downgrade these without checking `flutter --version` compatibility first.
- Riverpod 3.x renamed/changed a few things relevant here: `StateProvider` is gone (use a plain `Notifier`/`NotifierProvider`, see `core/network/dio_client.dart`'s `UnauthorizedEventNotifier`), and `AsyncValue.valueOrNull` is gone — use `.value` instead (now non-throwing, same behavior `valueOrNull` used to have).
- **An action notifier nothing watches is disposed while its own await is in flight.** Every
  `@riverpod` provider is autoDispose, and `ref.read(xProvider.notifier)` adds no listener - so
  by the time the HTTP call returns the notifier is gone, and any `ref` use after the `await`
  (`state = ...`, `ref.read(...)`, `ref.invalidate(...)`) throws *"Cannot use the Ref of
  xProvider after it has been disposed"*. The action still hits the server, so the symptom is
  the worst kind: the request succeeds (204 on the wire) and the UI never updates. This is what
  made dismissing a suggested match leave the card on screen, and filing a report show no
  confirmation snackbar. Two fixes, pick by what the notifier has to touch afterwards:
  - It must mutate *another* provider -> `ref.watch(xProvider)` in the widget that triggers it,
    which is why `ProfileResultCard`/`MatchesScreen` watch their action providers for a busy
    flag. The watch is load-bearing; do not "clean it up" because the flag looks decorative.
  - It only writes its *own* `state` -> guard each write with `if (ref.mounted)`, as
    `DataExportController` and `ReportController` do.
- **A `SnackBar` with an action never auto-dismisses.** `SnackBar` computes
  `persist = persist ?? action != null` (framework `snack_bar.dart`), and the timeout
  callback returns early when `persist` is true - so adding a `SnackBarAction` silently pins
  the snackbar on screen forever, `duration` is ignored, and the *only* way off it is tapping
  the action or a close icon. On the matches screen that meant the sole escape from
  "X removed from your matches" was tapping **Undo**, i.e. reversing the dismissal the
  customer had just asked for. Any actionable snackbar therefore needs
  `persist: false` **and** `showCloseIcon: true`.
- **A snackbar outlives the screen that raised it**, because `ScaffoldMessenger` sits above the
  router - so its action callback must not close over the widget's `ref`. Popping the route
  unmounts the `ConsumerWidget` and the next `ref.read` throws *"Using `ref` when a widget is
  about to or has been unmounted is unsafe"*, leaving a visible button that does nothing.
  Capture the notifier before calling `showSnackBar` (as `MatchesScreen._dismiss` does) and
  mark that notifier `keepAlive: true`, so the handle stays valid for as long as the snackbar.
- A generated `@riverpod` class's `update(...)` method collides with a new built-in `AsyncNotifier.update` helper in Riverpod 3.x — name profile/preference "full replace" methods `updateProfile`/`updatePreference` etc., not bare `update`, to avoid an invalid-override error.

## Parity with the customer web app (matrimonial-web-customer)
- **Message reactions:** long-press a message in the chat for the six quick emoji (`kQuickReactions`, same set as the web app); `PUT/DELETE /messages/{id}/reaction`. One reaction per member, stored as `senderReaction` / `recipientReaction` on `Message`; choosing your current emoji again removes it. Applied locally first and rolled back if the call fails. The other member's reaction appears on the next load, not as a live push.
- **Plan history:** `PlanHistorySection` at the bottom of the subscription screen, from `GET /subscriptions/history`; hidden while loading, on error and when empty.
- **Help:** `/help` (Settings > Help & support). The policy links open `<PKM_WEB_BASE_URL>/legal/terms|privacy` in the browser so the legal text has one source (the web app); with no `PKM_WEB_BASE_URL` they are replaced by a short note. Help/plan-history strings reuse the customer web app's translations; Odia is a best-effort translation that needs native-speaker review.
- **Deliberately not ported:** change-password (this app has no passwords, see above) and the old credits store (credits come from the shared wallet).
