import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../config/app_config.dart';
import '../storage/secure_storage.dart';
import 'token_refresh_interceptor.dart';

/// Bumped whenever the session really is over (the refresh token was refused,
/// or there was none) so `authSessionProvider` can react without this file
/// depending on the auth feature (would be a layering violation — core must
/// not import features). A plain 401 no longer bumps this: it is handled by
/// [TokenRefreshInterceptor] first, and only an unrecoverable session gets
/// this far.
class UnauthorizedEventNotifier extends Notifier<int> {
  @override
  int build() => 0;

  void bump() => state++;
}

final unauthorizedEventProvider =
    NotifierProvider<UnauthorizedEventNotifier, int>(
      UnauthorizedEventNotifier.new,
    );

/// Bumped every time the access token is silently replaced. Anything holding
/// a copy of the token outside dio — the cached photo headers, the STOMP
/// CONNECT header — has to be rebuilt when this changes, otherwise it keeps
/// presenting the old token and starts failing on its own.
class SessionTokenRevisionNotifier extends Notifier<int> {
  @override
  int build() => 0;

  void bump() => state++;
}

final sessionTokenRevisionProvider =
    NotifierProvider<SessionTokenRevisionNotifier, int>(
      SessionTokenRevisionNotifier.new,
    );

BaseOptions _baseOptions() => BaseOptions(
  baseUrl: AppConfig.baseUrl,
  connectTimeout: AppConfig.connectTimeout,
  receiveTimeout: AppConfig.receiveTimeout,
);

/// Interceptor-free dio, used by [TokenRefreshInterceptor] for replaying the
/// request that got the 401 — going through [dioProvider] would recurse.
final _bareDioProvider = Provider<Dio>((ref) => Dio(_baseOptions()));

/// Rider_UAM client: phone OTP, refresh, logout. Every UAM call is an
/// `{requestObject: ...}` envelope answered with
/// `{success, message, responseObject, errorCode}`. Deliberately has no auth
/// interceptor — sign-in carries no token, refresh must never recurse into the
/// 401 handler, and logout attaches its own Bearer header.
///
/// `X-Application-Code` makes UAM refuse a user without PASUPU_KUMKUMA_MATRIMONY_APP access up
/// front (403) instead of issuing a token matrimonial-api would then reject.
final uamDioProvider = Provider<Dio>((ref) => createUamDio());

Dio createUamDio() => Dio(
  BaseOptions(
    baseUrl: AppConfig.uamBaseUrl,
    connectTimeout: AppConfig.connectTimeout,
    receiveTimeout: AppConfig.receiveTimeout,
    headers: const {
      'Content-Type': 'application/json',
      'X-Application-Code': AppConfig.applicationCode,
    },
  ),
);

/// Rider_OnboardingService runtime client for a not-yet-registered applicant:
/// public endpoints, no Bearer token, no auth interceptor.
final onboardingDioProvider = Provider<Dio>(
  (ref) => Dio(
    BaseOptions(
      baseUrl: AppConfig.onboardingBaseUrl,
      connectTimeout: AppConfig.connectTimeout,
      // Selfie upload is a multipart body, so allow it longer than a JSON call.
      receiveTimeout: const Duration(seconds: 60),
      sendTimeout: const Duration(seconds: 60),
    ),
  ),
);

final dioProvider = Provider<Dio>((ref) => _authenticatedDio(ref, _baseOptions()));

/// Authenticated client for Rider_AuditService screen-view reports: the same
/// Bearer token and refresh-on-401 interceptor as [dioProvider], pointed at the
/// audit base URL. A 429 (rate limit) is returned as a response, not thrown, so
/// the reporter can pause; other failures throw and are swallowed by it.
final auditDioProvider = Provider<Dio>(
  (ref) => _authenticatedDio(
    ref,
    BaseOptions(
      baseUrl: AppConfig.auditBaseUrl,
      connectTimeout: const Duration(seconds: 5),
      sendTimeout: const Duration(seconds: 5),
      receiveTimeout: const Duration(seconds: 5),
      contentType: Headers.jsonContentType,
      validateStatus: (status) =>
          status != null && (status < 400 || status == 429),
    ),
  ),
);

/// Authenticated client for Rider_NMS (device-token registration): the same Bearer
/// token and refresh-on-401 interceptor as [dioProvider], pointed at the NMS base URL.
final nmsDioProvider = Provider<Dio>(
  (ref) => _authenticatedDio(
    ref,
    BaseOptions(
      baseUrl: AppConfig.nmsBaseUrl,
      connectTimeout: AppConfig.connectTimeout,
      receiveTimeout: AppConfig.receiveTimeout,
      contentType: Headers.jsonContentType,
    ),
  ),
);

/// Authenticated client for Rider_WalletService (RealBoom credits): same
/// Bearer token and refresh-on-401 as [dioProvider], pointed at the gateway.
/// No `X-Application-Code` header, so the wallet history spans every app.
final walletServiceDioProvider = Provider<Dio>(
  (ref) => _authenticatedDio(
    ref,
    BaseOptions(
      baseUrl: AppConfig.walletServiceBaseUrl,
      connectTimeout: AppConfig.connectTimeout,
      receiveTimeout: AppConfig.receiveTimeout,
    ),
  ),
);

/// Authenticated client for Rider_FranchiseService demand votes ("Ask for
/// service here"): same Bearer token and refresh-on-401 as [dioProvider],
/// pointed at the gateway. The organization and the person come from the JWT.
final franchiseServiceDioProvider = Provider<Dio>(
  (ref) => _authenticatedDio(
    ref,
    BaseOptions(
      baseUrl: AppConfig.franchiseServiceBaseUrl,
      connectTimeout: AppConfig.connectTimeout,
      receiveTimeout: AppConfig.receiveTimeout,
      contentType: Headers.jsonContentType,
    ),
  ),
);

Dio _authenticatedDio(Ref ref, BaseOptions options) {
  final secureStorage = ref.watch(secureStorageProvider);

  final dio = Dio(options);

  dio.interceptors.add(
    TokenRefreshInterceptor(
      refreshDio: ref.watch(_bareDioProvider),
      uamDio: ref.watch(uamDioProvider),
      storage: secureStorage,
      onTokenRefreshed: () async {
        ref.read(sessionTokenRevisionProvider.notifier).bump();
      },
      onSessionExpired: () async {
        ref.read(unauthorizedEventProvider.notifier).bump();
      },
    ),
  );

  return dio;
}
