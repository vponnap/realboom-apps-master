import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:pasupu_kunkuma_matrimony/core/storage/secure_storage.dart';

/// One request as seen by [FakeAdapter].
class RecordedRequest {
  RecordedRequest(
    this.method,
    this.path,
    this.headers,
    this.body, [
    this.queryParameters = const {},
  ]);

  final String method;
  final String path;
  final Map<String, dynamic> headers;
  final Object? body;
  final Map<String, dynamic> queryParameters;
}

/// A scripted `HttpClientAdapter`: [handler] answers each request with
/// (status, json body), or throws a [DioException] to simulate no network.
class FakeAdapter implements HttpClientAdapter {
  FakeAdapter(this.handler);

  final (int, Object?) Function(RecordedRequest request) handler;
  final List<RecordedRequest> requests = [];

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    final request = RecordedRequest(
      options.method,
      options.path,
      Map<String, dynamic>.from(options.headers),
      options.data,
      Map<String, dynamic>.from(options.queryParameters),
    );
    requests.add(request);
    final (status, body) = handler(request);
    return ResponseBody.fromString(
      jsonEncode(body),
      status,
      headers: {
        Headers.contentTypeHeader: ['application/json'],
      },
    );
  }

  @override
  void close({bool force = false}) {}
}

Dio fakeDio(FakeAdapter adapter, {String baseUrl = 'http://test'}) {
  final dio = Dio(BaseOptions(baseUrl: baseUrl));
  dio.httpClientAdapter = adapter;
  return dio;
}

/// In-memory [SecureStorageService] (the real one needs platform channels).
class FakeSecureStorage extends SecureStorageService {
  String? token;
  String? refreshToken;
  String? pendingSubmissionId;
  bool cleared = false;

  @override
  Future<void> saveSession({
    required String token,
    required String? refreshToken,
  }) async {
    this.token = token;
    this.refreshToken = refreshToken;
  }

  @override
  Future<String?> getToken() async => token;

  @override
  Future<String?> getRefreshToken() async => refreshToken;

  @override
  Future<bool> hasToken() async => token != null;

  @override
  Future<String?> getLocale() async => null;

  @override
  Future<void> clearSession() async {
    token = null;
    refreshToken = null;
    cleared = true;
  }

  @override
  Future<void> savePendingSubmissionId(String submissionId) async {
    pendingSubmissionId = submissionId;
  }

  @override
  Future<String?> getPendingSubmissionId() async => pendingSubmissionId;

  @override
  Future<void> clearPendingSubmission() async {
    pendingSubmissionId = null;
  }
}
