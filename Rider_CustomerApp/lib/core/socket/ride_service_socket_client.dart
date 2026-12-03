import 'package:stomp_dart_client/stomp_dart_client.dart';
import '../storage/secure_storage.dart';

/// Supplies the bearer token for the STOMP CONNECT frame.
typedef SocketTokenProvider = Future<String?> Function();

/// Subscription intentions survive slow connections and reconnects.
class RideServiceSocketClient {
  RideServiceSocketClient({
    required this.websocketUrl,
    this.logTag = 'RideServiceSocket',
    SocketTokenProvider? tokenProvider,
    this.minAuthRecoveryGap = const Duration(seconds: 30),
    DateTime Function()? now,
  })  : _tokenProvider = tokenProvider ?? (() => SecureStorageService().getToken()),
        _now = now ?? DateTime.now;

  final String websocketUrl;
  final String logTag;
  final SocketTokenProvider _tokenProvider;
  final DateTime Function() _now;

  /// At most one refresh per this gap, so a broker that is simply down does
  /// not turn every reconnect attempt into a refresh call.
  final Duration minAuthRecoveryGap;

  void Function()? onConnected;

  /// Called on a STOMP ERROR frame or a WebSocket error (an expired token is
  /// the usual cause): the owner refreshes the token; a successful refresh
  /// then calls [reconnect].
  void Function()? onAuthFailure;

  final Map<String, String> _headers = {};
  final Map<int, void Function()> _subscriptions = {};
  int _nextId = 0;
  StompClient? _client;
  DateTime? _lastAuthRecovery;
  bool get connected => _client?.connected ?? false;

  void connect() {
    if (_client != null) return;
    _client = StompClient(config: StompConfig(
      url: websocketUrl,
      stompConnectHeaders: _headers,
      beforeConnect: () async {
        final token = await _tokenProvider();
        _headers.clear();
        if (token != null) _headers['Authorization'] = 'Bearer $token';
      },
      onConnect: (_) {
        for (final subscribe in List<void Function()>.of(_subscriptions.values)) {
          subscribe();
        }
        onConnected?.call();
      },
      onStompError: (_) => handleAuthFailure(),
      onWebSocketError: (_) => handleAuthFailure(),
      reconnectDelay: const Duration(seconds: 5),
    ))..activate();
  }

  /// Asks the owner for a token refresh, rate-limited by [minAuthRecoveryGap].
  void handleAuthFailure() {
    final now = _now();
    final last = _lastAuthRecovery;
    if (last != null && now.difference(last) < minAuthRecoveryGap) return;
    _lastAuthRecovery = now;
    onAuthFailure?.call();
  }

  /// Drops the current connection and opens a new one (whose CONNECT frame
  /// carries the current token); every wanted subscription is re-made on connect.
  void reconnect() {
    final old = _client;
    if (old == null) return;
    _client = null;
    try {
      old.deactivate();
    } catch (_) {
      // Already closed.
    }
    connect();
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
      if (connected) {
        try {
          current?.call(unsubscribeHeaders: unsubscribeHeaders);
        } catch (_) {
          // Subscription belonged to a connection replaced by reconnect().
        }
      }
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
