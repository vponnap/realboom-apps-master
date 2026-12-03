import 'package:flutter/foundation.dart';
import 'package:flutter_foreground_task/flutter_foreground_task.dart';

import 'active_ride_tracker.dart';

/// Tells the background location task (Android foreground service) when the
/// driver's active ride starts or ends, so it can relay to the ride without
/// asking the server every 5 seconds. Best effort: if the task is not running
/// or the message is lost, the task falls back to asking the server.
class ActiveRideRelay {
  ActiveRideRelay._();

  static void notifyStarted(String rideId) =>
      _send(ActiveRideMessages.started(rideId));

  static void notifyEnded(String? rideId) =>
      _send(ActiveRideMessages.ended(rideId));

  static void _send(Map<String, Object?> message) {
    if (kIsWeb || defaultTargetPlatform != TargetPlatform.android) return;
    try {
      FlutterForegroundTask.sendDataToTask(message);
    } catch (_) {
      // The task falls back to its own lookup; never disturb the ride flow.
    }
  }
}
