import 'package:flutter/foundation.dart'
    show kIsWeb, defaultTargetPlatform, TargetPlatform;

class AppConfig {
  AppConfig._();

  static const String _hostOverride = String.fromEnvironment(
    'rider_API_HOST',
  );

  static String get localHost {
    if (_hostOverride.isNotEmpty) return _hostOverride;
    if (kIsWeb) return 'localhost';
    return defaultTargetPlatform == TargetPlatform.android
        ? '10.0.2.2'
        : 'localhost';
  }

  // ── Single gateway/domain origin — every backend call now routes through Rider_ApiGateway via
  // this one HTTPS host, instead of each microservice's own raw IP:port (the previous convention,
  // which bypassed the gateway's auth/CORS/rate-limiting entirely and broke the moment the app's
  // raw IP was no longer directly reachable, e.g. behind the production domain's TLS). Each
  // *BaseUrl below is this origin + that service's client-facing gateway prefix (see
  // Rider_ApiGateway's RouteConfig) -- the per-endpoint path suffixes in api_endpoints.dart are
  // UNCHANGED from before; only the host+gateway-prefix portion moved.
  /// The one origin every backend call goes through (the API gateway). It is fixed here in the app; a build does not
  /// supply or override it.
  static const String gatewayOrigin = 'https://ops.pasupukumkuma.net';

  static String get localOrigin => gatewayOrigin;

  static String get bookingOrigin => gatewayOrigin;

  static String get baseUrl => '$localOrigin/rc';

  // BookingsAPI, via the gateway's "bookings" prefix (barePrefix="bookings", no downstreamInsert)
  // -- the suffix paths below already carry their own "/v1/..." (version-after-prefix form, a
  // supported shape per RouteConfig's RequestVersioning), same as every *ServiceEndpoints suffix
  // elsewhere in this app; nothing in api_endpoints.dart needed to change.
  static String get apiBaseUrl => '$bookingOrigin/api/bookings/v1';

  static String get bookingBaseUrl => '$bookingOrigin/api/bookings/v1/booking';

  static String resolveBookingUrl(String value) {
    if (value.isEmpty) return value;
    final uri = Uri.tryParse(value);
    if (uri != null && uri.hasScheme) return value;
    final path = value.startsWith('/') ? value : '/$value';
    return '$bookingOrigin$path';
  }

  static String get signalingBaseUrl =>
      '${gatewayOrigin.replaceFirst(RegExp(r'^https'), 'wss')}/api/v1/ride/ws-signal';

  // Razorpay test key ID - used as fallback if backend checkoutConfig omits it.
  // The key-secret is NEVER stored on the client; it lives only in the backend.
  static const String razorpayKeyId = 'rzp_test_SYcoE53g3bDHZo';

  // IRCTC data endpoints are proxied through BookingsAPI itself (/api/v1/irctc/*), not the
  // gateway's separate standalone "irctc-api" route (a different backend) -- same "bookings"
  // gateway prefix as apiBaseUrl/bookingBaseUrl above.
  static String get irctcBaseUrl => '$bookingOrigin/api/bookings/v1/irctc';

  // Rider_UAM — identity/auth surface (register, login/OTP, Google, refresh). Routed through the
  // gateway's uam-auth-api/uam-api routes. This exact host+path shape (no gateway-prefix
  // translation needed -- the gateway's rewrite reconstructs this same path downstream) is
  // proven in production by Rider_Web's uamApiUrl, and independently confirmed this session via
  // direct curl against this exact URL.
  static String get uamOrigin => gatewayOrigin;
  static String get uamBaseUrl => '$uamOrigin/api/v1/uam';

  // Rider_CustomerService — customer profile CRUD, via the gateway's "rider/customer" prefix.
  // Confirmed against CustomerController's real @RequestMapping("/api/v1/customers"): this base +
  // CustomerServiceEndpoints' existing "/v1/customers" suffix (version-after-prefix form) composes
  // to exactly that path.
  static String get customerServiceOrigin => gatewayOrigin;
  static String get customerServiceBaseUrl => '$customerServiceOrigin/api';

  // Rider_NMS — FCM device-token registration, in-app notifications. The gateway's nms-api route
  // does no path rewrite at all, so this is the service's own real path with just the host
  // swapped -- proven in production by Rider_Web's wsUrl and this session's own NMS debugging.
  static String get nmsOrigin => gatewayOrigin;
  static String get nmsBaseUrl => '$nmsOrigin/api/v1/nms';

  // Rider_RideService — chat + in-ride call signaling (REST) and its own STOMP socket (/ws), via
  // the gateway's "rider/ride" prefix. REST suffixes (RideServiceEndpoints, already "/v1/...")
  // compose via the version-after-prefix form, same reasoning as customerServiceBaseUrl above.
  // The /ws socket uses the gateway's SEPARATE dedicated rider-ride-websocket route instead
  // (rewritten to RideService's /api/v1/ws), hence the different suffix shape below.
  static String get rideServiceOrigin => gatewayOrigin;
  static String get rideServiceBaseUrl => '$rideServiceOrigin/api';
  static String get rideServiceWebsocketUrl =>
      '${gatewayOrigin.replaceFirst(RegExp(r'^https'), 'wss')}/api/v1/ride/ws';

