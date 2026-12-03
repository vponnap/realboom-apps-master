import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_foreground_task/flutter_foreground_task.dart';
import 'package:geolocator/geolocator.dart';

import '../config/app_config.dart';
import '../network/token_refresh_service.dart';
import '../storage/secure_storage.dart';
import 'active_ride_tracker.dart';
import 'background_session.dart';

/// Runs in a background isolate spawned by `flutter_foreground_task` — it has
/// no access to the main isolate's Riverpod container, so it reads the driver
/// id/token straight from secure storage and posts location updates with a
/// bare Dio client instead of going through `DashboardRepository`.
///
/// Intentionally duplicates the request shape of
/// `DashboardRepository.updateLocation` (dashboard_repository.dart) — keep the
/// two in sync manually if that endpoint's contract changes.
///
/// The active ride id comes from the app's own ride events (sent by
/// `ActiveRideRelay` and applied in [onReceiveData]); `driver-active` is only
/// called when it is unknown, plus a slow safety re-check while idle (see
/// [ActiveRideTracker]), instead of on every 5-second tick.
@pragma('vm:entry-point')
void startLocationTaskCallback() {
  FlutterForegroundTask.setTaskHandler(DriverLocationTaskHandler());
}

class DriverLocationTaskHandler extends TaskHandler {
  final _storage = SecureStorageService();
  final _locationDio = Dio(BaseOptions(
    baseUrl: AppConfig.locationServiceBaseUrl,
    connectTimeout: AppConfig.connectTimeout,
    receiveTimeout: AppConfig.receiveTimeout,
  ));
  final _rideDio = Dio(BaseOptions(
    baseUrl: AppConfig.rideServiceBaseUrl,
    connectTimeout: AppConfig.connectTimeout,
    receiveTimeout: AppConfig.receiveTimeout,
  ));
  final _activeRide = ActiveRideTracker();
  final _session = BackgroundSessionState();
  bool _showingPaused = false;

  @override
  Future<void> onStart(DateTime timestamp, TaskStarter starter) async {
    await _pushLocation();
  }

  @override
  void onRepeatEvent(DateTime timestamp) {
    _pushLocation();
  }

  @override
  Future<void> onDestroy(DateTime timestamp) async {}

  @override
  void onReceiveData(Object data) {
    if (BackgroundSessionMessages.isRefreshHandled(data)) {
      _session.onMainAnswered(ok: (data as Map)[BackgroundSessionMessages.okKey] != false);
      return;
    }
    _activeRide.handleMessage(data);
  }

  @override
  void onNotificationButtonPressed(String id) {}

  @override
  void onNotificationPressed() {
    FlutterForegroundTask.launchApp();
  }

  @override
  void onNotificationDismissed() {}

  Future<void> _pushLocation() async {
    try {
      final driverId = await _storage.getDriverId();
      final token = await _storage.getToken();
      if (driverId == null || token == null || token.isEmpty) {
        _session.onTokensUnusable();
        await _syncNotification();
        return;
      }

      final permission = await Geolocator.checkPermission();
      if (permission == LocationPermission.denied ||
          permission == LocationPermission.deniedForever) {
        return;
      }

      final position = await Geolocator.getCurrentPosition();
      final auth = Options(headers: {'Authorization': 'Bearer $token'});
      try {
        await _locationDio.post(
          '/v1/location/drivers/$driverId/ping',
          data: {
            'latitude': position.latitude,
            'longitude': position.longitude,
            'speedKmh': position.speed * 3.6,
            'heading': position.heading,
            'accuracyMeters': position.accuracy,
          },
          options: auth,
        );
        _session.onAuthorized();
        await _syncNotification();
      } on DioException catch (e) {
        if (e.response?.statusCode == 401) {
          await _handleUnauthorized(token);
          return;
        }
        // Availability remains best-effort; the next foreground-task tick retries.
        debugPrint('[LocationTask] ping failed: ${e.type} ${e.response?.statusCode ?? ''}');
      }

      try {
        var rideId = _activeRide.rideId;
        if (rideId == null) {
          if (!_activeRide.needsLookup) return;
          final response = await _rideDio.get(
            '/v1/ride/rides/driver-active',
            options: auth,
          );
          final body = response.data;
          final object = body is Map ? body['object'] : null;
          _activeRide.lookupAnswered(object is Map ? object['id']?.toString() : null);
          rideId = _activeRide.rideId;
          if (rideId == null) return;
        }
        await _rideDio.post(
          '/v1/ride/rides/$rideId/location',
          data: {
            'lat': position.latitude,
            'lng': position.longitude,
            'speedKmh': position.speed * 3.6,
            'headingDegrees': position.heading,
          },
          options: auth,
        );
      } on DioException catch (e) {
        // 400/403/404: the held ride is no longer active or no longer this
        // driver's, so forget it and look it up again on the next tick. Other
        // failures (network, 5xx) keep it and simply retry next tick.
        final status = e.response?.statusCode;
        if (status == 401) {
          await _handleUnauthorized(token);
        } else if (status == 400 || status == 403 || status == 404) {
          _activeRide.relayRejected();
        } else {
          debugPrint('[LocationTask] ride relay failed: ${e.type} ${status ?? ''}');
        }
      }
    } catch (error) {
      // The next tick retries (Redis TTL is 10 min); logged so a persistent failure is visible.
      debugPrint('[LocationTask] tick failed: $error');
    }
  }

  /// A 401 in the background: ask the main isolate to refresh (it owns the single-flight refresh); refresh here only
  /// when the main isolate does not answer (app killed). The next tick re-reads storage either way.
  Future<void> _handleUnauthorized(String failedToken) async {
    final action = _session.onUnauthorized();
    debugPrint('[LocationTask] 401 with the stored access token -> ${action.name}');
    switch (action) {
      case UnauthorizedAction.askMain:
        FlutterForegroundTask.sendDataToMain(BackgroundSessionMessages.needed(failedToken));
      case UnauthorizedAction.wait:
        break;
      case UnauthorizedAction.refreshSelf:
        // TokenRefreshService re-reads the stored tokens right before (and after) the call, so a rotation done by
        // the main isolate meanwhile is adopted instead of being overwritten.
        final refresher = TokenRefreshService(_storage);
        try {
          final fresh = await refresher.refreshAccessToken(failedToken: failedToken);
          if (fresh == null) {
            _session.onTokensUnusable();
            await refresher.endSession();
          }
        } on TokenRefreshUnavailable catch (error) {
          debugPrint('[LocationTask] refresh unavailable, retrying next tick: $error');
        } finally {
          refresher.dispose();
        }
    }
    await _syncNotification();
  }

  /// Shows "Location sharing paused - open the app" while the tokens are unusable, the normal text otherwise.
  Future<void> _syncNotification() async {
    if (_session.paused == _showingPaused) return;
    _showingPaused = _session.paused;
    try {
      await FlutterForegroundTask.updateService(
        notificationTitle:
            _showingPaused ? BackgroundSessionStrings.pausedTitle : BackgroundSessionStrings.onlineTitle,
        notificationText: _showingPaused ? BackgroundSessionStrings.pausedText : BackgroundSessionStrings.onlineText,
      );
    } catch (error) {
      debugPrint('[LocationTask] could not update the notification: $error');
    }
  }
}
