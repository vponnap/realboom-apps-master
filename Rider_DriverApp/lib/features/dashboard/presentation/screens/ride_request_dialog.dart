import 'dart:async';
import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:latlong2/latlong.dart';

import '../../../../core/map/app_map.dart';
import '../../../../core/map/map_models.dart';
import '../../../../core/models/money.dart';
import '../../../../core/socket/driver_socket_service.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../trips/domain/ride_request.dart';
import '../../../trips/presentation/trip_action_flow.dart';
import '../../data/dashboard_repository.dart';
import '../../domain/ride_offer_window.dart';
import '../../domain/ride_request_events.dart';
import '../ride_offer_providers.dart';
import '../ride_offer_strings.dart';

/// Opens an offer sheet for every ride in [next] that was not in [previous] and returns those rides. Called by the
/// driver shell whenever [DriverSocketState.requests] changes; [context] is the shell's, so the sheets sit on the root
/// navigator above the shell, and each sheet removes only itself when it closes.
List<RideRequest> presentNewRideOffers(
    BuildContext context, List<RideRequest>? previous, List<RideRequest> next) {
  final previousIds = previous?.map((r) => r.rideId).toSet() ?? const <String>{};
  final newRides = next.where((r) => !previousIds.contains(r.rideId)).toList();
  for (final ride in newRides) {
    showModalBottomSheet<void>(
      context: context,
      isDismissible: false,
      enableDrag: false,
      isScrollControlled: true,
      backgroundColor: Colors.transparent,
      builder: (_) => RideRequestDialog(ride: ride),
    );
  }
  return newRides;
}

class RideRequestDialog extends ConsumerStatefulWidget {
  const RideRequestDialog({super.key, required this.ride});

  final RideRequest ride;

  @override
  ConsumerState<RideRequestDialog> createState() => _RideRequestDialogState();
}

/// The offer sheet of one ride. It counts down to the offer's closing instant (the server's `expiresAt`, default 20 s)
/// and closes itself on timeout, decline, accept, or when the offer leaves [DriverSocketState.requests] (taken by another
/// driver, cancelled, expired on the server).
///
/// Closing always removes this sheet's own route, exactly once: an earlier version popped twice on timeout and decline
/// (once from the requests listener when the offer was removed, once more right after), and the second pop removed the
/// driver shell from the root navigator, leaving an empty navigator: the black screen.
class _RideRequestDialogState extends ConsumerState<RideRequestDialog> {
  late final DateTime _closesAt;
  late final int _totalSeconds;
  late int _secondsLeft;
  Timer? _timer;
  bool _isAccepting = false;
  bool _closed = false;

  @override
  void initState() {
    super.initState();
    _totalSeconds = RideOfferWindow.ttlSecondsOf(widget.ride);
    _closesAt = widget.ride.offerExpiresAt ?? RideOfferWindow.closesAt(widget.ride, DateTime.now());
    _secondsLeft = RideOfferWindow.secondsLeft(_closesAt, DateTime.now()).clamp(0, _totalSeconds);
    HapticFeedback.heavyImpact();
    if (_secondsLeft <= 0) {
      // Already closed (a late push or poll): never show it, hand it back at once.
      WidgetsBinding.instance.addPostFrameCallback((_) => _expireRide());
      return;
    }
    _startTimer();
  }

  void _startTimer() {
    _timer?.cancel();
    _timer = Timer.periodic(const Duration(seconds: 1), (_) => _tick());
  }

