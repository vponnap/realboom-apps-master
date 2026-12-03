import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'device_token_repository.dart';

final fcmTokenServiceProvider = Provider<FcmTokenService>((ref) {
  return FcmTokenService(ref);
});

/// Every call here silently no-ops if Firebase failed to initialize (e.g. an
/// unconfigured platform like iOS, or a network hiccup — see
/// PasupuKunkumaApp's Firebase.initializeApp try/catch in main.dart), so the
/// rest of the app never needs to know whether push is actually live.
class FcmTokenService {
  FcmTokenService(this._ref);

  final Ref _ref;

  String? get _platform {
    if (defaultTargetPlatform == TargetPlatform.android) return 'ANDROID';
    if (defaultTargetPlatform == TargetPlatform.iOS) return 'IOS';
    return null;
  }

  Future<void> registerToken() async {
    final platform = _platform;
    if (platform == null) return;
    try {
      final token = await FirebaseMessaging.instance.getToken();
      if (token == null) return;
      await _ref
          .read(deviceTokenRepositoryProvider)
          .register(platform: platform, token: token);
    } catch (_) {
      // Firebase not configured yet, or the API call failed — non-fatal.
    }
  }

  Future<void> unregisterToken() async {
    final platform = _platform;
    if (platform == null) return;
    try {
      final token = await FirebaseMessaging.instance.getToken();
      if (token == null) return;
      await _ref.read(deviceTokenRepositoryProvider).unregister(token);
    } catch (_) {}
  }
}
