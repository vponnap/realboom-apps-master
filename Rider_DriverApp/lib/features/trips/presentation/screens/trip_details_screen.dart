import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'package:flutter/services.dart';
import 'package:geolocator/geolocator.dart';
import 'package:latlong2/latlong.dart';

import '../../../../core/api/api_endpoints.dart';
import '../../../../core/constants/app_constants.dart';
import '../../../../core/launch/external_launcher.dart';
import '../../../../core/map/app_map.dart';
import '../../../../core/map/app_map_builder.dart';
import '../../../../core/map/map_constants.dart';
import '../../../../core/map/map_models.dart';
import '../../../../core/network/token_refresh_service.dart';
import '../../../../core/network/dio_client.dart';
import '../../../../core/storage/secure_storage.dart';
import '../../../../core/models/money.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_card.dart';
import '../../../../core/widgets/app_confirmation_dialog.dart';
import '../../../../core/widgets/app_scroll_view.dart';
import '../../../../core/widgets/common_buttons.dart';
import '../../../../core/socket/driver_socket_service.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../../call/call_service.dart';
import '../../../call/incoming_call_overlay.dart';
import '../../../dashboard/data/dashboard_repository.dart';
import '../../data/device_location_service.dart';
import '../../data/route_repository.dart';
import '../../domain/location_fix.dart';
import '../../domain/ride_request.dart';
import '../../domain/trip_navigation.dart';
import '../live_route_controller.dart';
import '../trip_action_flow.dart';
import '../trip_action_strings.dart';
import '../widgets/distance_hint.dart';
import '../widgets/location_reason_picker.dart';
import '../widgets/waiting_at_pickup_card.dart';

class TripDetailsScreen extends ConsumerStatefulWidget {
  const TripDetailsScreen({super.key, this.ride});

  final RideRequest? ride;

  @override
  ConsumerState<TripDetailsScreen> createState() => _TripDetailsScreenState();
}

class _TripDetailsScreenState extends ConsumerState<TripDetailsScreen> {
  bool _cancelling = false;
  bool _arriving = false;
  bool _arrived = false;
  bool _calling = false;
  LocationFix? _latestFix;
  StreamSubscription<Position>? _positionSub;
  late final DriverSocketNotifier _socket;
  final AppMapController _mapController = AppMapController();
  bool _mapReady = false;
  bool _centeredOnDriver = false;

  /// The ride status this screen knows (refined from GET /rides/{id}); decides the navigation target.
  String _status = RideStatuses.driverAccepted;

  /// Driver -> pickup route, refreshed as the driver moves (B1).
  late final LiveRouteController _route = LiveRouteController(
    fetch: (from, to) => ref.read(routeRepositoryProvider).fetchRoute(from: from, to: to),
    onChanged: () {
      if (mounted) setState(() {});
    },
  );

  LatLng? get _pickup {
    final ride = widget.ride;
    return ride?.pickupLat != null && ride?.pickupLng != null ? LatLng(ride!.pickupLat!, ride.pickupLng!) : null;
  }

  LatLng? get _drop {
    final ride = widget.ride;
    return ride?.dropLat != null && ride?.dropLng != null ? LatLng(ride!.dropLat!, ride.dropLng!) : null;
  }

  /// Where the driver navigates in this phase: the pickup on this screen.
  LatLng? get _navTarget => navTargetFor(_status) == NavTarget.drop ? _drop : _pickup;

  LatLng? get _driverPoint => _latestFix?.point;

  @override
  void initState() {
    super.initState();
    // Incoming call invites for this ride arrive on Rider_RideService's own
    // per-ride topic (/topic/rides/{rideId}/call) — must be subscribed for
    // the duration this trip is on screen, not just while a call is active.
    _socket = ref.read(driverSocketProvider.notifier);
    final rideId = widget.ride?.rideId;
    if (rideId != null && rideId.isNotEmpty) {
      _socket.subscribeToRideCallEvents(rideId);
      _socket.subscribeToRideLifecycleEvents(rideId);
      unawaited(_loadArrivalState(rideId));
    }
    unawaited(_watchPosition());
  }

  @override
  void dispose() {
    _positionSub?.cancel();
    _route.dispose();
    final rideId = widget.ride?.rideId;
    if (rideId != null) {
      // ref cannot be used in dispose: the notifier was kept from initState.
      _socket.unsubscribeFromRideCallEvents(rideId);
      _socket.unsubscribeFromRideLifecycleEvents(rideId);
    }
    super.dispose();
  }

