import 'dart:async';

import 'package:dio/dio.dart' show DioException;
import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:geolocator/geolocator.dart';

import '../../../core/constants/app_constants.dart';
import '../../../core/location/driver_foreground_service.dart';
import '../../../core/overlay/ride_status_overlay_service.dart';
import '../../../core/permissions/background_tracking_permissions_provider.dart';
import '../../../core/socket/driver_socket_service.dart';
import '../../auth/providers/auth_provider.dart';
import '../../subscription/domain/subscription_models.dart';
import '../data/dashboard_repository.dart';
import '../domain/dashboard_models.dart';

final dashboardProvider =
    StateNotifierProvider<DashboardNotifier, DashboardState>((ref) {
  return DashboardNotifier(ref);
});

class DashboardNotifier extends StateNotifier<DashboardState> {
  DashboardNotifier(this._ref) : super(const DashboardState());

  final Ref _ref;

  // Location service drops a driver that has not pinged for a few minutes (stale sweep), which also makes the
  // driver ineligible for ride offers. Android keeps pinging from its foreground service; on web nothing does,
  // so a timer pings while the driver is online.
  static const _webHeartbeatInterval = Duration(seconds: 15);
  // Every Nth heartbeat also checks the server-side status (see _reassertOnlineIfDroppedByServer).
  static const _statusCheckEveryTicks = 4;
  Timer? _webHeartbeat;
  int _heartbeatTicks = 0;

  @override
  void dispose() {
    _webHeartbeat?.cancel();
    super.dispose();
  }

  Future<void> load() async {
    final driverId = _ref.read(authStateProvider).driverId;
    if (driverId == null) return;
    state = state.copyWith(isLoading: true, clearError: true);
    try {
      final data =
          await _ref.read(dashboardRepositoryProvider).fetchDashboard(driverId);
      state = state.copyWith(isLoading: false, data: data);
      _syncSocket(data.isOnline, driverId);
      if (data.isOnline) {
        _startWebHeartbeat();
        await _startBackgroundTracking();
      }
    } catch (error) {
      state = state.copyWith(isLoading: false, error: _readableError(error));
    }
  }

  /// A short, plain message for a failed call. A 403 means the signed-in account may not use the driver features (it lacks
  /// the Driver role); a 404 means the account has no driver profile yet.
  String _readableError(Object error) {
    if (error is DioException) {
      switch (error.response?.statusCode) {
        case 401:
          // The interceptor already tried to refresh; a session that really ended has sent the driver to the login
          // screen. Reaching here means the sign-in could not be confirmed right now (often no network yet after resume).
          return 'Could not confirm your sign-in right now. Check your connection and pull down to retry.';
        case 403:
          return 'This account does not have driver access. Ask an administrator to give it the Driver role, or finish driver registration.';
        case 404:
          return 'No driver profile was found for this account. Finish driver registration first.';
      }
    }
    return error.toString();
  }

  Future<void> toggleOnline() async {
    final driverId = _ref.read(authStateProvider).driverId;
    if (driverId == null) {
      // Say so instead of doing nothing: without a driver id the sign-in did not finish loading this driver.
      state = state.copyWith(error: 'Your driver account did not load after sign-in. Sign out and sign in again.');
      return;
    }
    final optimistic = !state.data.isOnline;
    state = state.copyWith(data: state.data.copyWith(isOnline: optimistic), clearSubscriptionRefusal: true);
    try {
      final result = await _ref
          .read(dashboardRepositoryProvider)
          .setOnlineStatus(driverId: driverId, isOnline: optimistic);
      final data = state.data.copyWith(
        isOnline: result.isOnline,
        onlineHours: result.onlineHours,
      );
      state = state.copyWith(data: data);
      _syncSocket(result.isOnline, driverId);
      // The online status is already saved. Location and background tracking are best-effort follow-ups
      // that can wait forever (no GPS fix, a permission prompt, a plugin that does nothing on web), so
      // they run in the background and never hold up the caller or the Go Online screen.
      unawaited(_applyTrackingState(result.isOnline));
    } catch (error) {
      // No active subscription (or dues over the limit, or the check could not be made): show the reason with the way
      // out instead of a generic error.
      final refusal = optimistic ? GoOnlineRefusal.fromError(error) : null;
      state = refusal != null
          ? state.copyWith(
              data: state.data.copyWith(isOnline: !optimistic),
              subscriptionRefusal: refusal,
              clearError: true,
            )
          : state.copyWith(
              data: state.data.copyWith(isOnline: !optimistic),
              error: _readableError(error),
            );
    }
  }

  /// Hides the subscription refusal (the driver opened the subscription screen or dismissed it).
  void clearSubscriptionRefusal() {
    state = state.copyWith(clearSubscriptionRefusal: true);
  }