  /// One second passed; the wall clock also counts, so time the app spent suspended is not given back.
  void _tick() {
    if (!mounted || _closed) return;
    final byClock = RideOfferWindow.secondsLeft(_closesAt, DateTime.now());
    final next = math.min(_secondsLeft - 1, byClock);
    if (next <= 0) {
      _expireRide();
    } else {
      setState(() => _secondsLeft = next);
    }
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  /// Removes this sheet's route (and only it), once. Safe to call from any path, in any order.
  void _close() {
    if (_closed) return;
    _closed = true;
    _timer?.cancel();
    if (!mounted) return;
    final route = ModalRoute.of(context);
    if (route == null || !route.isActive) return;
    final navigator = Navigator.of(context);
    if (route.isCurrent) {
      navigator.pop();
    } else {
      // Another sheet (a second offer) is on top: take this one out from under it without touching the others.
      navigator.removeRoute(route);
    }
  }

  void _expireRide() {
    if (_closed || !mounted) return;
    _close();
    _recordRequestEvent(RideRequestEvents.missed, RideOfferStrings.timerExpiredReason);
    ref.read(driverSocketProvider.notifier).removeRequest(widget.ride.rideId);
  }

  void _decline() {
    if (_closed) return;
    HapticFeedback.mediumImpact();
    _close();
    _recordRequestEvent(RideRequestEvents.declined, RideOfferStrings.declinedFromPopupReason);
    ref.read(driverSocketProvider.notifier).removeRequest(widget.ride.rideId);
  }

  void _recordRequestEvent(String eventType, String reason) {
    final driverId = ref.read(offerDriverIdProvider);
    if (driverId == null) return;
    unawaited(ref
        .read(dashboardRepositoryProvider)
        .recordRideRequestEvent(
          driverId: driverId,
          rideId: widget.ride.rideId,
          eventType: eventType,
          reason: reason,
        )
        .catchError((_) {}));
  }

  Future<void> _accept() async {
    if (_isAccepting || _closed) return;
    _timer?.cancel();
    HapticFeedback.heavyImpact();
    setState(() => _isAccepting = true);

    final driverId = ref.read(offerDriverIdProvider);
    if (driverId == null) {
      setState(() => _isAccepting = false);
      return;
    }

    try {
      final response = await ref
          .read(dashboardRepositoryProvider)
          .acceptRide(widget.ride, driverId);

      // Best-effort progress signal for the customer's UI — never blocks the driver's flow.
      unawaited(ref
          .read(tripActionFlowProvider)
          .markEnRoute(rideId: widget.ride.rideId, driverId: driverId)
          .catchError((_) {}));

      if (!mounted) return;

      // copyWith keeps every field of the offer (paymentMethod included) and adds the OTP.
      final accepted = widget.ride.copyWith(otp: response['otp']?.toString());

      final router = GoRouter.of(context);
      _close();
      // Other open offers close through their own listeners (each removes only its own sheet).
      ref.read(driverSocketProvider.notifier).clearAllRequests();
      WidgetsBinding.instance.addPostFrameCallback((_) {
        router.go('/trip-details', extra: accepted);
      });
    } catch (_) {
      if (!mounted || _closed) return;
      setState(() => _isAccepting = false);
      if (RideOfferWindow.secondsLeft(_closesAt, DateTime.now()) <= 0) {
        _expireRide();
        return;
      }
      _startTimer();
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text(RideOfferStrings.acceptFailed)),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(driverSocketProvider.select((s) => s.requests), (_, next) {
      // Taken by another driver, cancelled, expired on the server, or answered elsewhere (requests list).
      if (!_isAccepting && !next.any((r) => r.rideId == widget.ride.rideId)) {
        _close();
      }
    });

    final ride = widget.ride;
    final progress = _secondsLeft / _totalSeconds;
    final isUrgent = _secondsLeft <= 10;
    final palette = context.palette;
    final bottomInset = MediaQuery.of(context).padding.bottom;

    return Container(
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: const BorderRadius.vertical(top: Radius.circular(24)),
        boxShadow: [
          BoxShadow(
            color: AppColors.black.withValues(alpha: 0.18),
            blurRadius: 24,
            offset: const Offset(0, -6),
          ),
        ],
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          // Drag handle
          Container(
            width: 40,
            height: 4,
            margin: const EdgeInsets.symmetric(vertical: 12),
            decoration: BoxDecoration(
              color: palette.border,
              borderRadius: BorderRadius.circular(2),
            ),
          ),

          // Header: icon + title + countdown ring
          Padding(
            padding: const EdgeInsets.fromLTRB(20, 0, 20, 14),
            child: Row(
              children: [
                Container(
                  width: 42,
                  height: 42,
                  decoration: BoxDecoration(
                    color: palette.primary.withValues(alpha: 0.12),
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: Icon(
                    Icons.directions_car_filled_rounded,
                    color: palette.primary,
                    size: 22,
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        'New Ride Request',
                        style: TextStyle(
                          fontSize: 17,
                          fontWeight: FontWeight.w900,
                          color: palette.textPrimary,
                        ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        ride.vehicleType ?? 'Cab',
                        style: TextStyle(
                          fontSize: 12,
                          fontWeight: FontWeight.w600,
                          color: palette.textSecondary,
                        ),
                      ),
                    ],
                  ),
                ),
                // Countdown ring
                SizedBox(
                  width: 54,
                  height: 54,
                  child: Stack(
                    alignment: Alignment.center,
                    children: [
                      CircularProgressIndicator(
                        value: progress,
                        strokeWidth: 4,
                        color: isUrgent ? palette.error : palette.primary,
                        backgroundColor: isUrgent
                            ? palette.error.withValues(alpha: 0.15)
                            : palette.border,
                      ),
                      Text(
                        '$_secondsLeft',
                        style: TextStyle(
                          fontWeight: FontWeight.w900,
                          fontSize: 16,
                          color: isUrgent ? palette.error : palette.textPrimary,
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),

          // Fare + metrics band
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
            child: Container(
              padding: const EdgeInsets.fromLTRB(18, 16, 18, 16),
              decoration: BoxDecoration(
                color: palette.primarySoft,
                borderRadius: BorderRadius.circular(18),
              ),
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          Money.formatOrZero(ride.amount, decimalDigits: 0),
                          style: TextStyle(
                            fontSize: 40,
                            fontWeight: FontWeight.w900,
                            color: palette.primaryDark,
                            height: 1,
                          ),
                        ),
                        if (ride.tipAmount?.isPositive ?? false) ...[
                          const SizedBox(height: 6),
                          Row(
                            children: [
                              Icon(
                                Icons.add_circle_outline_rounded,
                                size: 14,
                                color: palette.success,
                              ),
                              const SizedBox(width: 4),
                              Text(
                                '${ride.tipAmount!.format(decimalDigits: 0)} tip included',
                                style: TextStyle(
                                  color: palette.success,
                                  fontWeight: FontWeight.w700,
                                  fontSize: 13,
                                ),
                              ),
                            ],
                          ),
                        ] else ...[
                          const SizedBox(height: 4),
                          Text(
                            'Estimated fare',
                            style: TextStyle(
                              fontSize: 12,
                              color: palette.primaryDark.withValues(alpha: 0.65),
                              fontWeight: FontWeight.w500,
                            ),
                          ),
                        ],
                      ],
                    ),
                  ),
                  Column(
                    crossAxisAlignment: CrossAxisAlignment.end,
                    children: [
                      _MetricBadge(
                        icon: Icons.route_rounded,
                        label: '${(ride.distanceKm ?? 0).toStringAsFixed(1)} km',
                        palette: palette,
                      ),
                      if (ride.paymentMethod != null) ...[
                        const SizedBox(height: 6),
                        _MetricBadge(
                          icon: ride.isCash
                              ? Icons.payments_rounded
                              : Icons.credit_card_rounded,
                          label: ride.paymentMethod!,
                          palette: palette,
                        ),
                      ],
                    ],
                  ),
                ],
              ),
            ),
          ),

          // Route card: pickup → dotted line → drop
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
            child: Container(
              padding: const EdgeInsets.fromLTRB(14, 14, 14, 14),
              decoration: BoxDecoration(
                color: palette.background,
                borderRadius: BorderRadius.circular(16),
                border: Border.all(color: palette.border),
              ),
              child: Column(
                children: [
                  if (ride.pickupLat != null &&
                      ride.pickupLng != null &&
                      ride.dropLat != null &&
                      ride.dropLng != null) ...[
                    _RouteMiniMap(
                      pickup: LatLng(ride.pickupLat!, ride.pickupLng!),
                      drop: LatLng(ride.dropLat!, ride.dropLng!),
                    ),
                    const SizedBox(height: 12),
                  ],
                  // Pickup row
                  Row(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Icon(Icons.radio_button_checked,
                          color: palette.success, size: 18),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              'Pickup',
                              style: TextStyle(
                                fontSize: 10,
                                fontWeight: FontWeight.w700,
                                color: palette.success,
                                letterSpacing: 0.4,
                              ),
                            ),
                            const SizedBox(height: 2),
                            Text(
                              ride.pickup ?? 'Pickup location',
                              style: TextStyle(
                                fontSize: 13,
                                fontWeight: FontWeight.w700,
                                color: palette.textPrimary,
                                height: 1.3,
                              ),
                              maxLines: 2,
                              overflow: TextOverflow.ellipsis,
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                  // Dotted connector (fixed, no LayoutBuilder/IntrinsicHeight)
                  Padding(
                    padding: const EdgeInsets.only(left: 8),
                    child: Column(
                      children: List.generate(
                        4,
                        (_) => Container(
                          width: 2,
                          height: 5,
                          margin: const EdgeInsets.symmetric(vertical: 2),
                          decoration: BoxDecoration(
                            color: palette.border,
                            borderRadius: BorderRadius.circular(1),
                          ),
                        ),
                      ),
                    ),
                  ),
                  // Drop row
                  Row(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Icon(Icons.location_on_rounded,
                          color: palette.error, size: 18),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              'Drop',
                              style: TextStyle(
                                fontSize: 10,
                                fontWeight: FontWeight.w700,
                                color: palette.error,
                                letterSpacing: 0.4,
                              ),
                            ),
                            const SizedBox(height: 2),
                            Text(
                              ride.drop ?? 'Drop location',
                              style: TextStyle(
                                fontSize: 13,
                                fontWeight: FontWeight.w700,
                                color: palette.textPrimary,
                                height: 1.3,
                              ),
                              maxLines: 2,
                              overflow: TextOverflow.ellipsis,
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ],
              ),
            ),
          ),

          // Accept + Decline
          Padding(
            padding: EdgeInsets.fromLTRB(16, 0, 16, 16 + bottomInset),
            child: Column(
              children: [
                SizedBox(
                  width: double.infinity,
                  height: 58,
                  child: FilledButton.icon(
                    onPressed: _isAccepting ? null : _accept,
                    style: FilledButton.styleFrom(
                      backgroundColor: AppColors.statusGreen,
                      foregroundColor: Colors.white,
                      disabledBackgroundColor:
                          AppColors.statusGreen.withValues(alpha: 0.60),
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(16),
                      ),
                      elevation: 0,
                    ),
                    icon: _isAccepting
                        ? const SizedBox(
                            width: 20,
                            height: 20,
                            child: CircularProgressIndicator(
                              strokeWidth: 2.5,
                              color: Colors.white,
                            ),
                          )
                        : const Icon(Icons.check_circle_rounded, size: 22),
                    label: Text(
                      _isAccepting ? 'Accepting...' : 'Accept Ride',
                      style: const TextStyle(
                        fontSize: 16,
                        fontWeight: FontWeight.w900,
                        letterSpacing: 0.2,
                      ),
                    ),
                  ),
                ),
                const SizedBox(height: 8),
                SizedBox(
                  width: double.infinity,
                  height: 44,
                  child: TextButton(
                    onPressed: _isAccepting ? null : _decline,
                    style: TextButton.styleFrom(
                      foregroundColor: palette.textSecondary,
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(12),
                      ),
                    ),
                    child: Text(
                      'Decline this ride',
                      style: TextStyle(
                        fontSize: 14,
                        fontWeight: FontWeight.w600,
                        color: palette.textSecondary,
                      ),
                    ),
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

/// A small, static (non-interactive) map preview of the pickup→drop route —
/// gives the driver a spatial sense of the trip at a glance instead of just
/// two address strings, matching the route-preview card Uber/Ola show on
/// their own ride-request popups.
class _RouteMiniMap extends StatelessWidget {
  const _RouteMiniMap({required this.pickup, required this.drop});

  final LatLng pickup;
  final LatLng drop;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return ClipRRect(
      borderRadius: BorderRadius.circular(12),
      child: SizedBox(
        height: 110,
        child: IgnorePointer(
          child: AppMap(
            interaction: AppMapInteraction.none,
            fitPoints: [pickup, drop],
            fitPadding: 28,
            polylines: [
              AppMapPolyline(points: [pickup, drop], color: palette.primary, width: 3),
            ],
            markers: [
              AppMapMarker(
                id: 'pickup',
                point: pickup,
                color: palette.success,
                size: 26,
                child: Icon(Icons.radio_button_checked, color: palette.success, size: 20),
              ),
              AppMapMarker(
                id: 'drop',
                point: drop,
                color: palette.error,
                size: 26,
                child: Icon(Icons.location_on_rounded, color: palette.error, size: 26),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _MetricBadge extends StatelessWidget {
  const _MetricBadge({
    required this.icon,
    required this.label,
    required this.palette,
  });

  final IconData icon;
  final String label;
  final AppPalette palette;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(10),
        border: Border.all(color: palette.border.withValues(alpha: 0.6)),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icon, size: 13, color: palette.primaryDark),
          const SizedBox(width: 5),
          Text(
            label,
            style: TextStyle(
              fontSize: 12,
              fontWeight: FontWeight.w800,
              color: palette.primaryDark,
            ),
          ),
        ],
      ),
    );
  }
}
