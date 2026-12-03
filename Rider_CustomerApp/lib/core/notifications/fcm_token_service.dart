import 'dart:async';

import 'package:device_info_plus/device_info_plus.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:package_info_plus/package_info_plus.dart';

import '../../features/auth/providers/auth_provider.dart';
import '../api/api_endpoints.dart';
import '../network/dio_client.dart';

/// Which app install is registering -- lets NMS tell a customer's phone from a driver's.
const String _kAppId = 'CUSTOMER_APP';

final fcmTokenServiceProvider = Provider<FcmTokenService>((ref) {
  return FcmTokenService(ref);
});

/// Keeps this device's push registration current for the whole app session. Watched once from the
/// root widget. Registers (1) the moment the user becomes authenticated -- whichever login path
/// got them there (phone/email OTP, Google, password) -- and also at start-up for a session that
/// was restored from storage, and (2) again whenever Firebase rotates the device token, which
/// previously went unnoticed and left the old token registered while pushes silently stopped.
final fcmTokenLifecycleProvider = Provider<void>((ref) {
  final service = ref.read(fcmTokenServiceProvider);
  ref.listen(authStateProvider, (previous, next) {
    final wasAuthenticated = previous?.isAuthenticated ?? false;
    if (next.isAuthenticated && !wasAuthenticated) {
      service.registerToken().ignore();
    }
  }, fireImmediately: true);

  try {
    final refreshSubscription = FirebaseMessaging.instance.onTokenRefresh.listen((_) {
      if (ref.read(authStateProvider).isAuthenticated) {
        service.registerToken().ignore();
      }
    });
    ref.onDispose(refreshSubscription.cancel);
  } catch (_) {
    // Firebase unavailable on this platform/build -- nothing to refresh.
  }
});

class FcmTokenService {
  FcmTokenService(this._ref);
  final Ref _ref;

  Future<void> registerToken() async {
    try {
      final token = await FirebaseMessaging.instance.getToken();
      if (token == null) return;
      final details = await _deviceDetails();
      // Rider_NMS derives the owning user (and their user type) from the caller's own JWT rather
      // than from the body -- only device/app details are sent here.
      await _ref
          .read(nmsDioProvider)
          .post(NmsServiceEndpoints.fcmToken(), data: {'token': token, ...details});
    } catch (_) {
      // Non-critical -- the next login/refresh registers again.
    }
  }

  Future<void> unregisterToken() async {
    try {
      final token = await FirebaseMessaging.instance.getToken();
      if (token == null) return;
      await _ref
          .read(nmsDioProvider)
          .delete(NmsServiceEndpoints.fcmToken(), data: {'token': token});
    } catch (_) {}
  }

  /// Real platform + device/app details. Each part is best-effort: if the platform plugins fail, the
  /// registration still goes out with whatever was gathered (at minimum the platform and app id).
  Future<Map<String, String>> _deviceDetails() async {
    final details = <String, String>{
      'platform': kIsWeb ? 'web' : defaultTargetPlatform.name.toLowerCase(),
      'app': _kAppId,
      'locale': PlatformDispatcher.instance.locale.toLanguageTag(),
      'timezone': _timezoneLabel(),
    };
    try {
      final package = await PackageInfo.fromPlatform();
      details['appVersion'] = '${package.version}+${package.buildNumber}';
    } catch (_) {}
    try {
      final info = DeviceInfoPlugin();
      if (kIsWeb) {
        final web = await info.webBrowserInfo;
        details['deviceModel'] = web.browserName.name;
        details['osVersion'] = web.platform ?? 'web';
      } else {
        switch (defaultTargetPlatform) {
          case TargetPlatform.android:
            final android = await info.androidInfo;
            details['deviceModel'] = '${android.manufacturer} ${android.model}'.trim();
            details['osVersion'] = 'Android ${android.version.release}';
          case TargetPlatform.iOS:
            final ios = await info.iosInfo;
            details['deviceModel'] = ios.utsname.machine;
            details['osVersion'] = '${ios.systemName} ${ios.systemVersion}';
          default:
            break;
        }
      }
    } catch (_) {}
    return details;
  }

  /// "IST (+05:30)" -- the device's zone name and UTC offset (no IANA id without another plugin).
  static String _timezoneLabel() {
    final now = DateTime.now();
    final offset = now.timeZoneOffset;
    final sign = offset.isNegative ? '-' : '+';
    final hours = offset.inHours.abs().toString().padLeft(2, '0');
    final minutes = (offset.inMinutes.abs() % 60).toString().padLeft(2, '0');
    return '${now.timeZoneName} ($sign$hours:$minutes)';
  }
}
