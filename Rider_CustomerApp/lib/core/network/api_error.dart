import 'package:dio/dio.dart';

/// Reads the machine-readable parts of a failed backend call: the HTTP status
/// and the error code of the standard error envelopes (Rider_RideService puts
/// it in `errorCode`, Rider_AdminAPI's ResponseObject too; `code` and `error`
/// are checked as fallbacks). Pure and tolerant: anything that is not a
/// [DioException] with a JSON body gives nulls.
class ApiError {
  const ApiError._();

  static const List<String> _codeFields = ['errorCode', 'code', 'error'];
  static const List<String> _messageFields = ['errorMsg', 'message'];

  /// HTTP status of a failed call, or null for a transport failure.
  static int? status(Object error) =>
      error is DioException ? error.response?.statusCode : null;

  /// Backend error code of a failed call (e.g. `RIDE_INVALID_STATE`), or null.
  static String? code(Object error) {
    final data = _body(error);
    if (data == null) return null;
    for (final field in _codeFields) {
      final value = data[field];
      if (value is String && value.trim().isNotEmpty) return value.trim();
    }
    return null;
  }

  /// Backend message of a failed call, or null. Only for logging or as a last
  /// resort: user-facing copy comes from the app's own strings.
  static String? message(Object error) {
    final data = _body(error);
    if (data == null) return null;
    for (final field in _messageFields) {
      final value = data[field];
      if (value is String && value.trim().isNotEmpty) return value.trim();
    }
    return null;
  }

  /// True when the call failed with [httpStatus] and, if given, [errorCode].
  static bool matches(Object error, int httpStatus, [String? errorCode]) =>
      status(error) == httpStatus && (errorCode == null || code(error) == errorCode);

  static Map<dynamic, dynamic>? _body(Object error) {
    if (error is! DioException) return null;
    final data = error.response?.data;
    return data is Map ? data : null;
  }
}
