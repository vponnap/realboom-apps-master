/// Tunables and wire constants for the screen-view audit reporter.
///
/// Wire contract (Rider_AuditService `ScreenViewController`): `POST
/// {auditBaseUrl}/screen-views` with `{"events": [ScreenViewInput...]}`, 1-50 events
/// per call, 60 events per user per minute (429 beyond that, with Retry-After).
/// The user id and roles come from the bearer token, never the body.
class AnalyticsConstants {
  AnalyticsConstants._();

  /// Appended to `AppConfig.auditBaseUrl` (which already ends in `/api/v1/audit`).
  static const String screenViewsPath = '/screen-views';

  /// `appChannel` values the audit service accepts for clients are exactly WEB,
  /// ADMIN_WEB, CUSTOMER_APP and DRIVER_APP (IngestConstants.CLIENT_CHANNELS);
  /// there is no matrimony channel. A matrimony member is a CUSTOMER user on a
  /// mobile app, so this reports as CUSTOMER_APP and the `matrimony` feature
  /// prefix of every screen key tells it apart.
  static const String appChannel = 'CUSTOMER_APP';

  /// Events kept in memory while waiting to be sent; the oldest is dropped beyond this.
  static const int maxBuffered = 200;

  /// Events per request (the server accepts up to 50).
  static const int batchSize = 20;

  static const Duration flushInterval = Duration(seconds: 15);

  /// How long to stop sending after a 429.
  static const Duration rateLimitPause = Duration(seconds: 60);

  /// How long to stop sending after the server refuses the member (401 or 403): such a refusal repeats for every batch
  /// until something changes on the server, so retrying on every screen only floods the logs.
  static const Duration refusedPause = Duration(minutes: 15);

  static const Duration requestTimeout = Duration(seconds: 5);

  /// Server-side limit for a screen key (also the audit column width).
  static const int maxKeyLength = 100;

  /// Matches the audit service's `IngestConstants.SCREEN_KEY`.
  static final RegExp screenKeyPattern = RegExp(
    r'^[a-z][a-z0-9_-]*(\.[a-z0-9_-]+)*$',
  );
}
