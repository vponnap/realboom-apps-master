import 'package:flutter/foundation.dart';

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
  // UNCHANGED from before; only the host+gateway-prefix portion moved. Mirrors Rider_CustomerApp's
  // identical rewrite.
  /// The one origin every backend call goes through (the API gateway). It is fixed here in the app; a build does not
  /// supply or override it.
  static const String gatewayOrigin = 'https://ops.pasupukumkuma.net';

  static String get bookingOrigin => gatewayOrigin;

  // Rider_UAM — identity/auth surface (register, login/OTP, Google, refresh). This exact
  // host+path shape (no gateway-prefix translation needed) is proven in production by
  // Rider_Web's uamApiUrl, and independently confirmed this session via direct curl.
  static String get uamOrigin => gatewayOrigin;
  static String get uamBaseUrl => '$uamOrigin/api/v1/uam';

  // Rider_DispatchService — driver profile/vehicle/KYC-document CRUD, via the gateway's
  // "rider/dispatch" prefix. Confirmed against DriverController's real
  // @RequestMapping("/api/v1/drivers"): this base + DispatchServiceEndpoints' existing
  // "/v1/drivers" suffix (version-after-prefix form) composes to exactly that path.
  static String get dispatchServiceOrigin => gatewayOrigin;
  static String get dispatchServiceBaseUrl => '$dispatchServiceOrigin/api';

  // Rider_NMS — FCM device-token registration. The gateway's nms-api route does no path rewrite
  // at all, so this is the service's own real path with just the host swapped -- proven in
  // production by Rider_Web's wsUrl and this session's own NMS debugging.
  static String get nmsOrigin => gatewayOrigin;
  static String get nmsBaseUrl => '$nmsOrigin/api/v1/nms';

  // Rider_RideService — trip lifecycle actions, chat + call signaling (REST) and its own STOMP
  // socket (/ws), via the gateway's "rider/ride" prefix. REST suffixes (RideServiceEndpoints,
  // already "/v1/...") compose via the version-after-prefix form, same reasoning as
  // dispatchServiceBaseUrl above. The /ws socket uses the gateway's SEPARATE dedicated
  // rider-ride-websocket route instead (/v1/ws, rewritten to RideService's /api/v1/ws).
  static String get rideServiceOrigin => gatewayOrigin;
  static String get rideServiceBaseUrl => '$rideServiceOrigin/api';
  static String get rideServiceWebsocketUrl =>
      '${gatewayOrigin.replaceFirst(RegExp(r'^https'), 'wss')}/api/v1/ride/ws';

  // Rider_DriverEarningsService — earnings, trips today, performance, payments, incentives and
  // payout requests. Endpoints (DriverEarningsServiceEndpoints) carry /v1/driver-earnings/...
  // Rider_WalletService — the driver's credit wallet, via the gateway's "wallet" prefix.
  static String get walletServiceBaseUrl => '$gatewayOrigin/api';

  // Rider_FranchiseService (/api/v1/franchise/**, routed by the gateway unchanged; internal paths blocked): the
  // "I want to drive here" prompt (demand votes). Suffixes in DemandApi are "/v1/franchise/...".
  static String get franchiseServiceBaseUrl => '$gatewayOrigin/api';

  static String get driverEarningsServiceOrigin => gatewayOrigin;
  static String get driverEarningsServiceBaseUrl => '$driverEarningsServiceOrigin/api';

  // Rider_ConfigService — public content such as the support contacts (/api/v1/config/public/...).
  static String get configServiceBaseUrl => '$gatewayOrigin/api';

  // Rider_CustomerService (/api/v1/customer/...): the driver rates the rider after a trip.
  static String get customerServiceBaseUrl => '$gatewayOrigin/api';

  // Rider_AdminAPI — the self-service help desk (/api/v1/helpdesk/...), routed by the gateway to AdminAPI.
  static String get adminApiBaseUrl => '$gatewayOrigin/api';

  // Rider_LocationService — driver GPS ping.
  static String get locationServiceOrigin => gatewayOrigin;
  static String get locationServiceBaseUrl => '$locationServiceOrigin/api';

  // Rider_OnboardingService — schema-driven KYC/questionnaire submissions. Confirmed working via
  // a live curl against this exact URL + OnboardingServiceEndpoints' existing "/onboarding/..."
  // suffix this session (200 OK on .../api/rider/onboarding/onboarding/CUSTOMER/active-schema;
  // DRIVER uses the identical gateway prefix).
  static String get onboardingBaseUrl => '$bookingOrigin/api/v1/onboarding';

  static String get signalingBaseUrl =>
      '${gatewayOrigin.replaceFirst(RegExp(r'^https'), 'wss')}/api/v1/ride/ws-signal';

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
