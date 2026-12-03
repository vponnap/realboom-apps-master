import 'package:flutter/foundation.dart'
    show kIsWeb, defaultTargetPlatform, TargetPlatform;

class AppConfig {
  AppConfig._();

  /// Same host/port mapping matrimonial-web-ops keeps in
  /// `environments/environment.ts` (production) vs `environment.development.ts`
  /// (local dev) — Flutter has no build-time environment-file swap, so the
  /// equivalent is `--dart-define` at build/run time:
  ///   flutter run --dart-define=PKM_API_HOST=35.154.15.238 --dart-define=PKM_API_PORT=9004
  /// Left unset, both default to local dev (matching this file's prior
  /// hardcoded localhost:8080 behavior).
  static const String _hostOverride = String.fromEnvironment('PKM_API_HOST');
  static const String _portOverride = String.fromEnvironment('PKM_API_PORT');

  static String get localHost {
    if (_hostOverride.isNotEmpty) return _hostOverride;
    if (kIsWeb) return 'localhost';
    // Android emulator can't reach the host machine via localhost.
    return defaultTargetPlatform == TargetPlatform.android
        ? '10.0.2.2'
        : 'localhost';
  }

  static String get port => _portOverride.isNotEmpty ? _portOverride : '8080';

  static String get origin => 'http://$localHost:$port';

  /// matrimonial-api's end-user endpoints live under `/api/v1/matrimony` (the platform
  /// gateway forwards that prefix untouched), so every repository path is relative to it
  /// (`/profiles/me`, not `/api/profiles/me`). Left unset it goes through
  /// [gatewayOrigin]; to point just this service elsewhere:
  ///   flutter run --dart-define=PKM_API_BASE_URL=https://gateway.example.com/api/v1/matrimony
  static const String _apiBaseUrlOverride = String.fromEnvironment(
    'PKM_API_BASE_URL',
  );

  static String get baseUrl => _apiBaseUrlOverride.isNotEmpty
      ? _apiBaseUrlOverride
      : '$gatewayOrigin/api/v1/matrimony';

  /// STOMP endpoint, next to the REST API (`<base>/ws-raw`) with the scheme switched to ws/wss.
  static String get websocketUrl =>
      '${baseUrl.replaceFirst(RegExp(r'^http'), 'ws')}/ws-raw';

  static const Duration connectTimeout = Duration(seconds: 10);
  static const Duration receiveTimeout = Duration(seconds: 15);

  /// Rider_UAM — the identity service every customer signs in through
  /// (phone OTP, refresh, logout). Reached directly in local dev, or through
  /// the platform gateway in a deployed build (the path is identical either
  /// way, only the origin differs):
  ///   flutter run --dart-define=PKM_UAM_BASE_URL=https://gateway.example.com/api/v1/uam
  /// Left unset it goes through [gatewayOrigin] (`<gateway>/api/v1/uam`).
  static const String _uamBaseUrlOverride = String.fromEnvironment(
    'PKM_UAM_BASE_URL',
  );

  static String get uamBaseUrl => _uamBaseUrlOverride.isNotEmpty
      ? _uamBaseUrlOverride
      : '$gatewayOrigin/api/v1/uam';

  /// Public address of the customer web app, where the Terms of Use and Privacy Policy are published
  /// (`<web>/legal/terms`, `<web>/legal/privacy`), so the legal text has a single source:
  ///   flutter run --dart-define=PKM_WEB_BASE_URL=https://matrimony.example.com
  /// Left unset, the Help screen simply leaves the policy links out.
  static const String _webBaseUrlOverride = String.fromEnvironment(
    'PKM_WEB_BASE_URL',
  );

  static String get webBaseUrl =>
      _webBaseUrlOverride.replaceFirst(RegExp(r'/+$'), '');

  /// Rider_OnboardingService runtime API, where a new applicant's answers go
  /// (applicant type MATRIMONY_MEMBER). Public — no session exists yet.
  ///   flutter run --dart-define=PKM_ONBOARDING_BASE_URL=https://gateway.example.com/api/v1/onboarding
  /// Left unset it follows the gateway the build already points at (the same origin as `PKM_API_BASE_URL`, with
  /// `/matrimony` replaced by `/onboarding`), so a deployed build that sets only the API URL still reaches the
  /// deployed onboarding service. With neither set it targets a local onboarding service (default port 9019).
  static const String _onboardingBaseUrlOverride = String.fromEnvironment(
    'PKM_ONBOARDING_BASE_URL',
  );

  static String get onboardingBaseUrl =>
      _onboardingBaseUrlOverride.isEmpty && _apiBaseUrlOverride.isEmpty
      ? '$gatewayOrigin/api/v1/onboarding'
      : resolveOnboardingBaseUrl(
          onboardingOverride: _onboardingBaseUrlOverride,
          apiBaseUrlOverride: _apiBaseUrlOverride,
          localHost: localHost,
        );

