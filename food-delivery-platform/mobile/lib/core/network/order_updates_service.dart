import 'dart:async';
import 'dart:convert';

import 'package:web_socket_channel/io.dart';

import '../constants/api_constants.dart';
import '../storage/token_storage.dart';

class OrderUpdatesService {
  OrderUpdatesService(this._tokens);
  final TokenStorage _tokens;

  Future<OrderUpdateSubscription> subscribe(String orderId) async {
    final token = await _tokens.readAccessToken();
    if (token == null) throw StateError('Authentication required');
    final httpUri = Uri.parse(ApiConstants.baseUrl);
    final uri = httpUri.replace(
      scheme: httpUri.scheme == 'https' ? 'wss' : 'ws',
      path: '/ws/orders',
      query: null,
    );
    final channel = IOWebSocketChannel.connect(
      uri,
      headers: {'Authorization': 'Bearer $token'},
      pingInterval: const Duration(seconds: 10),
    );
    await channel.ready;
    final controller = StreamController<Map<String, dynamic>>.broadcast();
    late final StreamSubscription<dynamic> socket;
    socket = channel.stream.listen(
      (dynamic value) {
        for (final frame in value.toString().split('\u0000')) {
          if (frame.startsWith('CONNECTED')) {
            channel.sink.add(
              'SUBSCRIBE\nid:order-$orderId\ndestination:/topic/orders/$orderId\nack:auto\n\n\u0000',
            );
            channel.sink.add(
              'SUBSCRIBE\nid:location-$orderId\ndestination:/topic/orders/$orderId/driver-location\nack:auto\n\n\u0000',
            );
          } else if (frame.startsWith('MESSAGE')) {
            final separator = frame.indexOf('\n\n');
            if (separator > -1) {
              final decoded = jsonDecode(frame.substring(separator + 2));
              if (decoded is Map<String, dynamic>) {
                final headers = frame.substring(0, separator);
                controller.add({
                  ...decoded,
                  'eventType':
                      headers.contains('/driver-location')
                          ? 'DRIVER_LOCATION'
                          : 'ORDER_STATUS',
                });
              }
            }
          } else if (frame.startsWith('ERROR')) {
            controller.addError(StateError(frame));
          }
        }
      },
      onError: controller.addError,
      onDone: controller.close,
    );
    channel.sink.add(
      'CONNECT\naccept-version:1.2\nheart-beat:10000,10000\n\n\u0000',
    );
    return OrderUpdateSubscription(controller.stream, () async {
      channel.sink.add('DISCONNECT\nreceipt:close\n\n\u0000');
      await socket.cancel();
      await channel.sink.close();
      await controller.close();
    });
  }
}

class OrderUpdateSubscription {
  const OrderUpdateSubscription(this.updates, this.dispose);
  final Stream<Map<String, dynamic>> updates;
  final Future<void> Function() dispose;
}
