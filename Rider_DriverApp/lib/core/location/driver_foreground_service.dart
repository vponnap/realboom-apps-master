import 'dart:io';

import 'package:flutter_foreground_task/flutter_foreground_task.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'background_session.dart';
import 'location_task_handler.dart';

final driverForegroundServiceProvider =
    Provider<DriverForegroundService>((ref) => DriverForegroundService());

/// Thin wrapper around `flutter_foreground_task`: keeps sending driver
/// location updates (via [DriverLocationTaskHandler]) while the driver is
/// online, even after the app is backgrounded.
class DriverForegroundService {
  static const _serviceId = 4001;
  bool _initialized = false;

  void _ensureInitialized() {
    if (_initialized) return;
    _initialized = true;
    FlutterForegroundTask.initCommunicationPort();
    FlutterForegroundTask.init(
      androidNotificationOptions: AndroidNotificationOptions(
        channelId: 'driver_location_tracking',
        channelName: 'Driver Location Tracking',
        channelDescription:
            'Keeps sending your location to riders while you are online.',
        channelImportance: NotificationChannelImportance.LOW,
        onlyAlertOnce: true,
      ),
      iosNotificationOptions: const IOSNotificationOptions(
        showNotification: false,
        playSound: false,
      ),
      foregroundTaskOptions: ForegroundTaskOptions(
        eventAction: ForegroundTaskEventAction.repeat(5000),
        autoRunOnBoot: false,
        allowWakeLock: true,
        allowWifiLock: true,
      ),
    );
  }

  Future<bool> isIgnoringBatteryOptimizations() {
    if (!Platform.isAndroid) return Future.value(true);
    return FlutterForegroundTask.isIgnoringBatteryOptimizations;
  }

  Future<void> requestIgnoreBatteryOptimizations() {
    if (!Platform.isAndroid) return Future.value();
    return FlutterForegroundTask.requestIgnoreBatteryOptimization();
  }

  Future<void> start() async {
    if (!Platform.isAndroid) return;
    _ensureInitialized();

    final notificationPermission =
        await FlutterForegroundTask.checkNotificationPermission();
    if (notificationPermission != NotificationPermission.granted) {
      await FlutterForegroundTask.requestNotificationPermission();
    }

    if (await FlutterForegroundTask.isRunningService) {
      await FlutterForegroundTask.restartService();
      return;
    }
    await FlutterForegroundTask.startService(
      serviceId: _serviceId,
      notificationTitle: BackgroundSessionStrings.onlineTitle,
      notificationText: BackgroundSessionStrings.onlineText,
      callback: startLocationTaskCallback,
    );
  }

  Future<void> stop() async {
    if (!Platform.isAndroid) return;
    if (await FlutterForegroundTask.isRunningService) {
      await FlutterForegroundTask.stopService();
    }
  }
}
