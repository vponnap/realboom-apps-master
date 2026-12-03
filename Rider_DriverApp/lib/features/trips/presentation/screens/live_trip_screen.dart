import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:geolocator/geolocator.dart';
import 'package:go_router/go_router.dart';
import 'package:latlong2/latlong.dart';

import '../../../../core/launch/external_launcher.dart';
import '../../../../core/map/app_map.dart';
import '../../../../core/map/app_map_builder.dart';
import '../../../../core/map/map_models.dart';
import '../../../../core/models/money.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/location/active_ride_relay.dart';
import '../../../../core/socket/driver_socket_service.dart';
import '../../../../core/widgets/app_confirmation_dialog.dart';
import '../../../../core/widgets/common_buttons.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../../dashboard/data/dashboard_repository.dart';
import '../../data/device_location_service.dart';
import '../../data/route_repository.dart';
import '../../domain/location_fix.dart';
import '../../domain/ride_request.dart';
import '../../domain/ride_snapshot.dart';
import '../../domain/trip_navigation.dart';
import '../live_route_controller.dart';
import '../early_drop_controller.dart';
import '../trip_action_flow.dart';
import '../trip_action_strings.dart';
import '../widgets/distance_hint.dart';
import '../widgets/early_drop_waiting_sheet.dart';
import '../widgets/location_reason_picker.dart';

class LiveTripScreen extends ConsumerStatefulWidget {
  const LiveTripScreen({super.key, this.ride});

  final RideRequest? ride;

  @override
  ConsumerState<LiveTripScreen> createState() => _LiveTripScreenState();
}

class _LiveTripScreenState extends ConsumerState<LiveTripScreen> {
  final AppMapController _mapController = AppMapController();
  late final DriverSocketNotifier _socket;
  final Distance _distance = const Distance();
  StreamSubscription<Position>? _positionSub;
  LatLng? _driverPoint;
  LatLng? _lastCenteredPoint;
  String? _error;
  bool _endingRide = false;
  bool _requestingEarlyDrop = false;
  bool _waitingEarlyDrop = false;
  bool _tripEnded = false;
  bool _mapReady = false;
  LocationFix? _latestFix;

  // ── Real routed path + live ETA (replaces the old straight pickup→drop
  // line). Fetched from Rider_LocationService through the gateway
  // (RouteRepository); the backend computes it with OSRM or Google, per its
  // profile, so the app holds no routing-provider details or keys.
  // Refreshed after ~250 m of movement; the drop is the only target after the OTP (B1).
  late final LiveRouteController _route = LiveRouteController(
    fetch: (from, to) => ref.read(routeRepositoryProvider).fetchRoute(from: from, to: to),
    onChanged: () {
      if (mounted) setState(() {});
    },
  );

  LatLng? get _drop {
    final ride = widget.ride;
    return ride?.dropLat != null && ride?.dropLng != null ? LatLng(ride!.dropLat!, ride.dropLng!) : null;
  }

  @override
  void initState() {
    super.initState();
    _socket = ref.read(driverSocketProvider.notifier);
    final rideId = widget.ride?.rideId;
    if (rideId != null && rideId.isNotEmpty) {
      // Early-drop decisions arrive on the ride's lifecycle topic. Subscribing is
      // idempotent, so this is safe when the trip details screen already did it.
      _socket.subscribeToRideLifecycleEvents(rideId);
      unawaited(_resumeEarlyDropIfPending(rideId));
    }
    _startTracking();
  }

  @override
  void dispose() {
    _positionSub?.cancel();
    _route.dispose();
    final rideId = widget.ride?.rideId;
    if (_tripEnded && rideId != null) {
      // ref cannot be used in dispose: the notifier was kept from initState.
      _socket.unsubscribeFromRideLifecycleEvents(rideId);
    }
    super.dispose();
  }

  Future<void> _startTracking() async {
    final location = ref.read(deviceLocationServiceProvider);
    try {
      if (!await location.ensurePermission()) {
        if (mounted) setState(() => _error = 'Location permission is required for live tracking.');
        return;
      }
      if (!mounted) return;
      _positionSub = location.positions().listen(_publishPosition, onError: (_) {});
    } catch (_) {
      if (mounted) setState(() => _error = 'Location permission is required for live tracking.');
    }
  }

