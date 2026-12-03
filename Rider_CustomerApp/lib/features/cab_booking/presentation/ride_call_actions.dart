import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/network/api_error.dart';
import '../../../core/network/dio_client.dart';
import '../../../core/network/token_refresh_service.dart';
import '../../../core/storage/secure_storage.dart';
import '../../call/call_service.dart';
import '../../call/incoming_call_overlay.dart';
import '../cab_booking_constants.dart';

/// HTTP statuses with which the ride service refuses a call for the ride's
/// stage or the caller (not a transient failure).
const Set<int> _callRefusedStatuses = {403, 409, 422};

/// Starts an in-app voice call with the driver of [rideId]: tells the ride
/// service (call/initiate, caller from the token), opens the WebRTC call and
/// pushes the call screen. Every failure is shown in a snackbar instead of
/// silently doing nothing. Returns whether the call screen was opened.
Future<bool> startRideCall(BuildContext context, WidgetRef ref, String rideId) async {
  // A second tap while the first call is being set up would open a second call screen.
  if (_rideCallStarting) return false;
  _rideCallStarting = true;
  try {
    return await _startRideCall(context, ref, rideId);
  } finally {
    _rideCallStarting = false;
  }
}

bool _rideCallStarting = false;

Future<bool> _startRideCall(BuildContext context, WidgetRef ref, String rideId) async {
  if (rideId.isEmpty) return false;
  final messenger = ScaffoldMessenger.maybeOf(context);
  void show(String message) => messenger?.showSnackBar(SnackBar(content: Text(message)));

  try {
    await ref.read(rideServiceDioProvider).post(RideServiceEndpoints.callInitiate(rideId));
  } catch (error) {
    final status = ApiError.status(error);
    show(status != null && _callRefusedStatuses.contains(status)
        ? RideChatStrings.callNotAllowed
        : RideChatStrings.callFailed);
    return false;
  }
  final storage = ref.read(secureStorageProvider);
  final tokenRefresher = ref.read(tokenRefreshServiceProvider);
  final userId = await storage.getUserId();
  final token = await tokenRefresher.getValidAccessToken();
  if (userId == null || token == null) {
    show(RideChatStrings.sessionExpired);
    return false;
  }
  try {
    await CallService.instance.startCall(rideId: rideId, userId: userId, token: token);
  } catch (_) {
    // Mic unavailable or WebRTC setup failed: don't push a broken call screen.
    show(RideChatStrings.micUnavailable);
    return false;
  }
  if (!context.mounted) return false;
  Navigator.of(context, rootNavigator: true).push(
    MaterialPageRoute(
      builder: (_) => CallScreenWrapper(rideId: rideId),
      fullscreenDialog: true,
    ),
  );
  return true;
}
