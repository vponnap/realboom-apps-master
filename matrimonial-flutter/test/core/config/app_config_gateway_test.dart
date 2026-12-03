import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/config/app_config.dart';

void main() {
  group('AppConfig defaults (no --dart-define)', () {
    test('the gateway is the shared ops gateway', () {
      expect(AppConfig.gatewayOrigin, 'https://ops.pasupukumkuma.net');
    });

    test('every service is reached through the gateway, not localhost', () {
      const gateway = 'https://ops.pasupukumkuma.net';
      expect(AppConfig.baseUrl, '$gateway/api/v1/matrimony');
      expect(AppConfig.uamBaseUrl, '$gateway/api/v1/uam');
      expect(AppConfig.onboardingBaseUrl, '$gateway/api/v1/onboarding');
      expect(AppConfig.auditBaseUrl, '$gateway/api/v1/audit');
      expect(AppConfig.nmsBaseUrl, '$gateway/api/v1/nms');
      expect(AppConfig.walletServiceBaseUrl, '$gateway/api');
      expect(AppConfig.franchiseServiceBaseUrl, '$gateway/api');
    });

    test('the realtime socket follows the API URL', () {
      expect(
        AppConfig.websocketUrl,
        'wss://ops.pasupukumkuma.net/api/v1/matrimony/ws-raw',
      );
    });
  });
}
