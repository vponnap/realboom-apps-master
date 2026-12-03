import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';

/// Answers every request through [handler] (status code and JSON body), recording what was asked.
class FakeHttpAdapter implements HttpClientAdapter {
  FakeHttpAdapter(this.handler);

  final Future<(int, Object?)> Function(RequestOptions options) handler;
  final List<RequestOptions> requests = [];

  /// The Authorization header of each request as it was sent (the options object itself is reused by a retry).
  final List<String?> authHeaders = [];

  @override
  Future<ResponseBody> fetch(RequestOptions options, Stream<Uint8List>? requestStream, Future<void>? cancelFuture) async {
    requests.add(options);
    authHeaders.add(options.headers['Authorization']?.toString());
    final (status, body) = await handler(options);
    return ResponseBody.fromString(
      body == null ? '' : jsonEncode(body),
      status,
      headers: {
        Headers.contentTypeHeader: [Headers.jsonContentType],
      },
    );
  }

  @override
  void close({bool force = false}) {}
}

/// A Dio whose requests are answered by [adapter].
Dio fakeDio(FakeHttpAdapter adapter, {String baseUrl = 'http://test'}) =>
    Dio(BaseOptions(baseUrl: baseUrl))..httpClientAdapter = adapter;

/// An unsigned JWT that expires at [exp].
String jwtExpiringAt(DateTime exp, {String subject = 'driver-1'}) {
  String part(Map<String, Object> map) => base64Url.encode(utf8.encode(jsonEncode(map))).replaceAll('=', '');
  return '${part({'alg': 'none'})}.${part({'sub': subject, 'exp': exp.millisecondsSinceEpoch ~/ 1000})}.sig';
}

/// UAM's refresh answer.
Map<String, Object> refreshAnswer(String token, String refreshToken) => {
      'responseObject': {'token': token, 'refreshToken': refreshToken},
    };
