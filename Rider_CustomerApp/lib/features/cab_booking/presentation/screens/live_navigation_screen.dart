import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter/services.dart';
import 'package:go_router/go_router.dart';
import 'package:latlong2/latlong.dart';

import '../../../../core/map/app_map.dart';
import '../../../../core/map/app_map_controller.dart';
import '../../../../core/map/app_map_models.dart';
import '../../../../core/constants/app_constants.dart';
import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_confirmation_dialog.dart';
import '../../cab_booking_constants.dart';
import '../../data/booking_repository.dart';
import '../../providers/booking_flow_provider.dart';
import '../../providers/trip_share_provider.dart';
import '../cancel_ride_actions.dart';
import '../ride_call_actions.dart';
import '../ride_help_actions.dart';
import '../../services/ride_rating_store.dart';
import '../trip_share_actions.dart';
import '../widgets/early_drop_sheet.dart';
import '../widgets/ride_status_banners.dart';

class LiveNavigationScreen extends ConsumerStatefulWidget {
  const LiveNavigationScreen({super.key});

  @override
  ConsumerState<LiveNavigationScreen> createState() =>
      _LiveNavigationScreenState();
}

class _LiveNavigationScreenState extends ConsumerState<LiveNavigationScreen> {
  final AppMapController _mapController = AppMapController();
  final Distance _distance = const Distance();
  LatLng? _lastCenteredPoint;
  bool _mapReady = false;
  bool _cancelling = false;

