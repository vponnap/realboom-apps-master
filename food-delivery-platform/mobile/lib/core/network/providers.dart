import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../storage/token_storage.dart';
import 'api_client.dart';
import 'order_updates_service.dart';

final tokenStorageProvider = Provider<TokenStorage>((ref) {
  final storage = TokenStorage();
  ref.onDispose(storage.dispose);
  return storage;
});
final apiClientProvider = Provider<ApiClient>(
  (ref) => ApiClient(ref.watch(tokenStorageProvider)),
);
final orderUpdatesProvider = Provider<OrderUpdatesService>(
  (ref) => OrderUpdatesService(ref.watch(tokenStorageProvider)),
);
