abstract final class AppConfig {
  static const apiBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: 'http://35.154.15.238:9003',
  );
  static const socketUrl = String.fromEnvironment(
    'WEBSOCKET_URL',
    defaultValue: 'ws://35.154.15.238:9003/ws',
  );
  static const locationInterval = Duration(seconds: 8);
}
