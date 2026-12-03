/// Tunables and wire constants for the screen-view audit reporter.
///
/// Wire contract: Rider_AuditService `POST /api/v1/audit/screen-views`, reached through the
/// gateway at `/api/v1/audit/screen-views` (service prefix `audit` + controller path). Body `{"events": [ScreenViewInput...]}`, max 50 per call, 60 events per user
/// per minute (429 beyond that). User id and role come from the bearer token, never the body.
class AnalyticsConstants {
  AnalyticsConstants._();

  static const String screenViewsPath = '/api/v1/audit/screen-views';

  /// `appChannel` value the audit service understands for this app.
  static const String appChannel = 'CUSTOMER_APP';

  /// Events kept in memory while waiting to be sent; the oldest is dropped beyond this.
  static const int maxBuffered = 200;

  /// Events per request (the server accepts up to 50).
  static const int batchSize = 20;

  static const Duration flushInterval = Duration(seconds: 15);

  /// How long to stop sending after a 429.
  static const Duration rateLimitPause = Duration(seconds: 60);

  static const Duration requestTimeout = Duration(seconds: 5);

  /// Server-side limit for a screen key (also the audit column width).
  static const int maxKeyLength = 100;

  /// Matches the audit service's `IngestConstants.SCREEN_KEY`.
  static final RegExp screenKeyPattern =
      RegExp(r'^[a-z][a-z0-9_-]*(\.[a-z0-9_-]+)*$');
}
