import 'package:dio/dio.dart';

import 'analytics_constants.dart';
import 'screen_view_reporter.dart';

/// Builds the HTTP sender for [ScreenViewReporter] on the app's authenticated
/// audit client (`auditDioProvider`: Bearer token plus the shared
/// token-refresh interceptor), so a background post never goes out
/// unauthenticated. A 429 is surfaced as [ScreenViewSendResult.rateLimited], a 401 / 403 as
/// [ScreenViewSendResult.refused]; every other problem, including thrown errors, is [ScreenViewSendResult.failed].
/// Never throws.
ScreenViewSender buildScreenViewSender({required Dio dio}) {
  return (events) async {
    try {
      final response = await dio.post<Object?>(
        AnalyticsConstants.screenViewsPath,
        data: {'events': events},
      );
      final status = response.statusCode ?? 0;
      if (status == 429) return ScreenViewSendResult.rateLimited;
      if (status == 401 || status == 403) return ScreenViewSendResult.refused;
      if (status >= 200 && status < 300) return ScreenViewSendResult.sent;
      return ScreenViewSendResult.failed;
    } on DioException catch (e) {
      final status = e.response?.statusCode;
      if (status == 429) return ScreenViewSendResult.rateLimited;
      if (status == 401 || status == 403) return ScreenViewSendResult.refused;
      return ScreenViewSendResult.failed;
    } catch (_) {
      return ScreenViewSendResult.failed;
    }
  };
}
