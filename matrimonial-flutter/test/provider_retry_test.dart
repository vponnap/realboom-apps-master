import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/network/api_exception.dart';
import 'package:pasupu_kunkuma_matrimony/core/network/provider_retry.dart';

ApiException _api(int status) =>
    ApiException(status: status, errorCode: 'X', message: 'm');

void main() {
  group('providerRetry', () {
    test('never retries an answer the server will keep giving', () {
      for (final status in [400, 401, 403, 404, 409, 422]) {
        expect(providerRetry(0, _api(status)), isNull, reason: '$status');
      }
    });

    test('retries a timeout, throttling, a server error and no connection', () {
      for (final status in [408, 429, 500, 502, 503, 0]) {
        expect(providerRetry(0, _api(status)), isNotNull, reason: '$status');
      }
      expect(providerRetry(0, Exception('socket')), isNotNull);
    });

    test('backs off and gives up after a few attempts', () {
      final error = _api(503);
      expect(providerRetry(0, error), const Duration(milliseconds: 500));
      expect(providerRetry(1, error), const Duration(seconds: 1));
      expect(providerRetry(2, error), const Duration(seconds: 2));
      expect(providerRetry(kProviderMaxRetries, error), isNull);
    });
  });
}
