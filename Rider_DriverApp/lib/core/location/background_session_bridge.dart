import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter_foreground_task/flutter_foreground_task.dart';

import '../network/token_refresh_service.dart';
import 'background_session.dart';

/// Main-isolate side of [BackgroundSessionMessages]: refreshes the session when the background location task reports
/// a 401, through the app's shared single-flight [TokenRefreshService], and tells the task the outcome.
class BackgroundSessionBridge {
  BackgroundSessionBridge._();

  static void Function(Object data)? _callback;

  /// Starts listening to the background task (Android only; idempotent).
  static void attach(TokenRefreshService service) {
    if (kIsWeb || defaultTargetPlatform != TargetPlatform.android || _callback != null) return;
    try {
      FlutterForegroundTask.initCommunicationPort();
      void callback(Object data) => unawaited(handle(service, data, FlutterForegroundTask.sendDataToTask));
      _callback = callback;
      FlutterForegroundTask.addTaskDataCallback(callback);
    } catch (error) {
      debugPrint('[BackgroundSession] could not listen to the location task: $error');
    }
  }

  /// Handles one message from the task; [send] answers it. Anything other than a refresh request is ignored.
  static Future<void> handle(
    TokenRefreshService service,
    Object? data,
    void Function(Object message) send,
  ) async {
    if (!BackgroundSessionMessages.isRefreshNeeded(data)) return;
    try {
      final fresh = await service.refreshAccessToken(failedToken: BackgroundSessionMessages.failedTokenOf(data));
      if (fresh == null) {
        await service.endSession();
        send(BackgroundSessionMessages.handled(ok: false));
      } else {
        send(BackgroundSessionMessages.handled(ok: true));
      }
    } catch (error) {
      // UAM unreachable: the session stays; the task asks again on a later 401.
      debugPrint('[BackgroundSession] refresh for the location task unavailable: $error');
      send(BackgroundSessionMessages.handled(ok: true));
    }
  }
}
