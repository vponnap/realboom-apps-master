import 'package:flutter/foundation.dart';
import 'package:stomp_dart_client/stomp_dart_client.dart';

import '../storage/secure_storage.dart';

/// Supplies the access token for the STOMP CONNECT frame.
typedef SocketTokenProvider = Future<String?> Function();

/// Told when the server refused the connection for authentication; [failedToken] is the token that was sent.
typedef SocketAuthErrorHandler = Future<void> Function(String? failedToken);

/// Subscription intentions survive slow connections and reconnects.
///
/// Every (re)connect asks [tokenProvider] for the token (the app passes `TokenRefreshService.getValidAccessToken`, so
/// an expiring token is refreshed first). When the server answers an ERROR frame or refuses the handshake for
/// authentication, [onAuthError] refreshes the session and the client's own reconnect picks up the new token.
class RideServiceSocketClient {
  RideServiceSocketClient({
    required this.websocketUrl,
    this.logTag = 'RideServiceSocket',
    SocketTokenProvider? tokenProvider,
    this.onAuthError,
  }) : _tokenProvider = tokenProvider ?? (() => SecureStorageService().getToken());

  final String websocketUrl;
  final String logTag;
  final SocketTokenProvider _tokenProvider;
  final SocketAuthErrorHandler? onAuthError;
  void Function()? onConnected;
  void Function()? onDisconnected;
  final Map<String, String> _headers = {};
  final Map<int, void Function()> _subscriptions = {};
  int _nextId = 0;
  StompClient? _client;
  String? _lastToken;
  Future<void>? _authRecovery;
  bool get connected => _client?.connected ?? false;

  /// Words of an ERROR frame or handshake failure that mean the token was refused.
  static const List<String> _authErrorMarkers = ['401', 'unauthor', 'expired', 'jwt', 'token', 'authenticat'];

  /// True when [message] (an ERROR frame's headers/body or a socket error) says the token was refused.
  static bool isAuthError(String? message) {
    if (message == null || message.isEmpty) return false;
    final lower = message.toLowerCase();
    return _authErrorMarkers.any(lower.contains);
  }

  void connect() {
    if (_client != null) return;
    _client = StompClient(config: StompConfig(
      url: websocketUrl,
      stompConnectHeaders: _headers,
      beforeConnect: () async {
        // A pending refresh (after an auth error) finishes before the next CONNECT.
        await _authRecovery;
        String? token;
        try {
          token = await _tokenProvider();
        } catch (error) {
          debugPrint('[$logTag] no token for connect: $error');
        }
        _lastToken = token;
        _headers.clear();
        if (token != null) _headers['Authorization'] = 'Bearer $token';
      },
      onConnect: (_) {
        for (final subscribe in List<void Function()>.of(_subscriptions.values)) {
          subscribe();
        }
        onConnected?.call();
      },
      onDisconnect: (_) => onDisconnected?.call(),
      onStompError: (frame) {
        final message = '${frame.headers['message'] ?? ''} ${frame.body ?? ''}';
        debugPrint('[$logTag] STOMP error: $message');
        if (isAuthError(message)) _recoverAuth();
      },
      onWebSocketError: (error) {
        debugPrint('[$logTag] socket error: $error');
        if (isAuthError(error?.toString())) _recoverAuth();
      },
      reconnectDelay: const Duration(seconds: 5),
    ))..activate();
  }

  /// Refreshes once per failure burst; the client's reconnect then connects with the new token.
  void _recoverAuth() {
    final handler = onAuthError;
    if (handler == null || _authRecovery != null) return;
    _authRecovery = handler(_lastToken).catchError((Object error) {
      debugPrint('[$logTag] token refresh after auth error failed: $error');
    }).whenComplete(() => _authRecovery = null);
  }

  StompUnsubscribe subscribeWithRetry({
    required String destination,
    required void Function(StompFrame) callback,
    bool Function() stillWanted = _alwaysWanted,
  }) {
    final id = _nextId++;
    StompUnsubscribe? current;
    void subscribe() {
      if (!connected || !stillWanted()) return;
      current = _client!.subscribe(destination: destination, callback: callback);
    }
    _subscriptions[id] = subscribe;
    if (connected) { subscribe(); } else { connect(); }
    return ({Map<String, String>? unsubscribeHeaders}) {
      _subscriptions.remove(id);
      if (connected) current?.call(unsubscribeHeaders: unsubscribeHeaders);
      current = null;
    };
  }
  static bool _alwaysWanted() => true;
  void dispose() {
    _subscriptions.clear();
    _client?.deactivate();
    _client = null;
  }
}