  void _onMapReady() {
    _mapReady = true;
    final flow = ref.read(bookingFlowProvider);
    final center = flow.driverLocation?.point ?? flow.pickup?.point;
    if (center != null) _moveTo(center, force: true);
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

  /// Back never cancels: a ride still waiting for its driver goes back to the "Finding your driver" screen, anything
  /// else to home (the ride goes on; cancelling is the explicit button with a reason).
  void _handleBack() {
    final flow = ref.read(bookingFlowProvider);
    final waitingForDriver = flow.rideId != null && flow.driverAssignment == null && canCustomerCancel(flow.rideStatus);
    context.go(waitingForDriver ? '/locate-driver' : '/home');
  }

  /// Cancel with a reason (9.8), then home.
  Future<void> _cancelRide() async {
    final flow = ref.read(bookingFlowProvider);
    final rideId = flow.rideId;
    if (rideId == null || _cancelling) return;
    setState(() => _cancelling = true);
    final cancelled = await cancelRideWithReason(context, ref, rideId: rideId, status: flow.rideStatus);
    if (!mounted) return;
    setState(() => _cancelling = false);
    if (cancelled) context.go('/home');
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(
      bookingFlowProvider.select((state) => state.rideStatus),
      (previous, next) {
        if (previous == next) return;
        // Only a trip that ends while the customer watches (in progress -> finished) opens the summary and its rating;
        // a ride that arrives already finished (restore, stale state) never does.
        final endedHere = previous != null && !RideStatuses.tripFinished.contains(previous);
        if (endedHere && next != null && RideStatuses.tripFinished.contains(next)) {
          // The trip ended in front of the customer: this ride may offer its rating once (9.9).
          ref.read(liveFinishedRideIdProvider.notifier).state = ref.read(bookingFlowProvider).rideId;
          context.go('/booking-confirmation');
        }
        if (next == RideStatuses.cancelled) {
          ScaffoldMessenger.of(context).showSnackBar(
            const SnackBar(content: Text('Ride cancelled')),
          );
          context.go('/home');
        }
        // Nobody accepted: the search screen shows "Unable to book" with Try again / Cancel.
        if (next == RideStatuses.noDriver) context.go('/locate-driver');
      },
    );

    final flow = ref.watch(bookingFlowProvider);
    final center = flow.driverLocation?.point ?? flow.pickup?.point;
    final route = flow.route?.geometry ?? const [];
    if (center != null) _moveTo(center);

    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) _handleBack();
      },
      child: EarlyDropListener(
        child: Scaffold(
        body: center == null
                ? _NotReadyBody(onBack: _handleBack)
                : Stack(
                    children: [
                      AppMap(
                        controller: _mapController,
                        initialCenter: center,
                        initialZoom: 14,
                        onMapReady: _onMapReady,
                        polylines: [
                          if (route.length > 1)
                            AppMapPolyline(points: route, color: AppColors.primary, strokeWidth: 5),
                        ],
                        markers: [
                          if (flow.driverAssignment == null)
                            for (final (index, vehicle) in flow.nearbyVehicles.indexed)
                              AppMapMarker(
                                id: 'vehicle-$index',
                                point: vehicle.point,
                                icon: Icons.directions_car_filled,
                                color: context.palette.textPrimary,
                                iconSize: 30,
                                boxSize: 38,
                              ),
                          if (flow.pickup != null)
                            AppMapMarker(
                              id: 'pickup',
                              point: flow.pickup!.point,
                              icon: Icons.trip_origin,
                              color: AppColors.success,
                              iconSize: 32,
                              boxSize: 40,
                            ),
                          if (flow.drop != null)
                            AppMapMarker(
                              id: 'drop',
                              point: flow.drop!.point,
                              icon: Icons.location_on,
                              color: AppColors.error,
                              iconSize: 36,
                              boxSize: 40,
                            ),
                          // Where the driver wants to end the trip, while the customer decides (early drop).
                          if (flow.earlyDrop?.point != null)
                            AppMapMarker(
                              id: 'early-drop',
                              point: flow.earlyDrop!.point!,
                              icon: Icons.wrong_location_rounded,
                              color: AppColors.warning,
                              iconSize: 34,
                              boxSize: 40,
                            ),
                          if (flow.driverLocation != null)
                            AppMapMarker(
                              id: 'driver',
                              point: flow.driverLocation!.point,
                              icon: Icons.local_taxi,
                              color: context.palette.textPrimary,
                              iconSize: 36,
                              boxSize: 44,
                            ),
                        ],
                      ),
                      Positioned(
                        top: 0,
                        left: 0,
                        right: 0,
                        child: _MapTopBar(flow: flow, onBack: _handleBack),
                      ),
                      Positioned(
                        left: 16,
                        right: 16,
                        bottom: 16,
                        child: Column(
                          mainAxisSize: MainAxisSize.min,
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            const DriverNearbyBanner(),
                            const WaitingTimerBanner(),
                            _RideTrackingPanel(flow: flow, onCancelRide: _cancelRide),
                          ],
                        ),
                      ),
                    ],
                  ),
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Fallback body when map center is not yet known
// ─────────────────────────────────────────────────────────────────────────────

class _NotReadyBody extends StatelessWidget {
  const _NotReadyBody({required this.onBack});

  final VoidCallback onBack;

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        Container(
          decoration: BoxDecoration(
            gradient: LinearGradient(
              colors: [AppColors.primaryDark, AppColors.primary],
              begin: Alignment.topLeft,
              end: Alignment.bottomRight,
            ),
          ),
          child: SafeArea(
            bottom: false,
            child: Padding(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 20),
              child: Row(
                children: [
                  _BackButton(onBack: onBack),
                  const SizedBox(width: 12),
                  const Expanded(
                    child: Text(
                      'Live Tracking',
                      style: TextStyle(
                          color: AppColors.white,
                          fontSize: 16,
                          fontWeight: FontWeight.w800),
                    ),
                  ),
                  const _SosButton(),
                  const SizedBox(width: 4),
                ],
              ),
            ),
          ),
        ),
        Expanded(
          child: Center(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(Icons.location_searching_rounded,
                    size: 56, color: context.palette.textMuted),
                const SizedBox(height: 12),
                Text(
                  'Locating your ride',
                  style: TextStyle(
                    fontSize: 16,
                    fontWeight: FontWeight.w700,
                    color: context.palette.textPrimary,
                  ),
                ),
                const SizedBox(height: 6),
                Text(
                  'Map will load once the driver is assigned',
                  style:
                      TextStyle(fontSize: 13, color: context.palette.textMuted),
                ),
              ],
            ),
          ),
        ),
      ],
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Shared back button for map overlays
// ─────────────────────────────────────────────────────────────────────────────

