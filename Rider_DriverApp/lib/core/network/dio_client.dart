import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../api/api_endpoints.dart';
import '../config/app_config.dart';
import 'token_refresh_service.dart';

/// Marks a request that is already the retry after a token refresh, so it is never refreshed again.
const String tokenRefreshRetryKey = 'isTokenRefreshRetry';

/// Attaches the access token (refreshed first when it is about to expire) and handles a 401:
///
/// * refresh once through the shared [TokenRefreshService] (single-flight) and retry the request;
/// * the session is cleared only when the refresh itself says the session is over (it answered null);
/// * a retry that fails again, or a refresh that could not reach UAM, is passed on without touching the session;
/// * a 401 from UAM's own sign-in surface, or on a retry, is passed on as is (bad credentials, not an expired token).
class AuthInterceptor extends Interceptor {
  AuthInterceptor({
    required Dio dio,
    required TokenRefreshService refreshService,
    this.unavailableRetryDelay = const Duration(milliseconds: 1500),
  })  : _dio = dio,
        _refresh = refreshService;

  final Dio _dio;
  final TokenRefreshService _refresh;

  /// Wait before asking UAM a second time when the first refresh could not reach it. Right after the app comes back
  /// from the background the network is often not up yet: one delayed retry turns that into a normal refresh
  /// instead of a 401 that screens read as "session expired".
  final Duration unavailableRetryDelay;

  @override
  Future<void> onRequest(RequestOptions options, RequestInterceptorHandler handler) async {
    if (options.extra[tokenRefreshRetryKey] != true) {
      String? token;
      try {
        token = await _refresh.getValidAccessToken();
      } catch (error) {
        debugPrint('[Auth] could not read the access token: $error');
      }
      if (token != null && token.isNotEmpty) {
        options.headers['Authorization'] = 'Bearer $token';
      }
    }
    handler.next(options);
  }

  @override
  Future<void> onError(DioException err, ErrorInterceptorHandler handler) async {
    final error = err;
    final failedRequest = error.requestOptions;
    final isRetryable = error.response?.statusCode == 401 &&
        failedRequest.extra[tokenRefreshRetryKey] != true &&
        !failedRequest.path.contains(UamServiceEndpoints.authPathPrefix);
    if (!isRetryable) return handler.next(error);

    final String? newToken;
    try {
      newToken = await _refreshWithOneRetry(_bearerOf(failedRequest));
    } catch (refreshError) {
      // UAM still unreachable: keep the session, the caller sees the original 401 and may retry later.
      debugPrint('[Auth] token refresh unavailable: $refreshError');
      return handler.next(error);
    }
    if (newToken == null) {
      await _refresh.endSession();
      return handler.next(error);
    }
    failedRequest.headers['Authorization'] = 'Bearer $newToken';
    failedRequest.extra[tokenRefreshRetryKey] = true;
    try {
      final retryResponse = await _dio.fetch<dynamic>(failedRequest);
      return handler.resolve(retryResponse);
    } on DioException catch (retryError) {
      // The token is fresh; whatever failed now is about this request, not the session.
      return handler.next(retryError);
    }
  }

  /// A refresh, asked once more after [unavailableRetryDelay] when UAM could not be reached the first time.
  Future<String?> _refreshWithOneRetry(String? failedToken) async {
    try {
      return await _refresh.refreshAccessToken(failedToken: failedToken);
    } on TokenRefreshUnavailable {
      await Future<void>.delayed(unavailableRetryDelay);
      return _refresh.refreshAccessToken(failedToken: failedToken);
    }
  }

  static String? _bearerOf(RequestOptions options) {
    final header = options.headers['Authorization']?.toString();
    if (header == null || !header.startsWith('Bearer ')) return null;
    return header.substring('Bearer '.length);
  }
}