  /// A ride reopened while its early-drop request is still open goes straight
  /// back to waiting for the customer.
  Future<void> _resumeEarlyDropIfPending(String rideId) async {
    try {
      final ride = await ref.read(dashboardRepositoryProvider).fetchRide(rideId);
      if (mounted && ride != null && ride.isEarlyDropRequested) await _waitForEarlyDrop(ride);
    } catch (_) {
      // Unknown status: the screen works as a normal live trip.
    }
  }

  void _onMapReady() {
    _mapReady = true;
    final pickup = widget.ride?.pickupLat != null && widget.ride?.pickupLng != null
        ? LatLng(widget.ride!.pickupLat!, widget.ride!.pickupLng!)
        : null;
    final drop = widget.ride?.dropLat != null && widget.ride?.dropLng != null
        ? LatLng(widget.ride!.dropLat!, widget.ride!.dropLng!)
        : null;
    _moveTo(_driverPoint ?? pickup ?? drop ?? const LatLng(20.5937, 78.9629),
        force: true);
  }

  void _moveTo(LatLng point, {bool force = false}) {
    if (!_mapReady) return;
    final previous = _lastCenteredPoint;
    if (!force &&
        previous != null &&
        _distance.as(LengthUnit.Meter, previous, point) < 25) {
      return;
    }
    _lastCenteredPoint = point;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted || !_mapReady) return;
      _mapController.moveTo(point, 15);
    });
  }

  Future<void> _publishPosition(Position position) async {
    if (!mounted) return;
    final driverId = ref.read(authStateProvider).driverId;
    final rideId = widget.ride?.rideId;
    if (driverId == null || rideId == null) return;
    final repository = ref.read(dashboardRepositoryProvider);

    final point = LatLng(position.latitude, position.longitude);
    setState(() {
      _driverPoint = point;
      _latestFix = fixFromPosition(position);
    });
    _moveTo(point);
    unawaited(_route.update(point, _drop));

    await repository.updateLocation(
          driverId: driverId,
          rideId: rideId,
          latitude: position.latitude,
          longitude: position.longitude,
          speedMetersPerSecond: position.speed,
          heading: position.heading,
          accuracyMeters: position.accuracy,
        );
  }

  Future<void> _completeRide() async {
    final driverId = ref.read(authStateProvider).driverId;
    final ride = widget.ride;
    if (driverId == null || ride == null || _endingRide) return;

    setState(() {
      _endingRide = true;
      _error = null;
    });
    final outcome = await ref.read(tripActionFlowProvider).complete(
          context,
          rideId: ride.rideId,
          driverId: driverId,
          drop: _drop,
          latest: _latestFix,
        );
    if (!mounted) return;
    setState(() => _endingRide = false);
    await _handleOutcome(outcome);
  }

  /// "Customer wants to get down here": ask the customer, then wait for the answer.
  Future<void> _requestEarlyDrop() async {
    final ride = widget.ride;
    if (ride == null || _requestingEarlyDrop) return;
    setState(() {
      _requestingEarlyDrop = true;
      _error = null;
    });
    final outcome = await ref.read(tripActionFlowProvider).earlyDrop(
          context,
          rideId: ride.rideId,
          drop: _drop,
          latest: _latestFix,
        );
    if (!mounted) return;
    setState(() => _requestingEarlyDrop = false);
    await _handleOutcome(outcome);
  }

  Future<void> _handleOutcome(TripActionOutcome outcome) async {
    switch (outcome.kind) {
      case TripActionKind.done:
        HapticFeedback.heavyImpact();
        await _finishTrip(outcome.snapshot);
      case TripActionKind.earlyDropRequested:
        await _waitForEarlyDrop(outcome.snapshot);
      case TripActionKind.failed:
        HapticFeedback.vibrate();
        setState(() => _error = outcome.message ?? TripActionStrings.failed);
      case TripActionKind.cancelled:
        break;
    }
  }

  /// Shows the waiting sheet until the customer (or the server's timeout) decides.
  Future<void> _waitForEarlyDrop(RideSnapshot? requested) async {
    final ride = widget.ride;
    if (ride == null || _waitingEarlyDrop) return;
    _waitingEarlyDrop = true;
    final repository = ref.read(dashboardRepositoryProvider);
    final controller = EarlyDropController(
      rideId: ride.rideId,
      fetchRide: () => repository.fetchRide(ride.rideId),
      events: ref.read(driverSocketProvider.notifier).rideEvents,
      expiresAt: requested?.earlyDropExpiresAt,
    );
    try {
      final result = await showEarlyDropWaitingSheet(context, controller);
      if (!mounted) return;
      switch (result.phase) {
        case EarlyDropPhase.accepted:
          HapticFeedback.heavyImpact();
          ActiveRideRelay.notifyEnded(ride.rideId);
          await _finishTrip(result.snapshot);
        case EarlyDropPhase.escalated:
          // The trip is completed at the chargeable fare; ops review it. The summary still runs the payment flow.
          HapticFeedback.heavyImpact();
          ActiveRideRelay.notifyEnded(ride.rideId);
          ScaffoldMessenger.of(context)
              .showSnackBar(const SnackBar(content: Text(TripActionStrings.earlyDropEscalated)));
          await _finishTrip(result.snapshot);
        case EarlyDropPhase.declined:
          HapticFeedback.vibrate();
          setState(() => _error =
              result.byTimeout ? TripActionStrings.earlyDropAutoDeclined : TripActionStrings.earlyDropDeclined);
        case EarlyDropPhase.cancelled:
          _tripEnded = true;
          ActiveRideRelay.notifyEnded(ride.rideId);
          ScaffoldMessenger.of(context)
              .showSnackBar(const SnackBar(content: Text(TripActionStrings.earlyDropCancelled)));
          context.go('/dashboard');
        case EarlyDropPhase.waiting:
          break;
      }
    } finally {
      controller.dispose();
      _waitingEarlyDrop = false;
    }
  }

  /// Completed (normally or by early drop): the summary runs the payment flow
  /// (collect cash for a cash ride). The payment method of the ride answer wins.
  Future<void> _finishTrip(RideSnapshot? snapshot) async {
    final ride = widget.ride;
    if (ride == null) return;
    _tripEnded = true;
    await _positionSub?.cancel();
    if (!mounted) return;
    context.go('/trip-summary', extra: ride.copyWith(
          paymentMethod: snapshot?.paymentMethod,
          waitingCharge: snapshot?.waitingCharge,
        ));
  }

  /// Turn-by-turn navigation from the driver to the drop (the only target after the OTP).
  Future<void> _openDirections(LatLng destination) async {
    final opened = await openNavigation(
      ref.read(externalLauncherProvider),
      origin: _driverPoint,
      destination: destination,
    );
    if (!opened && mounted) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text(TripActionStrings.navigationUnavailable)),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final pickup = widget.ride?.pickupLat != null && widget.ride?.pickupLng != null
        ? LatLng(widget.ride!.pickupLat!, widget.ride!.pickupLng!)
        : null;
    final drop = widget.ride?.dropLat != null && widget.ride?.dropLng != null
        ? LatLng(widget.ride!.dropLat!, widget.ride!.dropLng!)
        : null;
    final center = _driverPoint ?? pickup ?? drop ?? const LatLng(20.5937, 78.9629);
    // Fallback until the routed path arrives: a straight line from the driver to the drop.
    final routeLine = _route.lineTo(_driverPoint, drop);
    final route = _route.route;
    final palette = context.palette;

    return Scaffold(
      backgroundColor: palette.background,
      appBar: AppBar(
        title: const Text('Live Trip'),
        backgroundColor: Colors.transparent,
        flexibleSpace: Container(
          decoration: BoxDecoration(
            gradient: LinearGradient(
              colors: [palette.primaryDark, palette.primary],
              begin: Alignment.topLeft,
              end: Alignment.bottomRight,
            ),
          ),
        ),
        foregroundColor: Colors.white,
        elevation: 0,
        scrolledUnderElevation: 0,
      ),
      body: Column(
        children: [
          Expanded(
            child: Stack(
              children: [
                ref.watch(appMapBuilderProvider)(AppMap(
                  controller: _mapController,
                  initialCenter: center,
                  initialZoom: 14,
                  onMapReady: _onMapReady,
                  polylines: [
                    if (routeLine.length >= 2) AppMapPolyline(points: routeLine, color: palette.primary, width: 4),
                  ],
                  markers: [
                    if (pickup != null)
                      AppMapMarker(
                        id: 'pickup',
                        point: pickup,
                        color: palette.success,
                        child: Icon(Icons.trip_origin, color: palette.success, size: 32),
                      ),
                    if (drop != null)
                      AppMapMarker(
                        id: 'drop',
                        point: drop,
                        color: palette.error,
                        child: Icon(Icons.location_on, color: palette.error, size: 36),
                      ),
                    if (_driverPoint != null)
                      AppMapMarker(
                        id: 'driver',
                        point: _driverPoint!,
                        color: palette.driverBlue,
                        size: 44,
                        child: Icon(Icons.local_taxi, color: palette.driverBlue, size: 36),
                      ),
                  ],
                )),
                Positioned(
                  left: 16,
                  right: 16,
                  top: 16,
                  child: _TripStatusPanel(
                    ride: widget.ride,
                    gpsActive: _driverPoint != null,
                    etaMinutes: route?.durationMinutes,
                    routeKm: route?.distanceKm,
                  ),
                ),
              ],
            ),
          ),
          // Bottom action panel
          Container(
            decoration: BoxDecoration(
              color: palette.card,
              border: Border(top: BorderSide(color: palette.border)),
            ),
            padding: EdgeInsets.fromLTRB(
              16, 14, 16, 14 + MediaQuery.of(context).padding.bottom,
            ),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                if (_error != null) ...[
                  Container(
                    width: double.infinity,
                    margin: const EdgeInsets.only(bottom: 10),
                    padding: const EdgeInsets.symmetric(
                        horizontal: 12, vertical: 10),
                    decoration: BoxDecoration(
                      color: palette.error.withValues(alpha: 0.08),
                      borderRadius: BorderRadius.circular(10),
                      border: Border.all(
                          color: palette.error.withValues(alpha: 0.20)),
                    ),
                    child: Row(
                      children: [
                        Icon(Icons.error_outline_rounded,
                            color: palette.error, size: 16),
                        const SizedBox(width: 8),
                        Expanded(
                          child: Text(
                            _error!,
                            style: TextStyle(
                              color: palette.error,
                              fontSize: 12,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
                DistanceHint(
                  meters: ref.read(tripActionFlowProvider).distanceTo(_latestFix, drop),
                  target: TripTarget.drop,
                ),
                const SizedBox(height: 10),
                // One navigation button: the pickup is behind the driver once the OTP is accepted (B1).
                if (drop != null) ...[
                  SizedBox(
                    width: double.infinity,
                    child: FilledButton.icon(
                      key: const ValueKey('navigate-to-drop'),
                      onPressed: () => _openDirections(drop),
                      style: FilledButton.styleFrom(
                        minimumSize: const Size.fromHeight(46),
                        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
                      ),
                      icon: const Icon(Icons.navigation_rounded, size: 16),
                      label: const Text(TripActionStrings.navigateToDrop),
                    ),
                  ),
                  const SizedBox(height: 10),
                ],
                // SOS only — call and chat are available in the pre-OTP screen (TripDetailsScreen)
                Row(
                  children: [
                    Expanded(
                      child: _DriverSosButton(
                        rideId: widget.ride?.rideId ?? '',
                        driverPoint: _driverPoint,
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                // Early drop: the customer wants to end the trip before the drop.
                SizedBox(
                  width: double.infinity,
                  child: OutlinedButton.icon(
                    key: const ValueKey('early-drop-action'),
                    onPressed: _requestingEarlyDrop || _endingRide ? null : _requestEarlyDrop,
                    style: OutlinedButton.styleFrom(
                      minimumSize: const Size.fromHeight(44),
                      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
                    ),
                    icon: const Icon(Icons.hail_rounded, size: 18),
                    label: Text(_requestingEarlyDrop
                        ? TripActionStrings.earlyDropRequesting
                        : TripActionStrings.earlyDropAction),
                  ),
                ),
                const SizedBox(height: 10),
                // Complete trip button
                CommonPrimaryButton(
                  label: _endingRide ? 'Completing...' : 'Complete Trip',
                  onPressed: _endingRide || _requestingEarlyDrop ? null : _completeRide,
                  isLoading: _endingRide,
                  icon: Icons.flag_rounded,
                  color: palette.success,
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _TripStatusPanel extends StatelessWidget {
  const _TripStatusPanel({
    required this.ride,
    required this.gpsActive,
    this.etaMinutes,
    this.routeKm,
  });

  final RideRequest? ride;
  final bool gpsActive;
  final double? etaMinutes;
  final double? routeKm;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: palette.border),
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: 0.10),
            blurRadius: 16,
            offset: const Offset(0, 8),
          ),
        ],
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Icon(
                gpsActive ? Icons.gps_fixed : Icons.gps_not_fixed,
                color: gpsActive ? palette.success : palette.warning,
              ),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  gpsActive ? 'Live location publishing' : 'Waiting for GPS signal',
                  style: const TextStyle(fontWeight: FontWeight.w900),
                ),
              ),
              Text(
                Money.formatOrZero(ride?.amount, decimalDigits: 0),
                style: Theme.of(context).textTheme.titleSmall,
              ),
            ],
          ),
          if (etaMinutes != null && routeKm != null) ...[
            const SizedBox(height: 10),
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
              decoration: BoxDecoration(
                color: palette.primary.withValues(alpha: 0.10),
                borderRadius: BorderRadius.circular(10),
              ),
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Icon(Icons.navigation_rounded, size: 14, color: palette.primary),
                  const SizedBox(width: 6),
                  Text(
                    '${etaMinutes!.round()} min · ${routeKm!.toStringAsFixed(1)} km to drop',
                    style: TextStyle(color: palette.primary, fontSize: 12, fontWeight: FontWeight.w800),
                  ),
                ],
              ),
            ),
          ],
          const Divider(height: 20),
          Text(
            ride?.pickup ?? 'Pickup unavailable',
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
          ),
          const SizedBox(height: 6),
          Text(
            ride?.drop ?? 'Drop unavailable',
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
          ),
          const SizedBox(height: 8),
          Text('${(ride?.distanceKm ?? 0).toStringAsFixed(1)} km · ${ride?.rideId ?? ''}'),
          if (ride?.tipAmount?.isPositive ?? false) ...[
            const SizedBox(height: 6),
            Text('Tip included: ${ride!.tipAmount!.format(decimalDigits: 0)}'),
          ],
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Driver SOS emergency button
// ─────────────────────────────────────────────────────────────────────────────

class _DriverSosButton extends ConsumerStatefulWidget {
  const _DriverSosButton({required this.rideId, this.driverPoint});

  final String rideId;
  final LatLng? driverPoint;

  @override
  ConsumerState<_DriverSosButton> createState() => _DriverSosButtonState();
}

class _DriverSosButtonState extends ConsumerState<_DriverSosButton> {
  bool _sending = false;

  Future<void> _trigger() async {
    final confirmed = await showAppConfirmationDialog(
      context: context,
      title: 'Send SOS Alert?',
      message: 'This will immediately alert our support team. Use only in a genuine emergency.',
      confirmLabel: 'Send SOS',
      cancelLabel: 'Cancel',
      icon: Icons.sos_rounded,
      confirmIcon: Icons.sos_rounded,
      tone: AppConfirmationTone.danger,
      barrierDismissible: false,
    );
    if (!confirmed || !mounted) return;

    setState(() => _sending = true);
    try {
      final driverId = ref.read(authStateProvider).driverId;
      if (driverId == null || widget.rideId.isEmpty) {
        throw Exception('Ride not active');
      }
      await ref.read(dashboardRepositoryProvider).triggerSos(
        rideId: widget.rideId,
        driverId: driverId,
        lat: widget.driverPoint?.latitude,
        lng: widget.driverPoint?.longitude,
      );
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: const Text('SOS sent. Support will contact you shortly.'),
          backgroundColor: context.palette.error,
        ),
      );
    } catch (_) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Could not send SOS. Please call emergency services directly.'),
        ),
      );
    } finally {
      if (mounted) setState(() => _sending = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final error = context.palette.error;
    return SizedBox(
      width: double.infinity,
      child: OutlinedButton.icon(
        onPressed: _sending ? null : _trigger,
        style: OutlinedButton.styleFrom(
          foregroundColor: error,
          side: BorderSide(color: error),
          minimumSize: const Size.fromHeight(44),
          shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(12)),
        ),
        icon: _sending
            ? SizedBox(
                width: 16,
                height: 16,
                child: CircularProgressIndicator(
                    strokeWidth: 2, color: error),
              )
            : const Icon(Icons.sos_rounded, size: 20),
        label: Text(_sending ? 'Sending SOS...' : 'SOS Emergency',
            style: const TextStyle(fontWeight: FontWeight.w800)),
      ),
    );
  }
}
