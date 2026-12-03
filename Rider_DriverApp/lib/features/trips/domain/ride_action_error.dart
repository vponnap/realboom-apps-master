import 'package:dio/dio.dart';

import 'trip_action_constants.dart';

/// A failed trip action, read from the ride service's error envelope
/// (`{status:false, errorMsg, errorCode, ...extra fields}`). The extra fields
/// (distanceMeters, radiusMeters) are read from the envelope itself or from a
/// nested `object` / `data` / `details` map, so either backend shape works.
class RideActionError {
  const RideActionError({
    this.httpStatus,
    this.code,
    this.serverMessage,
    this.distanceMeters,
    this.radiusMeters,
    this.isNetwork = false,
  });

  final int? httpStatus;
  final String? code;
  final String? serverMessage;
  final double? distanceMeters;
  final double? radiusMeters;

  /// No answer from the server at all (offline, timeout).
  final bool isNetwork;

  factory RideActionError.from(Object error) {
    if (error is! DioException) return const RideActionError();
    final response = error.response;
    if (response == null) return const RideActionError(isNetwork: true);
    final data = response.data;
    if (data is! Map) return RideActionError(httpStatus: response.statusCode);

    String? message;
    for (final field in RideErrorCodes.messageFields) {
      final value = data[field]?.toString().trim();
      if (value != null && value.isNotEmpty) {
        message = value;
        break;
      }
    }
    String? code;
    for (final field in RideErrorCodes.codeFields) {
      final value = data[field]?.toString().trim();
      if (value != null && value.isNotEmpty) {
        code = value;
        break;
      }
    }
    code ??= message == null ? null : _codeInText(message);

    double? number(String key) {
      final direct = data[key];
      if (direct is num) return direct.toDouble();
      for (final field in RideErrorCodes.detailFields) {
        final nested = data[field];
        if (nested is Map && nested[key] is num) return (nested[key] as num).toDouble();
      }
      return null;
    }

    return RideActionError(
      httpStatus: response.statusCode,
      code: code,
      serverMessage: message,
      distanceMeters: number('distanceMeters'),
      radiusMeters: number('radiusMeters'),
    );
  }

  static String? _codeInText(String text) {
    for (final code in RideErrorCodes.all) {
      if (text.contains(code)) return code;
    }
    return null;
  }
}