  Future<void> _applyTrackingState(bool online) async {
    const limit = Duration(seconds: 20);
    try {
      if (online) {
        _startWebHeartbeat();
        await updateCurrentLocation().timeout(limit);
        await _startBackgroundTracking().timeout(limit);
      } else {
        _stopWebHeartbeat();
        await _stopBackgroundTracking().timeout(limit);
      }
    } catch (_) {
      // Timed out or unsupported on this platform; the next location ping or retry covers it.
    }
  }

  void _startWebHeartbeat() {
    if (!kIsWeb) return;
    _webHeartbeat?.cancel();
    _heartbeatTicks = 0;
    _webHeartbeat = Timer.periodic(_webHeartbeatInterval, (_) {
      unawaited(_pingLocationQuietly());
      if (++_heartbeatTicks % _statusCheckEveryTicks == 0) {
        unawaited(_reassertOnlineIfDroppedByServer());
        unawaited(_refreshOnlineHours());
      }
    });
  }

  void _stopWebHeartbeat() {
    _webHeartbeat?.cancel();
    _webHeartbeat = null;
  }

  /// One heartbeat ping. Never prompts for permission and never throws: a missed ping is simply retried on the next tick.
  Future<void> _pingLocationQuietly() async {
    final driverId = _ref.read(authStateProvider).driverId;
    if (driverId == null || !state.data.isOnline) return;
    try {
      final permission = await Geolocator.checkPermission();
      if (permission == LocationPermission.denied || permission == LocationPermission.deniedForever) return;
      final position = await Geolocator.getCurrentPosition().timeout(const Duration(seconds: 10));
      await _ref.read(dashboardRepositoryProvider).updateLocation(
            driverId: driverId,
            latitude: position.latitude,
            longitude: position.longitude,
          );
    } catch (_) {
      // No GPS fix or a network blip; the next tick tries again.
    }
  }

  /// Keeps the "online time" tile counting while the driver stays on the dashboard.
  Future<void> _refreshOnlineHours() async {
    final driverId = _ref.read(authStateProvider).driverId;
    if (driverId == null || !state.data.isOnline) return;
    try {
      final hours = await _ref.read(dashboardRepositoryProvider).fetchOnlineHoursToday(driverId);
      state = state.copyWith(data: state.data.copyWith(onlineHours: hours));
    } catch (_) {
      // Next check retries.
    }
  }

  /// The server takes a driver OFFLINE when pings stop for a few minutes (a closed tab, a lost connection). This app
  /// still shows online and keeps pinging, but an OFFLINE driver is never offered rides, so when the server says
  /// OFFLINE while the driver wants to be online, put them back online. Busy, offered and suspended drivers are
  /// left alone, and an error just means the next check tries again.
  Future<void> _reassertOnlineIfDroppedByServer() async {
    final driverId = _ref.read(authStateProvider).driverId;
    if (driverId == null || !state.data.isOnline) return;
    try {
      final repository = _ref.read(dashboardRepositoryProvider);
      final status = await repository.fetchDriverStatus(driverId);
      if (status != DriverStatuses.offline || !state.data.isOnline) return;
      await repository.setOnlineStatus(driverId: driverId, isOnline: true);
    } catch (_) {
      // Next check retries.
    }
  }

  // Best-effort: going online/offline (and the ride-request socket that
  // depends on it) must never fail because the foreground-service/overlay
  // plugins hiccupped — the backend online status is already committed by
  // the time this runs, so swallow failures here rather than letting them
  // bubble into toggleOnline()'s catch and falsely report "failed to go
  // online".
  Future<void> _startBackgroundTracking() async {
    try {
      final granted = await ensureBackgroundTrackingPermissions(_ref);
      if (!granted) return;
      await _ref.read(driverForegroundServiceProvider).start();
      await _ref.read(rideStatusOverlayServiceProvider).show(status: 'Online');
    } catch (_) {
      // Non-fatal — ride requests still arrive via the socket regardless.
    }
  }

  Future<void> _stopBackgroundTracking() async {
    try {
      await _ref.read(driverForegroundServiceProvider).stop();
      await _ref.read(rideStatusOverlayServiceProvider).hide();
    } catch (_) {
      // Non-fatal.
    }
  }

  Future<void> updateCurrentLocation() async {
    final driverId = _ref.read(authStateProvider).driverId;
    if (driverId == null) return;
    final permission = await Geolocator.requestPermission();
    if (permission == LocationPermission.denied ||
        permission == LocationPermission.deniedForever) {
      state = state.copyWith(error: 'Location permission is required.');
      return;
    }
    final position = await Geolocator.getCurrentPosition();
    await _ref.read(dashboardRepositoryProvider).updateLocation(
          driverId: driverId,
          latitude: position.latitude,
          longitude: position.longitude,
        );
  }

  void _syncSocket(bool online, String driverId) {
    final socket = _ref.read(driverSocketProvider.notifier);
    if (online) {
      unawaited(socket.connect(driverId));
    } else {
      socket.disconnect();
    }
  }
}
