import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../core/location/active_ride_relay.dart';
import '../../../core/network/trip_action_outbox.dart';
import '../../../core/socket/driver_socket_service.dart';
import '../../../core/socket/ride_cancellation.dart';
import '../../dashboard/data/dashboard_repository.dart';

/// Wraps every driver trip screen (accepted ride, OTP, live trip): when the customer cancels the ride - learnt from the
/// ride's STOMP frame, an FCM push, or the ride status read back when the app returns to the foreground (a frame sent
/// while the app was asleep is lost) - the trip is closed: the background relay stops, the queued trip actions of that
/// ride are dropped, "Ride cancelled by customer" is shown, and the driver goes back to the home screen.
class RideCancellationGuard extends ConsumerStatefulWidget {
  const RideCancellationGuard({super.key, required this.rideId, required this.child});

  final String? rideId;
  final Widget child;

  @override
  ConsumerState<RideCancellationGuard> createState() => _RideCancellationGuardState();
}

class _RideCancellationGuardState extends ConsumerState<RideCancellationGuard> with WidgetsBindingObserver {
  StreamSubscription<RideCancellation>? _sub;
  bool _handled = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _sub = ref.read(driverSocketProvider.notifier).rideCancellations.listen((cancellation) {
      if (cancellation.rideId == widget.rideId) unawaited(_close(cancellation.reason));
    });
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _sub?.cancel();
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) unawaited(_checkStatus());
  }

  /// Back from the background: the ride may have been cancelled meanwhile.
  Future<void> _checkStatus() async {
    final rideId = widget.rideId;
    if (rideId == null || rideId.isEmpty || _handled) return;
    try {
      final ride = await ref.read(dashboardRepositoryProvider).fetchRide(rideId);
      if (ride != null && ride.status == RideCancellationEvents.cancelledStatus && !SelfCancelledRides.contains(rideId)) {
        await _close(null);
      }
    } catch (_) {
      // Unknown for now: the socket frame or the next resume tells.
    }
  }

  Future<void> _close(String? reason) async {
    final rideId = widget.rideId;
    if (_handled || rideId == null || !mounted) return;
    _handled = true;
    ActiveRideRelay.notifyEnded(rideId);
    final socket = ref.read(driverSocketProvider.notifier);
    socket.unsubscribeFromRideCallEvents(rideId);
    socket.unsubscribeFromRideLifecycleEvents(rideId);
    try {
      await ref.read(tripActionOutboxProvider).removeForRide(rideId);
    } catch (_) {
      // A queued action left behind is refused by the server on replay; nothing else to do.
    }
    if (!mounted) return;
    await showDialog<void>(
      context: context,
      barrierDismissible: false,
      builder: (dialogContext) => AlertDialog(
        key: const ValueKey(RideCancellationStrings.dialogKey),
        icon: const Icon(Icons.cancel_outlined),
        title: const Text(RideCancellationStrings.title),
        content: Text(reason == null || reason.isEmpty
            ? RideCancellationStrings.body
            : RideCancellationStrings.bodyWithReason(reason)),
        actions: [
          FilledButton(
            onPressed: () => Navigator.of(dialogContext).pop(),
            child: const Text(RideCancellationStrings.backHome),
          ),
        ],
      ),
    );
    if (mounted) context.go('/dashboard');
  }

  @override
  Widget build(BuildContext context) => widget.child;
}