  // Rider_PaymentService — split-fare, wallet. Via the gateway's "rider/payment" prefix (distinct
  // from the legacy "payment"/pay-api route used for the old monolith PaymentAPI).
  static String get paymentServiceOrigin => gatewayOrigin;
  static String get paymentServiceBaseUrl => '$paymentServiceOrigin/api';

  // Rider_WalletService — RealBoom credits (one shared balance across every RealBoom app), via the
  // gateway's "wallet" prefix. Same "<gateway>/api" + "/v1/wallet/..." shape as the services above;
  // the gateway serves the service's own /api/v1/wallet/** paths unchanged (internal paths blocked).
  static String get walletServiceOrigin => gatewayOrigin;
  static String get walletServiceBaseUrl => '$walletServiceOrigin/api';

  // Rider_LocationService — geocode/reverse-geocode/route, nearby-drivers, driver-location ping.
  static String get locationServiceOrigin => gatewayOrigin;
  static String get locationServiceBaseUrl => '$locationServiceOrigin/api';

  // Rider_PricingService — fare estimate (per vehicle type), promo validation.
  static String get pricingServiceOrigin => gatewayOrigin;
  static String get pricingServiceBaseUrl => '$pricingServiceOrigin/api';

  // Rider_AdminAPI help desk (/api/v1/helpdesk/**, routed by the gateway to AdminAPI unchanged) — the customer's
  // own support tickets. Same "<gateway>/api" + "/v1/..." shape as the services above.
  static String get adminApiBaseUrl => '$gatewayOrigin/api';

  // Rider_ConfigService public content (/api/v1/config/public/**), e.g. the organization's support contacts.
  static String get configServiceBaseUrl => '$gatewayOrigin/api';

  // Rider_FranchiseService (/api/v1/franchise/**, routed by the gateway unchanged; internal paths blocked) — the customer's
  // "Ask for service here" demand votes. Same "<gateway>/api" + "/v1/..." shape as the services above.
  static String get franchiseServiceBaseUrl => '$gatewayOrigin/api';

  // Rider_OnboardingService — schema-driven KYC/questionnaire submissions. Confirmed working via
  // a live curl against this exact URL + OnboardingServiceEndpoints' existing "/onboarding/..."
  // suffix this session (200 OK on .../api/rider/onboarding/onboarding/CUSTOMER/active-schema).
  static String get onboardingBaseUrl => '$bookingOrigin/api/v1/onboarding';

  static const String mapTileUrl =
      'https://tile.openstreetmap.org/{z}/{x}/{y}.png';

  /// Which library draws the maps: 'google' (the default) or 'osm' (OpenStreetMap via flutter_map). A build flag, so
  /// one code base serves every environment: --dart-define=MAP_PROVIDER=osm switches a build back to OpenStreetMap.
  /// Google needs [googleMapsApiKey]; without it the app falls back to OpenStreetMap rather than a blank map.
  static const String mapProvider = String.fromEnvironment('MAP_PROVIDER', defaultValue: 'google');

  /// Google Maps key of this build, from the GOOGLE_MAPS_API_KEY build define (never committed). Android builds take
  /// the Android key (config/maps.android.json, also written into the manifest by Gradle); web builds take the
  /// browser key (config/maps.web.json), which main() uses to load the Maps JavaScript API. Empty = OpenStreetMap.
  static const String googleMapsApiKey = String.fromEnvironment('GOOGLE_MAPS_API_KEY');

  static const Duration connectTimeout = Duration(seconds: 10);

  static const Duration receiveTimeout = Duration(seconds: 15);

  // Set to true during local development to accept any 4-digit OTP without backend verification.
  static const bool mockAuth = bool.fromEnvironment('rider_MOCK_AUTH', defaultValue: false);

  // Web OAuth client ID from Firebase/Google Cloud. Required for Android
  // Google Sign-In when google-services.json has no type-3 OAuth client.
  // Screen-view audit reporting (see core/analytics). On by default; build with
  // --dart-define=RIDER_SCREEN_VIEW_AUDIT=false to switch it off.
  static const bool screenViewReportingEnabled =
      bool.fromEnvironment('RIDER_SCREEN_VIEW_AUDIT', defaultValue: true);

  static const String googleWebClientId = String.fromEnvironment(
    'rider_GOOGLE_WEB_CLIENT_ID',
    defaultValue:
        '60866980833-mduep01v5i7giqmhgr94gk1tihngc93m.apps.googleusercontent.com',
  );
}