  /// A resumed ride may already be at the pickup: then go straight to the OTP.
  Future<void> _loadArrivalState(String rideId) async {
    try {
      final ride = await ref.read(dashboardRepositoryProvider).fetchRide(rideId);
      if (!mounted || ride == null) return;
      setState(() {
        if (ride.status.isNotEmpty) _status = ride.status;
        if (ride.isAtOrPastPickup) _arrived = true;
      });
    } catch (_) {
      // Unknown: the driver marks arrived; a repeat is recognised by TripActionFlow.
    }
  }

  /// Live distance to the pickup, from the device GPS.
  Future<void> _watchPosition() async {
    final location = ref.read(deviceLocationServiceProvider);
    try {
      if (!await location.ensurePermission() || !mounted) return;
      _positionSub = location.positions().listen(
        (position) {
          if (!mounted) return;
          setState(() => _latestFix = fixFromPosition(position));
          final point = LatLng(position.latitude, position.longitude);
          unawaited(_route.update(point, _navTarget));
          if (_mapReady && !_centeredOnDriver) {
            _centeredOnDriver = true;
            _mapController.moveTo(point, MapConstants.defaultZoom);
          }
        },
        onError: (_) {},
      );
    } catch (_) {
      // No GPS: the distance stays unknown and arriving asks for a reason.
    }
  }

  /// Sends "arrived" with the location fix and only then opens the OTP screen;
  /// every refusal of the server is shown to the driver.
  Future<void> _arriveAndContinue() async {
    final ride = widget.ride;
    final driverId = ref.read(authStateProvider).driverId;
    if (ride == null || driverId == null || _arriving) return;
    setState(() => _arriving = true);
    final outcome = await ref.read(tripActionFlowProvider).arrive(
          context,
          rideId: ride.rideId,
          driverId: driverId,
          pickup: _pickup,
          latest: _latestFix,
        );
    if (!mounted) return;
    setState(() => _arriving = false);
    switch (outcome.kind) {
      case TripActionKind.done:
        HapticFeedback.mediumImpact();
        setState(() {
          _arrived = true;
          _status = RideStatuses.driverAtPickup;
        });
        context.push('/start-trip', extra: ride);
      case TripActionKind.failed:
        HapticFeedback.vibrate();
        _showMessage(outcome.message ?? TripActionStrings.failed);
      case TripActionKind.cancelled:
      case TripActionKind.earlyDropRequested:
        break;
    }
  }

  /// Turn-by-turn navigation from the driver to the target of this phase (the pickup), in Google Maps or any map app.
  Future<void> _navigate(LatLng destination) async {
    final opened = await openNavigation(
      ref.read(externalLauncherProvider),
      origin: _driverPoint,
      destination: destination,
    );
    if (!opened && mounted) _showMessage(TripActionStrings.navigationUnavailable);
  }

  void _onMapReady() {
    _mapReady = true;
    final driver = _driverPoint;
    if (driver != null && !_centeredOnDriver) {
      _centeredOnDriver = true;
      _mapController.moveTo(driver, MapConstants.defaultZoom);
    }
  }

