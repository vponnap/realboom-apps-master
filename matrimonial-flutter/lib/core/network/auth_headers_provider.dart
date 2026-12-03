import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../storage/secure_storage.dart';
import 'dio_client.dart';

/// Every photo GET is a plain authenticated HTTP request (not routed through
/// dio, since `cached_network_image` needs headers synchronously available
/// for its own http client) — resolve them once here.
/// Watches [sessionTokenRevisionProvider] so a silent token refresh rebuilds
/// these headers — a cached copy of a replaced token would 401 every photo.
final authHeadersProvider = FutureProvider<Map<String, String>>((ref) async {
  ref.watch(sessionTokenRevisionProvider);
  final storage = ref.watch(secureStorageProvider);
  final token = await storage.getToken();
  final locale = await storage.getLocale();
  return {
    if (token != null) 'Authorization': 'Bearer $token',
    'Accept-Language': (locale ?? 'EN').toLowerCase(),
  };
});
