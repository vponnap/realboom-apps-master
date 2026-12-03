import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';

/// A canned reply for [FakeHttpAdapter].
class FakeReply {
  const FakeReply(this.status, this.body);

  final int status;
  final Object? body;
}

/// In-memory Dio adapter: records every request and answers from [handler]
/// (no network). Throwing a [DioException] from [handler] simulates a
/// transport failure.
class FakeHttpAdapter implements HttpClientAdapter {
  FakeHttpAdapter(this.handler);

  final FakeReply Function(RequestOptions options) handler;
  final List<RequestOptions> requests = [];

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    requests.add(options);
    final reply = handler(options);
    return ResponseBody.fromString(
      reply.body == null ? '' : jsonEncode(reply.body),
      reply.status,
      headers: {
        Headers.contentTypeHeader: [Headers.jsonContentType],
      },
    );
  }

  @override
  void close({bool force = false}) {}
}

/// Dio wired to [adapter], with the same base URL shape the app uses.
Dio fakeDio(FakeHttpAdapter adapter) =>
    Dio(BaseOptions(baseUrl: 'https://gateway.test/api'))
      ..httpClientAdapter = adapter;

Map<String, Object?> okEnvelope(Object? responseObject) => {
      'success': true,
      'message': 'Success',
      'responseObject': responseObject,
    };

Map<String, Object?> failEnvelope(String errorCode,
        [String message = 'failed']) =>
    {
      'success': false,
      'message': message,
      'errorCode': errorCode,
      'timestamp': '2026-10-13T10:00:00Z',
    };