class _BackButton extends StatelessWidget {
  const _BackButton({required this.onBack});

  final VoidCallback onBack;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: AppColors.white.withValues(alpha: 0.15),
      shape: const CircleBorder(),
      child: InkWell(
        customBorder: const CircleBorder(),
        onTap: onBack,
        child: const SizedBox(
          width: 38,
          height: 38,
          child: Icon(Icons.arrow_back_rounded, color: AppColors.white, size: 20),
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Frosted gradient overlay at the top of the full-screen map
// ─────────────────────────────────────────────────────────────────────────────

class _MapTopBar extends StatelessWidget {
  const _MapTopBar({required this.flow, required this.onBack});

  final BookingFlowState flow;
  final VoidCallback onBack;

  @override
  Widget build(BuildContext context) {
    final status = flow.rideStatus;
    String statusLabel;
    Color statusColor;
    if (status == RideStatuses.rideStarted) {
      statusLabel = 'Ride in progress';
      statusColor = AppColors.success;
    } else if (status == RideStatuses.earlyDropRequested) {
      statusLabel = TripStatusStrings.earlyDropRequested;
      statusColor = AppColors.warning;
    } else if (status == RideStatuses.driverAtPickup) {
      statusLabel = 'Driver has arrived';
      statusColor = AppColors.primary;
    } else if (status == RideStatuses.driverArriving ||
        status == RideStatuses.driverAccepted ||
        status == RideStatuses.driverAssigned) {
      statusLabel = 'Driver on the way';
      statusColor = AppColors.primary;
    } else {
      statusLabel = 'Locating driver';
      statusColor = AppColors.uiFFE8A317;
    }

    return Container(
      decoration: BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topCenter,
          end: Alignment.bottomCenter,
          colors: [
            AppColors.black.withValues(alpha: 0.68),
            AppColors.transparent,
          ],
          stops: const [0.62, 1.0],
        ),
      ),
      child: SafeArea(
        bottom: false,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 24),
          child: Row(
            children: [
              _BackButton(onBack: onBack),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Text(
                      'Live Tracking',
                      style: TextStyle(
                        color: AppColors.white,
                        fontSize: 16,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 4),
                    Container(
                      padding: const EdgeInsets.symmetric(
                          horizontal: 8, vertical: 3),
                      decoration: BoxDecoration(
                        color: statusColor.withValues(alpha: 0.85),
                        borderRadius: BorderRadius.circular(20),
                      ),
                      child: Text(
                        statusLabel,
                        style: TextStyle(
                          color: AppColors.white,
                          fontSize: 11,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                  ],
                ),
              ),
              const _SosButton(),
              const SizedBox(width: 8),
              if (flow.route != null)
                Container(
                  padding:
                      const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                  decoration: BoxDecoration(
                    color: AppColors.white.withValues(alpha: 0.15),
                    borderRadius: BorderRadius.circular(20),
                    border:
                        Border.all(color: AppColors.white.withValues(alpha: 0.20)),
                  ),
                  child: Text(
                    '${flow.route!.distanceKm.toStringAsFixed(1)} km',
                    style: TextStyle(
                      color: AppColors.white,
                      fontSize: 12,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Bottom tracking panel
// ─────────────────────────────────────────────────────────────────────────────

class _RideTrackingPanel extends ConsumerWidget {
  const _RideTrackingPanel(
      {required this.flow, required this.onCancelRide});

  final BookingFlowState flow;
  final VoidCallback onCancelRide;

  Future<void> _copyOtp(BuildContext context, String otp) async {
    await Clipboard.setData(ClipboardData(text: otp));
    if (!context.mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(content: Text('OTP copied')),
    );
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final assignment = flow.driverAssignment;
    final hasDriver = assignment != null;
    final share = ref.watch(tripShareProvider);
    final canShare = RideStatuses.shareable.contains(flow.rideStatus);
    final sharing = canShare && share.isSharing(flow.rideId);

    return Container(
      decoration: BoxDecoration(
        color: context.palette.card,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: context.palette.border),
        boxShadow: [
          BoxShadow(
            color: AppColors.black.withValues(alpha: 0.15),
            blurRadius: 24,
            offset: const Offset(0, 8),
          ),
        ],
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          // Drag handle
          Padding(
            padding: const EdgeInsets.only(top: 10),
            child: Container(
              width: 36,
              height: 4,
              decoration: BoxDecoration(
                color: context.palette.border,
                borderRadius: BorderRadius.circular(2),
              ),
            ),
          ),
          // Status strip
          Container(
            margin: const EdgeInsets.fromLTRB(14, 10, 14, 0),
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
            decoration: BoxDecoration(
              color: hasDriver
                  ? AppColors.success.withValues(alpha: 0.08)
                  : AppColors.primary.withValues(alpha: 0.08),
              borderRadius: BorderRadius.circular(10),
            ),
            child: Row(
              children: [
                Container(
                  width: 8,
                  height: 8,
                  decoration: BoxDecoration(
                    color: hasDriver ? AppColors.success : AppColors.primary,
                    shape: BoxShape.circle,
                  ),
                ),
                const SizedBox(width: 8),
                Text(
                  hasDriver
                      ? (flow.rideStatus == RideStatuses.rideStarted
                          ? 'Ride in progress'
                          : 'Driver assigned')
                      : (flow.nearbyVehicles.isEmpty
                          ? 'Finding nearby drivers…'
                          : '${flow.nearbyVehicles.length} drivers notified'),
                  style: TextStyle(
                    fontSize: 12,
                    fontWeight: FontWeight.w700,
                    color:
                        hasDriver ? AppColors.success : context.palette.primary,
                  ),
                ),
              ],
            ),
          ),
          // Driver info and fare
          Padding(
            padding: const EdgeInsets.fromLTRB(14, 12, 14, 16),
            child: Column(
              children: [
                Row(
                  children: [
                    Container(
                      width: 46,
                      height: 46,
                      decoration: BoxDecoration(
                        color: context.palette.primarySoft,
                        shape: BoxShape.circle,
                        border: Border.all(
                            color: context.palette.border, width: 1.5),
                      ),
                      child: Icon(
                        Icons.local_taxi_rounded,
                        color: context.palette.primary,
                        size: 22,
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            assignment?.driverName ?? 'Waiting for driver',
                            style: TextStyle(
                              fontSize: 15,
                              fontWeight: FontWeight.w900,
                              color: context.palette.textPrimary,
                            ),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            assignment?.vehicleNumber ??
                                (flow.nearbyVehicles.isEmpty
                                    ? flow.vehicleType ??
                                        'Vehicle details pending'
                                    : '${flow.nearbyVehicles.length} nearby vehicles'),
                            style: TextStyle(
                              fontSize: 13,
                              fontWeight: FontWeight.w600,
                              color: context.palette.textSecondary,
                              letterSpacing:
                                  assignment?.vehicleNumber != null ? 0.8 : 0,
                            ),
                          ),
                        ],
                      ),
                    ),
                    if (assignment?.otp != null)
                      InkWell(
                        borderRadius: BorderRadius.circular(12),
                        onTap: () {
                          final otp = assignment?.otp;
                          if (otp != null && otp.isNotEmpty) {
                            _copyOtp(context, otp);
                          }
                        },
                        child: Container(
                          padding: const EdgeInsets.symmetric(
                              horizontal: 12, vertical: 8),
                          decoration: BoxDecoration(
                            color: context.palette.primarySoft,
                            borderRadius: BorderRadius.circular(12),
                            border: Border.all(
                              color: context.palette.primary
                                  .withValues(alpha: 0.25),
                            ),
                          ),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.center,
                            children: [
                              Row(
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  Text(
                                    'OTP',
                                    style: TextStyle(
                                      fontSize: 9,
                                      fontWeight: FontWeight.w700,
                                      color: context.palette.textMuted,
                                      letterSpacing: 0.5,
                                    ),
                                  ),
                                  const SizedBox(width: 4),
                                  Icon(
                                    Icons.copy_rounded,
                                    size: 11,
                                    color: context.palette.textMuted,
                                  ),
                                ],
                              ),
                              if (assignment?.otp != null)
                                Text(
                                  assignment!.otp!,
                                  style: TextStyle(
                                    fontSize: 18,
                                    fontWeight: FontWeight.w900,
                                    color: context.palette.primaryDark,
                                    letterSpacing: 3,
                                  ),
                                ),
                            ],
                          ),
                        ),
                      ),
                  ],
                ),
                if (flow.route != null ||
                    (flow.finalAmount ?? flow.selectedTotal) != null) ...[
                  const SizedBox(height: 12),
                  Divider(height: 1, color: context.palette.border),
                  const SizedBox(height: 12),
                  Row(
                    children: [
                      if (flow.route != null) ...[
                        Icon(Icons.route_rounded,
                            size: 14, color: context.palette.textMuted),
                        const SizedBox(width: 4),
                        Text(
                          '${flow.route!.distanceKm.toStringAsFixed(1)} km',
                          style: TextStyle(
                            fontSize: 13,
                            fontWeight: FontWeight.w700,
                            color: context.palette.textSecondary,
                          ),
                        ),
                      ],
                      const Spacer(),
                      if ((flow.finalAmount ?? flow.selectedTotal) != null) ...[
                        Text(
                          '₹${(flow.finalAmount ?? flow.selectedTotal)!.toStringAsFixed(0)}',
                          style: TextStyle(
                            fontSize: 18,
                            fontWeight: FontWeight.w900,
                            color: context.palette.textPrimary,
                          ),
                        ),
                        if (flow.tipAmount > 0) ...[
                          const SizedBox(width: 6),
                          Text(
                            '+ ₹${flow.tipAmount.toStringAsFixed(0)} tip',
                            style: TextStyle(
                              fontSize: 11,
                              color: context.palette.textMuted,
                            ),
                          ),
                        ],
                      ],
                    ],
                  ),
                ],
                if (flow.rideId != null) ...[
                  const SizedBox(height: 12),
                  Row(
                    children: [
                      Expanded(
                        child: OutlinedButton.icon(
                          onPressed: () => startRideCall(context, ref, flow.rideId ?? ''),
                          icon: const Icon(Icons.call_rounded, size: 16),
                          label: const Text('Call driver'),
                          style: OutlinedButton.styleFrom(
                            foregroundColor: AppColors.success,
                            side: BorderSide(
                                color: AppColors.success
                                    .withValues(alpha: 0.50)),
                          ),
                        ),
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: OutlinedButton.icon(
                          onPressed: () async {
                            final userId = await ref
                                    .read(secureStorageProvider)
                                    .getUserId() ??
                                '';
                            if (!context.mounted) return;
                            final rideId = flow.rideId ?? '';
                            final driverName = Uri.encodeComponent(
                                flow.driverAssignment?.driverName ?? 'Driver');
                            context.push(
                                '/chat/$rideId?userId=$userId&driverName=$driverName');
                          },
                          icon: Icon(
                              Icons.chat_bubble_outline_rounded,
                              size: 16),
                          label: Text('Chat'),
                          style: OutlinedButton.styleFrom(
                            foregroundColor: AppColors.primary,
                            side: BorderSide(
                                color: AppColors.primary
                                    .withValues(alpha: 0.50)),
                          ),
                        ),
                      ),
                      if (canShare) ...[
                        const SizedBox(width: 10),
                        Expanded(
                          child: OutlinedButton.icon(
                            onPressed: share.busy ? null : () => shareLiveTrip(context, ref),
                            icon: const Icon(Icons.share_location_rounded, size: 16),
                            label: Text(share.busy ? TripShareStrings.sharing : TripShareStrings.share),
                          ),
                        ),
                      ],
                    ],
                  ),
                  if (sharing)
                    TextButton.icon(
                      onPressed: share.busy ? null : () => stopLiveTripShare(context, ref),
                      icon: const Icon(Icons.location_disabled_rounded, size: 16),
                      label: const Text(TripShareStrings.stop),
                    ),
                ],
                // Cancel ride (with a reason) while the ride service still allows it: before the trip starts.
                if (flow.rideId != null && canCustomerCancel(flow.rideStatus)) ...[
                  const SizedBox(height: 10),
                  Divider(height: 1, color: context.palette.border),
                  TextButton.icon(
                    key: const ValueKey('live-cancel-ride'),
                    onPressed: onCancelRide,
                    icon: Icon(Icons.cancel_outlined,
                        size: 16, color: AppColors.error),
                    label: Text(
                      CancelRideStrings.button,
                      style: TextStyle(
                        color: AppColors.error,
                        fontSize: 13,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                ],
                // Need help with this ride (9.10).
                if (flow.rideId != null && flow.rideId!.isNotEmpty)
                  NeedHelpWithRideButton(rideId: flow.rideId!, compact: true),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// SOS emergency button — self-contained, shown in both map and pre-map states
// ─────────────────────────────────────────────────────────────────────────────

class _SosButton extends ConsumerStatefulWidget {
  const _SosButton();

  @override
  ConsumerState<_SosButton> createState() => _SosButtonState();
}

class _SosButtonState extends ConsumerState<_SosButton> {
  bool _sending = false;

  Future<void> _trigger() async {
    final confirmed = await showAppConfirmationDialog(
      context: context,
      title: 'Send an SOS alert?',
      message: 'BEST RIDE support will immediately receive your active ride '
          'details. Use this only in a genuine emergency.',
      confirmLabel: 'Send SOS',
      icon: Icons.sos_rounded,
      confirmIcon: Icons.sos_rounded,
      tone: AppConfirmationTone.danger,
      barrierDismissible: false,
    );
    if (!confirmed || !mounted) return;

    setState(() => _sending = true);
    try {
      final rideId = ref.read(bookingFlowProvider).rideId;
      final userId = await ref.read(secureStorageProvider).getUserId();
      if (rideId == null || userId == null || userId.isEmpty) {
        throw Exception('Ride not active');
      }
      await ref.read(bookingRepositoryProvider).triggerSos(
            rideId: rideId,
            userId: userId,
          );
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text('SOS sent. Support will contact you shortly.'),
          backgroundColor: AppColors.error,
        ),
      );
    } catch (_) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text(
              'Could not send SOS. Please call emergency services directly.'),
        ),
      );
    } finally {
      if (mounted) setState(() => _sending = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: _sending ? null : _trigger,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
        decoration: BoxDecoration(
          color: AppColors.error,
          borderRadius: BorderRadius.circular(20),
        ),
        child: _sending
            ? const SizedBox(
                width: 16,
                height: 16,
                child: CircularProgressIndicator(
                    strokeWidth: 2, color: AppColors.white),
              )
            : const Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Icon(Icons.sos_rounded, color: AppColors.white, size: 15),
                  SizedBox(width: 4),
                  Text(
                    'SOS',
                    style: TextStyle(
                      color: AppColors.white,
                      fontWeight: FontWeight.w900,
                      fontSize: 12,
                    ),
                  ),
                ],
              ),
      ),
    );
  }
}
