import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../storage/secure_storage.dart';
import 'auth_interceptor.dart';
import '../config/app_config.dart';
import 'token_refresh_service.dart';

final dioProvider = Provider<Dio>((ref) => _authenticatedDio(
      ref,
      AppConfig.baseUrl,
    ));

final bookingApiDioProvider = Provider<Dio>((ref) => _authenticatedDio(
      ref,
      AppConfig.apiBaseUrl,
    ));

final bookingDioProvider = Provider<Dio>((ref) => _authenticatedDio(
      ref,
      AppConfig.bookingBaseUrl,
    ));

final irctcDioProvider = Provider<Dio>((ref) => _authenticatedDio(
      ref,
      AppConfig.irctcBaseUrl,
    ));

final uamDioProvider = Provider<Dio>((ref) => _authenticatedDio(
      ref,
      AppConfig.uamBaseUrl,
    ));

final customerServiceDioProvider = Provider<Dio>((ref) => _authenticatedDio(
      ref,
      AppConfig.customerServiceBaseUrl,
    ));

final nmsDioProvider = Provider<Dio>((ref) => _authenticatedDio(
      ref,
      AppConfig.nmsBaseUrl,
    ));

final rideServiceDioProvider = Provider<Dio>((ref) => _authenticatedDio(
      ref,
      AppConfig.rideServiceBaseUrl,
    ));

final paymentServiceDioProvider = Provider<Dio>((ref) => _authenticatedDio(
      ref,
      AppConfig.paymentServiceBaseUrl,
    ));

final walletServiceDioProvider = Provider<Dio>((ref) => _authenticatedDio(
      ref,
      AppConfig.walletServiceBaseUrl,
    ));

final locationServiceDioProvider = Provider<Dio>((ref) => _authenticatedDio(
      ref,
      AppConfig.locationServiceBaseUrl,
    ));

final pricingServiceDioProvider = Provider<Dio>((ref) => _authenticatedDio(
      ref,
      AppConfig.pricingServiceBaseUrl,
    ));

final adminApiDioProvider = Provider<Dio>((ref) => _authenticatedDio(
      ref,
      AppConfig.adminApiBaseUrl,
    ));

final configServiceDioProvider = Provider<Dio>((ref) => _authenticatedDio(
      ref,
      AppConfig.configServiceBaseUrl,
    ));

final franchiseServiceDioProvider = Provider<Dio>((ref) => _authenticatedDio(
      ref,
      AppConfig.franchiseServiceBaseUrl,
    ));

// Onboarding runtime endpoints are public (no JWT required — see JwtAuthFilter), but reusing
// _authenticatedDio is harmless: it just attaches a token if one already exists, and the
// refresh-retry path only fires on a 401, which these endpoints never return for that reason.
final onboardingDioProvider = Provider<Dio>((ref) => _authenticatedDio(
      ref,
      AppConfig.onboardingBaseUrl,
    ));

Dio _authenticatedDio(Ref ref, String baseUrl) {
  final secureStorage = ref.watch(secureStorageProvider);
  final tokenRefreshService = ref.watch(tokenRefreshServiceProvider);
  final dio = Dio(
    BaseOptions(
      baseUrl: baseUrl,
      connectTimeout: AppConfig.connectTimeout,
      receiveTimeout: AppConfig.receiveTimeout,
      headers: const {'Content-Type': 'application/json'},
    ),
  );

  dio.interceptors.add(AuthInterceptor(
    dio: dio,
    storage: secureStorage,
    refreshService: tokenRefreshService,
  ));

  return dio;
}
