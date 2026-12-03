import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/core/network/token_refresh_service.dart';

void main() {
  group('isRefreshRejection', () {
    test('UAM refusing the refresh token ends the session', () {
      expect(isRefreshRejection(400), isTrue);
      expect(isRefreshRejection(401), isTrue);
      expect(isRefreshRejection(403), isTrue);
    });

    test('rate limits, server errors and no answer keep the session', () {
      for (final status in [null, 404, 408, 429, 500, 502, 503, 504]) {
        expect(isRefreshRejection(status), isFalse, reason: 'HTTP $status must not log the user out');
      }
    });
  });
}
