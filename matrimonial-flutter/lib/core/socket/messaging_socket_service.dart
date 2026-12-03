import 'dart:async';
import 'dart:convert';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:stomp_dart_client/stomp_dart_client.dart';

import '../config/app_config.dart';
import '../network/dio_client.dart';
import '../storage/secure_storage.dart';

final messagingSocketServiceProvider = Provider<MessagingSocketService>((ref) {
  final service = MessagingSocketService(ref);
  // The JWT is baked into the CONNECT frame at activate() time, and
  // stomp_dart_client replays those same headers on its own reconnects — so a
  // silently refreshed token has to be pushed in here, or the socket keeps
  // presenting the old one and is refused the next time it drops.
  ref.listen(sessionTokenRevisionProvider, (previous, next) {
    if (previous != next) service.reconnectWithFreshToken();
  });
  ref.onDispose(service.disconnect);
  return service;
});

/// STOMP-over-WebSocket client for matrimonial-api's `/ws-raw` endpoint.
///
/// Receive-only for messages: live pushes (new messages, typing, deletes) come
/// down it, while every send goes over REST. A STOMP SEND has no reply frame,
/// so a socket send was only ever *presumed* delivered — REST answers with the
/// persisted message, which is also what the chat history is then read back
/// from.
///
/// Unlike a typical unauthenticated WebSocket handshake, real auth here
/// happens on the STOMP CONNECT frame itself: a native `Authorization`
/// header carrying `Bearer` plus the JWT, validated server-side before the
/// session's Principal (used for the per-user `/user/queue/*` routing) is
/// set.
class MessagingSocketService {
  MessagingSocketService(this._ref);

  final Ref _ref;
  StompClient? _client;

  final _messageController = StreamController<Map<String, dynamic>>.broadcast();
  final _errorController = StreamController<Map<String, dynamic>>.broadcast();
  final _typingController = StreamController<Map<String, dynamic>>.broadcast();
  final _deletedController = StreamController<Map<String, dynamic>>.broadcast();

  /// New `MessageResponse` pushes from `/user/queue/messages`.
  Stream<Map<String, dynamic>> get messages => _messageController.stream;

  /// Business-rule failures from `/user/queue/errors` — a plain
  /// `{errorCode, message}` map, NOT the full REST `ErrorResponse` envelope.
  ///
  /// Only typing events travel up this socket now; sending goes over REST,
  /// where a rejection comes back as the HTTP response to the send itself
  /// rather than having to be correlated back out of a shared error queue.
  Stream<Map<String, dynamic>> get errors => _errorController.stream;

  /// `{conversationId, profileId, typing}` pushes from `/user/queue/typing`.
  Stream<Map<String, dynamic>> get typing => _typingController.stream;

  /// `{conversationId, messageId}` pushes from `/user/queue/messages.deleted`.
  Stream<Map<String, dynamic>> get deletedMessages => _deletedController.stream;

  bool get isConnected => _client?.connected ?? false;

  Future<void> connect() async {
    if (isConnected) return;
    final token = await _ref.read(secureStorageProvider).getToken();
    if (token == null) return;

    final completer = Completer<void>();
    _client = StompClient(
      config: StompConfig(
        url: AppConfig.websocketUrl,
        stompConnectHeaders: {'Authorization': 'Bearer $token'},
        onConnect: (frame) {
          _subscribe();
          if (!completer.isCompleted) completer.complete();
        },
        onWebSocketError: (dynamic error) {
          if (!completer.isCompleted) completer.completeError(error);
        },
        onStompError: (frame) {
          if (!completer.isCompleted) {
            completer.completeError(frame.body ?? 'STOMP error');
          }
        },
        reconnectDelay: const Duration(seconds: 5),
      ),
    )..activate();

    return completer.future;
  }

  void _subscribe() {
    _client?.subscribe(
      destination: '/user/queue/messages',
      callback: (frame) => _decodeAndAdd(frame, _messageController),
    );
    _client?.subscribe(
      destination: '/user/queue/errors',
      callback: (frame) => _decodeAndAdd(frame, _errorController),
    );
    _client?.subscribe(
      destination: '/user/queue/typing',
      callback: (frame) => _decodeAndAdd(frame, _typingController),
    );
    _client?.subscribe(
      destination: '/user/queue/messages.deleted',
      callback: (frame) => _decodeAndAdd(frame, _deletedController),
    );
  }

  void _decodeAndAdd(
    StompFrame frame,
    StreamController<Map<String, dynamic>> controller,
  ) {
    final body = frame.body;
    if (body == null || body.isEmpty) return;
    try {
      final data = jsonDecode(body);
      if (data is Map) controller.add(Map<String, dynamic>.from(data));
    } catch (_) {
      // Ignore malformed frames rather than crash the socket handler.
    }
  }

  /// Requires an existing conversation — matrimonial-api's typing endpoint
  /// is keyed by conversationId, unlike message send (which can lazily
  /// create one). No-op before the first message either side has sent.
  void sendTyping({required String conversationId, required bool typing}) {
    _client?.send(
      destination: '/app/messages.typing',
      body: jsonEncode({'conversationId': conversationId, 'typing': typing}),
    );
  }

  /// No-op unless a socket is actually up: an idle app has nothing to
  /// reconnect, and `connect()` is called on demand by the messaging screens.
  Future<void> reconnectWithFreshToken() async {
    if (_client == null) return;
    disconnect();
    await connect();
  }

  void disconnect() {
    _client?.deactivate();
    _client = null;
  }
}
