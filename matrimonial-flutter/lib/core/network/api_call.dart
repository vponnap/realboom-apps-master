import 'package:dio/dio.dart';

import 'api_exception.dart';

/// Wrap every repository's dio call with this so a raw [DioException] never
/// leaks past the data layer — callers always catch [ApiException].
Future<T> guardApi<T>(Future<T> Function() call) async {
  try {
    return await call();
  } on DioException catch (e) {
    throw ApiException.fromDioException(e);
  }
}