/// A Dio for [baseUrl] with the [AuthInterceptor].
Dio buildAuthDio(String baseUrl, TokenRefreshService tokenRefreshService) {
  final dio = Dio(BaseOptions(
    baseUrl: baseUrl,
    connectTimeout: AppConfig.connectTimeout,
    receiveTimeout: AppConfig.receiveTimeout,
  ));
  dio.interceptors.add(AuthInterceptor(dio: dio, refreshService: tokenRefreshService));
  return dio;
}

/// Rider_UAM identity/auth surface (port 9003 /api/v1/uam)
final uamDioProvider = Provider<Dio>((ref) {
  return buildAuthDio(AppConfig.uamBaseUrl, ref.watch(tokenRefreshServiceProvider));
});

/// Rider_DispatchService driver profile/KYC surface (port 9012 /api/v1)
final dispatchServiceDioProvider = Provider<Dio>((ref) {
  return buildAuthDio(AppConfig.dispatchServiceBaseUrl, ref.watch(tokenRefreshServiceProvider));
});

/// Rider_NMS FCM device-token surface (port 9015 /api/nms)
final nmsDioProvider = Provider<Dio>((ref) {
  return buildAuthDio(AppConfig.nmsBaseUrl, ref.watch(tokenRefreshServiceProvider));
});

/// Rider_RideService chat/call-signaling surface (port 9013 /api/v1)
final rideServiceDioProvider = Provider<Dio>((ref) {
  return buildAuthDio(AppConfig.rideServiceBaseUrl, ref.watch(tokenRefreshServiceProvider));
});

/// Rider_DriverEarningsService surface (earnings, incentives, payouts) via the gateway
final driverEarningsServiceDioProvider = Provider<Dio>((ref) {
  return buildAuthDio(AppConfig.driverEarningsServiceBaseUrl, ref.watch(tokenRefreshServiceProvider));
});

/// Rider_WalletService credit wallet of the signed-in driver, via the gateway
final walletServiceDioProvider = Provider<Dio>((ref) {
  return buildAuthDio(AppConfig.walletServiceBaseUrl, ref.watch(tokenRefreshServiceProvider));
});

/// Rider_FranchiseService demand votes of the signed-in driver ("I want to drive here"), via the gateway
final franchiseServiceDioProvider = Provider<Dio>((ref) {
  return buildAuthDio(AppConfig.franchiseServiceBaseUrl, ref.watch(tokenRefreshServiceProvider));
});

/// Rider_LocationService driver GPS-ping surface (port 9011 /api/v1)
final locationServiceDioProvider = Provider<Dio>((ref) {
  return buildAuthDio(AppConfig.locationServiceBaseUrl, ref.watch(tokenRefreshServiceProvider));
});

/// Rider_OnboardingService runtime surface, via the gateway (/api/rider/onboarding). Endpoints
/// are public (no JWT required — see JwtAuthFilter), but reusing buildAuthDio is harmless: it
/// just attaches a token if one already exists, and the refresh-retry path only fires on a 401,
/// which these endpoints never return for that reason.
final onboardingDioProvider = Provider<Dio>((ref) {
  return buildAuthDio(AppConfig.onboardingBaseUrl, ref.watch(tokenRefreshServiceProvider));
});

/// Rider_ConfigService public content (support contacts), via the gateway. The bearer token is sent.
final configServiceDioProvider = Provider<Dio>((ref) {
  return buildAuthDio(AppConfig.configServiceBaseUrl, ref.watch(tokenRefreshServiceProvider));
});

/// Rider_AdminAPI self-service help desk (support tickets), via the gateway.
final adminApiDioProvider = Provider<Dio>((ref) {
  return buildAuthDio(AppConfig.adminApiBaseUrl, ref.watch(tokenRefreshServiceProvider));
});

/// Rider_CustomerService (driver's rating of the rider), via the gateway.
final customerServiceDioProvider = Provider<Dio>((ref) {
  return buildAuthDio(AppConfig.customerServiceBaseUrl, ref.watch(tokenRefreshServiceProvider));
});
