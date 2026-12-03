import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/config/app_config.dart';

String resolve({
  String onboarding = '',
  String api = '',
  String host = 'localhost',
}) => AppConfig.resolveOnboardingBaseUrl(
  onboardingOverride: onboarding,
  apiBaseUrlOverride: api,
  localHost: host,
);

void main() {
  group('AppConfig.resolveOnboardingBaseUrl', () {
    test('an explicit onboarding URL always wins', () {
      expect(
        resolve(
          onboarding: 'https://other.example.com/api/v1/onboarding',
          api: 'https://gateway.example.com/api/v1/matrimony',
        ),
        'https://other.example.com/api/v1/onboarding',
      );
    });

    test('follows the gateway of the API URL when only that is set', () {
      expect(
        resolve(api: 'https://gateway.example.com/api/v1/matrimony'),
        'https://gateway.example.com/api/v1/onboarding',
      );
    });

    test('ignores a trailing slash on the API URL', () {
      expect(
        resolve(api: 'https://gateway.example.com/api/v1/matrimony/'),
        'https://gateway.example.com/api/v1/onboarding',
      );
    });

    test('falls back to the local service when the API URL has an unexpected shape', () {
      expect(
        resolve(api: 'https://gateway.example.com/custom'),
        'http://localhost:9019/api/v1/onboarding',
      );
    });

    test('targets the local onboarding service when nothing is configured', () {
      expect(
        resolve(host: '10.0.2.2'),
        'http://10.0.2.2:9019/api/v1/onboarding',
      );
    });
  });
}
