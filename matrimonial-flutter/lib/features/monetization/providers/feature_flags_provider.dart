import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/dio_client.dart';

/// Whether the server has online checkout switched on (`GET /api/config/features`).
///
/// Defaults to `false` on any failure: a customer who can't reach the flag must
/// not be shown buy buttons that the server would refuse anyway, whereas hiding
/// them for a moment costs nothing. Hand-written rather than `@riverpod` so it
/// needs no generated part file.
final onlinePaymentsEnabledProvider = FutureProvider.autoDispose<bool>((
  ref,
) async {
  try {
    final response = await ref.watch(dioProvider).get('/config/features');
    final data = response.data;
    return data is Map && data['onlinePaymentsEnabled'] == true;
  } catch (_) {
    return false;
  }
});
