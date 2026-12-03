import 'package:dio/dio.dart';

import '../config/app_config.dart';
import 'analytics_constants.dart';
import 'screen_view_reporter.dart';

/// Builds the HTTP sender for [ScreenViewReporter].
///
/// Uses its own bare Dio (same gateway origin and bearer token as the app's authenticated
/// clients) on purpose: the shared clients' interceptors refresh tokens and clear the session on
/// 401, which a background audit post must never trigger. Failures never throw.
ScreenViewSender buildScreenViewSender({
  required Future<String?> Function() readToken,
  Dio? dio,
}) {
  final client = dio ??
      Dio(BaseOptions(
        baseUrl: AppConfig.gatewayOrigin,
        connectTimeout: AnalyticsConstants.requestTimeout,
        sendTimeout: AnalyticsConstants.requestTimeout,
        receiveTimeout: AnalyticsConstants.requestTimeout,
        contentType: Headers.jsonContentType,
        validateStatus: (_) => true,
      ));
  return (events) async {
    try {
      final token = await readToken();
      if (token == null || token.isEmpty) return ScreenViewSendResult.failed;
      final response = await client.post<Object?>(
        AnalyticsConstants.screenViewsPath,
        data: {'events': events},
        options: Options(headers: {'Authorization': 'Bearer $token'}),
      );
      final status = response.statusCode ?? 0;
      if (status == 429) return ScreenViewSendResult.rateLimited;
      if (status >= 200 && status < 300) return ScreenViewSendResult.sent;
      return ScreenViewSendResult.failed;
    } catch (_) {
      return ScreenViewSendResult.failed;
    }
  };
}