  /// The onboarding API URL for the given build settings (public so it can be tested).
  static String resolveOnboardingBaseUrl({
    required String onboardingOverride,
    required String apiBaseUrlOverride,
    required String localHost,
  }) {
    if (onboardingOverride.isNotEmpty) return onboardingOverride;
    if (apiBaseUrlOverride.isNotEmpty) {
      final trimmed = apiBaseUrlOverride.replaceFirst(RegExp(r'/+$'), '');
      if (trimmed.endsWith('/matrimony')) {
        return '${trimmed.substring(0, trimmed.length - '/matrimony'.length)}/onboarding';
      }
    }
    return 'http://$localHost:9019/api/v1/onboarding';
  }

  /// Web OAuth client ID of the shared `gateway-2a04c` Firebase project: the
  /// `serverClientId` google_sign_in needs so the Google ID token it hands to
  /// Firebase is minted for that project. This is the same value (the type-3
  /// client in every app's google-services.json) Rider_CustomerApp ships as its
  /// default; it is public, not a secret. Override per build with
  ///   --dart-define=PKM_GOOGLE_WEB_CLIENT_ID=...
  static const String googleWebClientId = String.fromEnvironment(
    'PKM_GOOGLE_WEB_CLIENT_ID',
    defaultValue: '60866980833-mduep01v5i7giqmhgr94gk1tihngc93m.apps.googleusercontent.com',
  );

  /// Rider_AuditService, where every opened screen is reported
  /// (`POST {auditBaseUrl}/screen-views`). It is reached through the platform
  /// gateway, so locally this is the gateway's host port (9101) plus the audit
  /// API prefix; override per build with
  ///   --dart-define=PKM_AUDIT_BASE_URL=https://gateway.example.com/api/v1/audit
  static const String _auditBaseUrlOverride = String.fromEnvironment(
    'PKM_AUDIT_BASE_URL',
  );

  static String get auditBaseUrl => _auditBaseUrlOverride.isNotEmpty
      ? _auditBaseUrlOverride
      : '$gatewayOrigin/api/v1/audit';

  /// Rider_NMS, where this device's push (FCM) token is registered. Reached through
  /// the platform gateway like the audit service, so locally it is the gateway's host
  /// port (9101) plus the NMS API prefix; override per build with
  ///   --dart-define=PKM_NMS_BASE_URL=https://gateway.example.com/api/v1/nms
  static const String _nmsBaseUrlOverride = String.fromEnvironment(
    'PKM_NMS_BASE_URL',
  );

  static String get nmsBaseUrl => _nmsBaseUrlOverride.isNotEmpty
      ? _nmsBaseUrlOverride
      : '$gatewayOrigin/api/v1/nms';

  /// Origin of the platform gateway (no path). Every service this app calls -
  /// matrimonial-api, UAM, onboarding, audit, NMS, wallet - is reached through it
  /// unless its own `PKM_*_BASE_URL` is set. Defaults to the shared ops gateway;
  /// point a build elsewhere with
  ///   --dart-define=PKM_GATEWAY_ORIGIN=https://realboom.thebridaldesire.com
  /// or at a local gateway with
  ///   --dart-define=PKM_GATEWAY_ORIGIN=http://localhost:9101
  static const String defaultGatewayOrigin = 'https://ops.pasupukumkuma.net';

  static const String _gatewayOriginOverride = String.fromEnvironment(
    'PKM_GATEWAY_ORIGIN',
  );

  static String get gatewayOrigin => _gatewayOriginOverride.isNotEmpty
      ? _gatewayOriginOverride.replaceFirst(RegExp(r'/+$'), '')
      : defaultGatewayOrigin;

  /// Rider_WalletService (shared RealBoom credits), through the gateway:
  /// `<gateway>/api`, with endpoint paths `/v1/wallet/me...` (same layout as
  /// Rider_CustomerApp). The only source of the credit balance shown in this
  /// app. Wallet calls deliberately carry no `X-Application-Code`: it would
  /// default the history filter to this app ([applicationCode]) only.
  static String get walletServiceBaseUrl => '$gatewayOrigin/api';

  /// Rider_FranchiseService, through the gateway: `<gateway>/api`, with paths
  /// `/v1/franchise/demand-votes...`. Used for the "Ask for service here" card
  /// (a member's place that no franchise serves for this app yet).
  static String get franchiseServiceBaseUrl => '$gatewayOrigin/api';

  /// Screen-view audit reporting (see core/analytics). On by default; build
  /// with --dart-define=PKM_SCREEN_VIEW_AUDIT=false to switch it off.
  static const bool screenViewReportingEnabled = bool.fromEnvironment(
    'PKM_SCREEN_VIEW_AUDIT',
    defaultValue: true,
  );

  /// The application this app signs in to. Sent as `X-Application-Code` so
  /// UAM refuses a user without access up front.
  static const String applicationCode = 'PASUPU_KUMKUMA_MATRIMONY_APP';
}