  Widget _buildMap(BuildContext context) {
    final palette = context.palette;
    final pickup = _pickup;
    final driver = _driverPoint;
    final line = _route.lineTo(driver, _navTarget);
    final route = _route.route;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        ClipRRect(
          borderRadius: BorderRadius.circular(14),
          child: SizedBox(
            height: 220,
            child: ref.watch(appMapBuilderProvider)(AppMap(
              controller: _mapController,
              initialCenter: driver ?? pickup ?? MapConstants.defaultCenter,
              fitPoints: driver != null && pickup != null ? [driver, pickup] : null,
              interaction: AppMapInteraction.panZoom,
              onMapReady: _onMapReady,
              polylines: [
                if (line.length >= 2) AppMapPolyline(points: line, color: palette.primary, width: 4),
              ],
              markers: [
                if (pickup != null)
                  AppMapMarker(
                    id: 'pickup',
                    point: pickup,
                    color: palette.success,
                    child: Icon(Icons.trip_origin, color: palette.success, size: 32),
                  ),
                if (driver != null)
                  AppMapMarker(
                    id: 'driver',
                    point: driver,
                    color: palette.driverBlue,
                    size: 44,
                    child: Icon(Icons.local_taxi, color: palette.driverBlue, size: 36),
                  ),
              ],
            )),
          ),
        ),
        if (route != null) ...[
          const SizedBox(height: 8),
          Text(
            TripActionStrings.etaTo(route.durationMinutes, route.distanceKm, TripActionStrings.targetPickup),
            key: const ValueKey('eta-to-pickup'),
            style: TextStyle(color: palette.primary, fontSize: 12, fontWeight: FontWeight.w800),
          ),
        ],
        const SizedBox(height: 10),
        FilledButton.icon(
          key: const ValueKey('navigate-to-pickup'),
          onPressed: pickup == null ? null : () => _navigate(pickup),
          style: FilledButton.styleFrom(
            minimumSize: const Size.fromHeight(46),
            shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
          ),
          icon: const Icon(Icons.navigation_rounded, size: 16),
          label: const Text(TripActionStrings.navigateToPickup),
        ),
      ],
    );
  }

  void _showMessage(String message) {
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(message)));
  }

  Future<void> _initiateCall() async {
    final rideId = widget.ride?.rideId ?? '';
    if (rideId.isEmpty || _calling) return;
    _calling = true;
    try {
      final dio = ref.read(rideServiceDioProvider);
      final storage = ref.read(secureStorageProvider);
      // callerRole is derived server-side from the JWT principal — no body needed.
      await dio.post(RideServiceEndpoints.callInitiate(rideId));
      final driverId = await storage.getDriverId();
      // Signalling authenticates with the token in its URL: never hand it one that is about to expire.
      final token = await ref.read(tokenRefreshServiceProvider).getValidAccessToken();
      if (driverId == null || token == null) {
        if (mounted) _showMessage(TripActionStrings.callSessionMissing);
        return;
      }
      await CallService.instance.startCall(rideId: rideId, userId: driverId, token: token);
      if (!mounted) return;
      Navigator.of(context, rootNavigator: true).push(
        MaterialPageRoute(
          builder: (_) => CallScreenWrapper(rideId: rideId),
          fullscreenDialog: true,
        ),
      );
    } catch (error) {
      if (mounted) _showMessage(callErrorMessage(error));
    } finally {
      _calling = false;
    }
  }

  Future<void> _cancelRide() async {
    final rideId = widget.ride?.rideId;
    final driverId = ref.read(authStateProvider).driverId;
    if (rideId == null || driverId == null) return;

    final confirmed = await showAppConfirmationDialog(
      context: context,
      title: 'Cancel Ride?',
      message: 'Are you sure you want to cancel this accepted ride? The passenger will be notified.',
      confirmLabel: 'Cancel Ride',
      cancelLabel: 'Keep Ride',
      icon: Icons.cancel_rounded,
      confirmIcon: Icons.cancel_rounded,
      tone: AppConfirmationTone.danger,
    );
    if (!confirmed || !mounted) return;

    setState(() => _cancelling = true);
    try {
      await ref.read(dashboardRepositoryProvider).cancelAcceptedRide(
            rideId: rideId,
            driverId: driverId,
          );
      if (mounted) context.go('/dashboard');
    } catch (_) {
      if (!mounted) return;
      setState(() => _cancelling = false);
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Failed to cancel ride. Please try again.')),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final ride = widget.ride;
    final palette = context.palette;

    return Scaffold(
      backgroundColor: palette.background,
      appBar: AppBar(
        title: const Text('Accepted Ride'),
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
      body: AppScrollView(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 24),
        separator: const SizedBox(height: 14),
        children: [
          AppCard(
            color: palette.primarySoft.withValues(alpha: 0.76),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            'Estimated Fare',
                            style: Theme.of(context).textTheme.bodySmall?.copyWith(
                                  color: palette.primaryDark,
                                ),
                          ),
                          Text(
                            Money.formatOrZero(ride?.amount, decimalDigits: 0),
                            style: Theme.of(context).textTheme.displaySmall?.copyWith(
                                  color: palette.primaryDark,
                                ),
                          ),
                        ],
                      ),
                    ),
                    _MetricChip(
                      icon: Icons.route_rounded,
                      text: '${(ride?.distanceKm ?? 0).toStringAsFixed(1)} km',
                    ),
                  ],
                ),
                const SizedBox(height: 12),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    if (ride?.vehicleType != null)
                      _MetricChip(
                        icon: Icons.local_taxi_rounded,
                        text: ride!.vehicleType!,
                      ),
                    if (ride?.tipAmount?.isPositive ?? false)
                      _MetricChip(
                        icon: Icons.add_card_rounded,
                        text: '${ride!.tipAmount!.format(decimalDigits: 0)} tip',
                      ),
                  ],
                ),
              ],
            ),
          ),
          AppCard(
            child: Column(
              children: [
                _Location(
                  icon: Icons.radio_button_checked,
                  color: palette.success,
                  label: 'Pickup',
                  text: ride?.pickup ?? 'Pickup location unavailable',
                ),
                const Divider(height: 28),
                _Location(
                  icon: Icons.location_on_rounded,
                  color: palette.error,
                  label: 'Drop',
                  text: ride?.drop ?? 'Drop location unavailable',
                ),
              ],
            ),
          ),
          if (!_arrived) _buildMap(context),
          if (!_arrived)
            DistanceHint(
              meters: ref.read(tripActionFlowProvider).distanceTo(_latestFix, _pickup),
              target: TripTarget.pickup,
            ),
          if (_arrived && (ride?.rideId ?? '').isNotEmpty) WaitingAtPickupSection(rideId: ride!.rideId),
          // OTP instruction — driver asks the customer
          Container(
            padding: const EdgeInsets.fromLTRB(14, 14, 14, 14),
            decoration: BoxDecoration(
              color: palette.primarySoft,
              borderRadius: BorderRadius.circular(14),
              border: Border.all(
                color: palette.primary.withValues(alpha: 0.20),
              ),
            ),
            child: Row(
              children: [
                Container(
                  width: 44,
                  height: 44,
                  decoration: BoxDecoration(
                    color: palette.primary,
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: Icon(
                    Icons.lock_rounded,
                    color: palette.textOnPrimary,
                    size: 22,
                  ),
                ),
                const SizedBox(width: 14),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        'Ask for Trip OTP',
                        style: Theme.of(context).textTheme.titleSmall?.copyWith(
                              color: palette.primaryDark,
                              fontWeight: FontWeight.w900,
                            ),
                      ),
                      const SizedBox(height: 3),
                      Text(
                        'Request the 4-digit code from your passenger before starting the trip.',
                        style: Theme.of(context).textTheme.bodySmall?.copyWith(
                              color: palette.primaryDark.withValues(alpha: 0.70),
                              height: 1.4,
                            ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
          Row(
            children: [
              Expanded(
                child: CommonSecondaryButton(
                  label: 'Call',
                  onPressed: _initiateCall,
                  icon: Icon(Icons.call_rounded, size: 18, color: palette.success),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: CommonSecondaryButton(
                  label: 'Chat',
                  onPressed: () {
                    final rideId = widget.ride?.rideId ?? '';
                    final customerId = widget.ride?.userId ?? '';
                    context.push('/chat-ride?rideId=$rideId&customerId=$customerId&customerName=Customer');
                  },
                  icon: Icon(Icons.chat_bubble_outline_rounded, size: 18, color: palette.primary),
                ),
              ),
            ],
          ),
          if (_arrived)
            CommonPrimaryButton(
              label: TripActionStrings.enterOtpAndStart,
              onPressed: () => context.push('/start-trip', extra: ride),
              icon: Icons.play_arrow_rounded,
            )
          else
            CommonPrimaryButton(
              label: _arriving ? TripActionStrings.arriving : TripActionStrings.arrived,
              onPressed: _arriving ? null : _arriveAndContinue,
              isLoading: _arriving,
              icon: Icons.place_rounded,
            ),
          CommonSecondaryButton(
            label: _cancelling ? 'Cancelling...' : 'Cancel Ride',
            onPressed: _cancelling ? null : _cancelRide,
            icon: Icon(Icons.cancel_outlined, size: 18, color: palette.error),
          ),
        ],
      ),
    );
  }
}

class _MetricChip extends StatelessWidget {
  const _MetricChip({required this.icon, required this.text});

  final IconData icon;
  final String text;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 7),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(8),
        border: Border.all(color: palette.border),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icon, size: 16, color: palette.primary),
          const SizedBox(width: 6),
          Text(text, style: Theme.of(context).textTheme.labelMedium),
        ],
      ),
    );
  }
}

class _Location extends StatelessWidget {
  const _Location({
    required this.icon,
    required this.color,
    required this.label,
    required this.text,
  });

  final IconData icon;
  final Color color;
  final String label;
  final String text;

  @override
  Widget build(BuildContext context) {
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Icon(icon, color: color),
        const SizedBox(width: 10),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                label,
                style: Theme.of(context).textTheme.bodySmall?.copyWith(
                      color: context.palette.textSecondary,
                    ),
              ),
              Text(text, style: Theme.of(context).textTheme.titleSmall),
            ],
          ),
        ),
      ],
    );
  }
}
