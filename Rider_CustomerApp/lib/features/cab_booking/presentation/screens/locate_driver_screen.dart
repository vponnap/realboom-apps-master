import 'dart:async';
import 'dart:math' as math;

import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../../../core/timezone/app_date_time.dart';
import 'package:latlong2/latlong.dart';

import '../../../../core/constants/app_constants.dart';
import '../../../../core/socket/socket_service.dart';
import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_loading.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../../core/platform/external_actions.dart';
import '../../cab_booking_constants.dart';
import '../../data/booking_repository.dart';
import '../../domain/map_models.dart';
import '../../providers/booking_flow_provider.dart';
import '../cancel_ride_actions.dart';
import '../finding_driver_helpers.dart';
import '../ride_call_actions.dart';
import '../ride_help_actions.dart';
import '../../services/ride_rating_store.dart';
import '../widgets/early_drop_sheet.dart';
import '../widgets/finding_driver_map.dart';
import '../widgets/no_driver_found_panel.dart';
import '../widgets/ride_status_banners.dart';

/// Mirrors CallController's backend guard: calls/chat are available while the
/// driver is assigned and heading to / waiting at pickup, not once the trip starts.
bool _driverEnRouteToPickup(String? status) =>
    status == RideStatuses.driverAssigned ||
    status == RideStatuses.driverAccepted ||
    status == RideStatuses.driverArriving ||
    status == RideStatuses.driverAtPickup;

class LocateDriverScreen extends ConsumerStatefulWidget {
  const LocateDriverScreen({super.key});

  @override
  ConsumerState<LocateDriverScreen> createState() => _LocateDriverScreenState();
}

class _LocateDriverScreenState extends ConsumerState<LocateDriverScreen> {
  // Status changes normally arrive as a socket push. If a push is missed (socket not connected, a reconnect), the ride
  // is re-read from the server while it is still in progress, so this screen can never stay stuck.
  static const _pollInterval = Duration(seconds: 4);
  Timer? _poll;
  Timer? _nearbyTimer;

  /// Vehicles around the pickup for the map while a driver is being found (9.7).
  List<NearbyVehicle> _nearby = const [];
  bool _cancelling = false;

  /// The search has run past [SearchingConfig.clientGiveUp] with no answer from the server: show the no-driver panel.
  bool _gaveUp = false;

  @override
  void initState() {
    super.initState();
    _poll = Timer.periodic(_pollInterval, (_) {
      unawaited(_refreshRide());
      // The search copy depends on how long it has run.
      if (mounted) setState(() {});
    });
    _nearbyTimer = Timer.periodic(FindingDriverConfig.nearbyRefreshInterval, (_) => unawaited(_loadNearby()));
    unawaited(_loadNearby());
  }

  Future<void> _loadNearby() async {
    final flow = ref.read(bookingFlowProvider);
    final pickup = flow.pickup?.point;
    if (pickup == null || flow.driverAssignment != null || !flow.isSearching) return;
    try {
      final vehicles = await ref.read(bookingRepositoryProvider).fetchNearbyVehicles(
            pickup,
            vehicleType: flow.vehicleType,
          );
      if (mounted) setState(() => _nearby = vehicles);
    } catch (_) {
      // The map keeps the pickup pin; the next tick retries.
    }
  }

  Future<void> _refreshRide() async {
    final flow = ref.read(bookingFlowProvider);
    final rideId = flow.rideId;
    // Keep re-reading the ride until it ends (not just until a driver is assigned): the socket push for later steps
    // (started, completed, payment due) can be missed, and this screen must still move on to the payment screen.
    if (rideId == null || rideId.isEmpty || RideStatuses.ended.contains(flow.rideStatus)) return;
    _checkGiveUp(flow);
    try {
      final booking = await ref.read(bookingRepositoryProvider).fetchRideStatus(rideId);
      if (!mounted) return;
      ref.read(bookingFlowProvider.notifier).reconcileRideStatus(booking);
    } catch (_) {
      // Next tick retries.
    }
  }

  /// The server always ends a search (NO_DRIVER) within its timeout; if it has not answered well past that (server or
  /// network down), stop the spinner and offer to try again rather than wait forever.
  void _checkGiveUp(BookingFlowState flow) {
    final startedAt = flow.searchStartedAt;
    if (_gaveUp || !flow.isSearching || flow.scheduledTime != null || startedAt == null) return;
    if (DateTime.now().difference(startedAt) >= SearchingConfig.clientGiveUp && mounted) {
      setState(() => _gaveUp = true);
    }
  }

  void _onRebooked(String rideId) {
    // Same as the first booking: the new ride's updates arrive on its own topic.
    ref.read(socketServiceProvider).subscribeToRideLifecycleEvents(rideId);
    setState(() => _gaveUp = false);
  }

  /// Cancel ride from this screen (9.7), always with a reason (9.8).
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
  void dispose() {
    _poll?.cancel();
    _nearbyTimer?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(
      bookingFlowProvider.select((s) => s.rideStatus),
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
            const SnackBar(content: Text(CancelRideStrings.cancelled)),
          );
          context.go('/home');
        }
      },
    );

    final flow = ref.watch(bookingFlowProvider);
    final assignment = flow.driverAssignment;
    final isAssigned = assignment != null;
    final isScheduled = flow.scheduledTime != null && !isAssigned;
    // Nobody accepted (server NO_DRIVER), or the app gave up waiting for the server's answer.
    final showNoDriver = !isAssigned && (flow.noDriverFound || (_gaveUp && flow.isSearching));
    final canCancel = !showNoDriver && flow.rideId != null && canCustomerCancel(flow.rideStatus);
    final palette = context.palette;

    return EarlyDropListener(
      child: Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          _StatusHeader(
            isAssigned: isAssigned,
            isScheduled: isScheduled,
            noDriver: showNoDriver,
            vehicleType: flow.vehicleType,
          ),
          Expanded(
            child: SingleChildScrollView(
              keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
              physics: const AlwaysScrollableScrollPhysics(),
              padding: const EdgeInsets.fromLTRB(20, 16, 20, 32),
              child: showNoDriver
                  ? NoDriverFoundPanel(
                      onRebooked: _onRebooked,
                      onCancelled: () => context.go('/home'),
                    )
                  : isAssigned
                  ? Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        const DriverNearbyBanner(),
                        const WaitingTimerBanner(),
                        _AssignedContent(assignment: assignment, flow: flow),
                      ],
                    )
                  : _SearchingContent(
                      flow: flow,
                      nearby: _nearby,
                      now: DateTime.now(),
                      isScheduled: isScheduled,
                    ),
            ),
          ),
          if (!showNoDriver)
            SafeArea(
              top: false,
              child: Padding(
                padding: const EdgeInsets.fromLTRB(20, 0, 20, 20),
                child: Row(
                  children: [
                    if (canCancel) ...[
                      Expanded(
                        child: OutlinedButton.icon(
                          key: const ValueKey('locate-cancel-ride'),
                          onPressed: _cancelling ? null : _cancelRide,
                          icon: Icon(Icons.close_rounded, size: 18, color: AppColors.error),
                          label: Text(CancelRideStrings.button, style: TextStyle(color: AppColors.error)),
                          style: OutlinedButton.styleFrom(
                            minimumSize: const Size.fromHeight(48),
                            side: BorderSide(color: AppColors.error),
                          ),
                        ),
                      ),
                      const SizedBox(width: 12),
                    ],
                    Expanded(
                      child: FilledButton.icon(
                        onPressed: () => context.go('/ride-active'),
                        style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(48)),
                        icon: Icon(isAssigned ? Icons.map_rounded : Icons.near_me_rounded),
                        label: Text(isAssigned ? 'Track driver' : 'Open live tracking'),
                      ),
                    ),
                  ],
                ),
              ),
            ),
        ],
      ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Header
// ─────────────────────────────────────────────────────────────────────────────

class _StatusHeader extends StatelessWidget {
  const _StatusHeader({
    required this.isAssigned,
    required this.isScheduled,
    this.vehicleType,
    this.noDriver = false,
  });

  final bool isAssigned;
  final bool isScheduled;

  /// The search ended without a driver (the no-driver panel is below).
  final bool noDriver;
  final String? vehicleType;

  @override
  Widget build(BuildContext context) {
    final status = noDriver
        ? SearchingStrings.headerStatus
        : isAssigned
        ? 'Driver found'
        : isScheduled
            ? 'Scheduled'
            : 'Searching';
    return Column(
      children: [
        AppScreenHeader(
          title: 'Finding Your Driver',
          subtitle: status,
        ),
        Container(
          width: double.infinity,
          color: context.palette.primary,
          padding: const EdgeInsets.fromLTRB(20, 12, 20, 26),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                noDriver
                    ? SearchingStrings.headerTitle
                    : isAssigned
                    ? 'Driver assigned!'
                    : isScheduled
                        ? 'Ride scheduled!'
                        : 'Finding your driver',
                style: TextStyle(
                  color: AppColors.white,
                  fontSize: 26,
                  fontWeight: FontWeight.w900,
                  height: 1.1,
                ),
              ),
              const SizedBox(height: 6),
              Text(
                noDriver
                    ? SearchingStrings.headerBody
                    : isAssigned
                    ? 'Your driver is on the way. Share the OTP when they arrive.'
                    : isScheduled
                        ? 'Sit back — we\'ll find a driver closer to your departure time.'
                        : 'Matching you with the best available driver${vehicleType != null ? ' for ${vehicleType!.toLowerCase()}' : ''}.',
                style: TextStyle(
                  color: AppColors.white.withValues(alpha: 0.78),
                  fontSize: 13,
                  fontWeight: FontWeight.w500,
                  height: 1.4,
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Searching state
// ─────────────────────────────────────────────────────────────────────────────

class _SearchingContent extends StatelessWidget {
  const _SearchingContent({
    required this.flow,
    required this.nearby,
    required this.now,
    this.isScheduled = false,
  });

  final BookingFlowState flow;

  /// Vehicles around the pickup, shown on the map.
  final List<NearbyVehicle> nearby;
  final DateTime now;
  final bool isScheduled;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    if (isScheduled && flow.scheduledTime != null) {
      return _ScheduledWaitCard(scheduledTime: flow.scheduledTime!, flow: flow);
    }
    final notified = flow.notifiedDriverCount;
    final startedAt = flow.searchStartedAt;
    // Honest copy (9.7); the server's NO_DRIVER ends the search with the "Unable to book" panel.
    final progress = searchProgress(notified: notified, startedAt: startedAt, now: now);
    final noneYet = progress == SearchProgress.noneYet;
    return Column(
      children: [
        FindingDriverMap(pickup: flow.pickup?.point, nearby: nearby),
        const SizedBox(height: 16),
        Container(
          width: double.infinity,
          padding: const EdgeInsets.all(20),
          decoration: BoxDecoration(
            color: palette.card,
            borderRadius: BorderRadius.circular(20),
            border: Border.all(color: palette.border),
          ),
          child: Column(
            children: [
              SearchElapsedText(startedAt: startedAt),
              if (startedAt != null) const SizedBox(height: 14),
              if (noneYet) ...[
                Icon(Icons.search_rounded, size: 38, color: palette.textMuted),
                const SizedBox(height: 12),
                Text(
                  SearchProgressStrings.noneYetTitle,
                  textAlign: TextAlign.center,
                  style: TextStyle(fontSize: 16, fontWeight: FontWeight.w900, color: palette.textPrimary),
                ),
                const SizedBox(height: 6),
                Text(
                  SearchProgressStrings.noneYetBody,
                  textAlign: TextAlign.center,
                  style: TextStyle(fontSize: 13, color: palette.textSecondary, fontWeight: FontWeight.w600, height: 1.4),
                ),
              ] else if (progress == SearchProgress.searching || notified == null) ...[
                const AnimatedCarLoader(label: SearchProgressStrings.searching),
                const SizedBox(height: 6),
                Text(
                  SearchProgressStrings.searchingBody,
                  textAlign: TextAlign.center,
                  style: TextStyle(fontSize: 13, color: palette.textSecondary, fontWeight: FontWeight.w600),
                ),
              ] else ...[
                Row(
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: [
                    Container(
                      width: 36,
                      height: 36,
                      decoration: BoxDecoration(
                        color: AppColors.primary.withValues(alpha: 0.10),
                        shape: BoxShape.circle,
                      ),
                      child: Icon(Icons.near_me_rounded, color: AppColors.primary, size: 20),
                    ),
                    const SizedBox(width: 10),
                    Text(
                      SearchProgressStrings.notified(notified),
                      style: TextStyle(fontSize: 16, fontWeight: FontWeight.w900, color: palette.textPrimary),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                Text(
                  SearchProgressStrings.waitingForAccept,
                  textAlign: TextAlign.center,
                  style: TextStyle(fontSize: 13, color: palette.textSecondary, fontWeight: FontWeight.w600),
                ),
              ],
              if (flow.rideMessage != null) ...[
                const SizedBox(height: 12),
                Text(
                  flow.rideMessage!,
                  textAlign: TextAlign.center,
                  style: TextStyle(fontSize: 12, color: palette.textMuted),
                ),
              ],
            ],
          ),
        ),
        if (flow.rideId != null) ...[
          const SizedBox(height: 14),
          _RideIdChip(rideId: flow.rideId!),
        ],
        const SizedBox(height: 24),
        _WhatHappensNext(palette: palette),
      ],
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Scheduled waiting card (shown instead of pulse animation)
// ─────────────────────────────────────────────────────────────────────────────

class _ScheduledWaitCard extends StatelessWidget {
  const _ScheduledWaitCard({
    required this.scheduledTime,
    required this.flow,
  });

  final DateTime scheduledTime;
  final BookingFlowState flow;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final formatted =
        formatInZone(scheduledTime, 'EEE, dd MMM · hh:mm a');

    return Column(
      children: [
        Container(
          width: 88,
          height: 88,
          decoration: BoxDecoration(
            shape: BoxShape.circle,
            color: AppColors.primary.withValues(alpha: 0.10),
          ),
          child: Icon(
            Icons.calendar_month_rounded,
            color: AppColors.primary,
            size: 40,
          ),
        ),
        const SizedBox(height: 28),
        Container(
          width: double.infinity,
          padding: const EdgeInsets.all(20),
          decoration: BoxDecoration(
            color: palette.card,
            borderRadius: BorderRadius.circular(20),
            border: Border.all(color: palette.border),
          ),
          child: Column(
            children: [
              Text(
                'Ride scheduled!',
                textAlign: TextAlign.center,
                style: TextStyle(
                  fontSize: 18,
                  fontWeight: FontWeight.w900,
                  color: palette.textPrimary,
                ),
              ),
              const SizedBox(height: 8),
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 8),
                decoration: BoxDecoration(
                  color: AppColors.primary.withValues(alpha: 0.08),
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(Icons.access_time_rounded,
                        color: AppColors.primary, size: 16),
                    const SizedBox(width: 6),
                    Text(
                      formatted,
                      style: TextStyle(
                        fontSize: 14,
                        fontWeight: FontWeight.w800,
                        color: AppColors.primary,
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 12),
              Text(
                "Sit back — we'll find a driver closer to your departure time.",
                textAlign: TextAlign.center,
                style: TextStyle(
                  fontSize: 13,
                  color: palette.textSecondary,
                  fontWeight: FontWeight.w600,
                  height: 1.5,
                ),
              ),
              if (flow.rideMessage != null) ...[
                const SizedBox(height: 10),
                Text(
                  flow.rideMessage!,
                  textAlign: TextAlign.center,
                  style: TextStyle(fontSize: 12, color: palette.textMuted),
                ),
              ],
            ],
          ),
        ),
        if (flow.rideId != null) ...[
          const SizedBox(height: 14),
          _RideIdChip(rideId: flow.rideId!),
        ],
        const SizedBox(height: 24),
      ],
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Assigned state
// ─────────────────────────────────────────────────────────────────────────────

class _AssignedContent extends ConsumerWidget {
  const _AssignedContent({required this.assignment, required this.flow});

  final DriverAssignment assignment;
  final BookingFlowState flow;

  Future<void> _copyOtp(BuildContext context, String otp) async {
    await Clipboard.setData(ClipboardData(text: otp));
    if (!context.mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(content: Text('OTP copied')),
    );
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    return Column(
      children: [
        Container(
          width: double.infinity,
          padding: const EdgeInsets.all(20),
          decoration: BoxDecoration(
            color: palette.card,
            borderRadius: BorderRadius.circular(22),
            border: Border.all(color: palette.border),
          ),
          child: Column(
            children: [
              Row(
                children: [
                  _DriverAvatar(
                    photoUrl: assignment.driverPhotoUrl,
                    name: assignment.driverName,
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          assignment.driverName ?? 'Your driver',
                          style: TextStyle(
                            fontSize: 18,
                            fontWeight: FontWeight.w900,
                            color: palette.textPrimary,
                          ),
                        ),
                        if (assignment.driverRating != null) ...[
                          const SizedBox(height: 4),
                          _StarRating(rating: assignment.driverRating!),
                        ],
                        if (assignment.vehicleNumber != null) ...[
                          const SizedBox(height: 3),
                          Text(
                            assignment.vehicleNumber!,
                            style: TextStyle(
                              fontSize: 14,
                              fontWeight: FontWeight.w700,
                              color: palette.textSecondary,
                              letterSpacing: 1.2,
                            ),
                          ),
                        ],
                        if (assignment.vehicleType != null) ...[
                          const SizedBox(height: 2),
                          Text(
                            assignment.vehicleType!,
                            style: TextStyle(
                              fontSize: 12,
                              color: palette.textMuted,
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                        ],
                        Builder(builder: (_) {
                          final eta = _driverEta(
                            flow.driverLocation?.point,
                            flow.pickup?.point,
                          );
                          if (eta == null) return const SizedBox.shrink();
                          return Padding(
                            padding: const EdgeInsets.only(top: 6),
                            child: _EtaBadge(eta: eta),
                          );
                        }),
                      ],
                    ),
                  ),
                  Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      // Call/chat available while driver is on the way to / waiting at
                      // pickup — hidden once trip is STARTED (matches CallController's
                      // backend guard).
                      if (_driverEnRouteToPickup(flow.rideStatus)) ...[
                        GestureDetector(
                          onTap: () => startRideCall(context, ref, flow.rideId ?? ''),
                          child: Container(
                            padding: const EdgeInsets.all(10),
                            decoration: BoxDecoration(
                              color: AppColors.success.withValues(alpha: 0.12),
                              shape: BoxShape.circle,
                              border: Border.all(
                                  color: AppColors.success.withValues(alpha: 0.30)),
                            ),
                            child: Icon(Icons.call_rounded,
                                color: AppColors.success, size: 20),
                          ),
                        ),
                        const SizedBox(height: 6),
                      ],
                      if (_driverEnRouteToPickup(flow.rideStatus)) ...[
                        GestureDetector(
                          onTap: () async {
                            final userId = await ref
                                .read(secureStorageProvider)
                                .getUserId() ?? '';
                            if (!context.mounted) return;
                            final rideId = flow.rideId ?? '';
                            final driverName = Uri.encodeComponent(
                                assignment.driverName ?? 'Driver');
                            context.push(
                                '/chat/$rideId?userId=$userId&driverName=$driverName');
                          },
                          child: Container(
                            padding: const EdgeInsets.all(10),
                            decoration: BoxDecoration(
                              color: AppColors.primary.withValues(alpha: 0.12),
                              shape: BoxShape.circle,
                              border: Border.all(
                                  color:
                                      AppColors.primary.withValues(alpha: 0.30)),
                            ),
                            child: Icon(Icons.chat_bubble_outline_rounded,
                                color: AppColors.primary, size: 20),
                          ),
                        ),
                        const SizedBox(height: 6),
                      ],
                      Container(
                        padding: const EdgeInsets.all(10),
                        decoration: BoxDecoration(
                          color: AppColors.primary,
                          shape: BoxShape.circle,
                        ),
                        child: Icon(Icons.local_taxi_rounded,
                            color: AppColors.white, size: 20),
                      ),
                    ],
                  ),
                ],
              ),
              if (assignment.otp != null) ...[
                const SizedBox(height: 20),
                Container(
                  width: double.infinity,
                  padding: const EdgeInsets.symmetric(
                      horizontal: 20, vertical: 16),
                  decoration: BoxDecoration(
                    color: AppColors.primary.withValues(alpha: 0.06),
                    borderRadius: BorderRadius.circular(16),
                    border: Border.all(
                        color: AppColors.primary.withValues(alpha: 0.22)),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          Icon(Icons.lock_rounded,
                              color: AppColors.primary, size: 15),
                          const SizedBox(width: 6),
                          Text(
                            'SHARE THIS OTP WITH YOUR DRIVER',
                            style: TextStyle(
                              fontSize: 10,
                              fontWeight: FontWeight.w700,
                              color: palette.textMuted,
                              letterSpacing: 0.8,
                            ),
                          ),
                          const Spacer(),
                          IconButton(
                            tooltip: 'Copy OTP',
                            onPressed: () => _copyOtp(context, assignment.otp!),
                            icon: Icon(Icons.copy_rounded, size: 18),
                            color: AppColors.primary,
                          ),
                        ],
                      ),
                      const SizedBox(height: 6),
                      InkWell(
                        borderRadius: BorderRadius.circular(12),
                        onTap: () => _copyOtp(context, assignment.otp!),
                        child: Padding(
                          padding: const EdgeInsets.symmetric(vertical: 4),
                          child: Text(
                            assignment.otp!,
                            style: TextStyle(
                              fontSize: 36,
                              fontWeight: FontWeight.w900,
                              color: AppColors.primary,
                              letterSpacing: 8,
                            ),
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ],
          ),
        ),
        const SizedBox(height: 14),
        Container(
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            color: palette.card,
            borderRadius: BorderRadius.circular(18),
            border: Border.all(color: palette.border),
          ),
          child: Row(
            children: [
              Icon(Icons.receipt_long_rounded,
                  color: palette.primary, size: 20),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  'Ride #${flow.rideId ?? '-'}',
                  style: TextStyle(
                    fontWeight: FontWeight.w800,
                    color: palette.textPrimary,
                  ),
                ),
              ),
              if (flow.selectedTotal != null)
                Text(
                  '₹${flow.selectedTotal!.toStringAsFixed(0)}',
                  style: TextStyle(
                    fontWeight: FontWeight.w900,
                    fontSize: 16,
                    color: palette.textPrimary,
                  ),
                ),
            ],
          ),
        ),
        if (flow.rideStatus != null) ...[
          const SizedBox(height: 12),
          Align(
            alignment: Alignment.centerLeft,
            child: _StatusBadge(status: flow.rideStatus!),
          ),
        ],
        const SizedBox(height: 14),
        const _EmergencyContactBar(),
        if (flow.rideId != null && flow.rideId!.isNotEmpty) ...[
          const SizedBox(height: 12),
          NeedHelpWithRideButton(rideId: flow.rideId!),
        ],
      ],
    );
  }
}

// ── Driver avatar (photo or initials fallback) ────────────────────────────

class _DriverAvatar extends StatelessWidget {
  const _DriverAvatar({this.photoUrl, this.name});

  final String? photoUrl;
  final String? name;

  @override
  Widget build(BuildContext context) {
    if (photoUrl != null && photoUrl!.isNotEmpty) {
      return ClipOval(
        child: CachedNetworkImage(
          imageUrl: photoUrl!,
          width: 62,
          height: 62,
          fit: BoxFit.cover,
          errorWidget: (_, __, ___) => _PlaceholderAvatar(name: name),
          placeholder: (_, __) => _PlaceholderAvatar(name: name),
        ),
      );
    }
    return _PlaceholderAvatar(name: name);
  }
}

class _PlaceholderAvatar extends StatelessWidget {
  const _PlaceholderAvatar({this.name});
  final String? name;

  @override
  Widget build(BuildContext context) {
    final initials = (name ?? '?')
        .trim()
        .split(' ')
        .where((w) => w.isNotEmpty)
        .take(2)
        .map((w) => w[0].toUpperCase())
        .join();
    return Container(
      width: 62,
      height: 62,
      decoration: BoxDecoration(
        color: AppColors.primary.withValues(alpha: 0.12),
        shape: BoxShape.circle,
      ),
      child: Center(
        child: Text(
          initials,
          style: TextStyle(
            fontSize: 22,
            fontWeight: FontWeight.w900,
            color: AppColors.primary,
          ),
        ),
      ),
    );
  }
}

// ── Star rating row ────────────────────────────────────────────────────────

class _StarRating extends StatelessWidget {
  const _StarRating({required this.rating});
  final double rating;

  @override
  Widget build(BuildContext context) {
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        ...List.generate(5, (i) {
          final filled = i < rating.floor();
          final half = !filled && i < rating;
          return Icon(
            half ? Icons.star_half_rounded : Icons.star_rounded,
            size: 14,
            color: filled || half
                ? AppColors.uiFFFFC107
                : context.palette.border,
          );
        }),
        const SizedBox(width: 5),
        Text(
          rating.toStringAsFixed(1),
          style: TextStyle(
            fontSize: 12,
            fontWeight: FontWeight.w700,
            color: context.palette.textSecondary,
          ),
        ),
      ],
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Shared helpers
// ─────────────────────────────────────────────────────────────────────────────

class _RideIdChip extends StatelessWidget {
  const _RideIdChip({required this.rideId});

  final String rideId;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 8),
      decoration: BoxDecoration(
        color: context.palette.card,
        borderRadius: BorderRadius.circular(99),
        border: Border.all(color: context.palette.border),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(Icons.confirmation_number_outlined,
              size: 14, color: context.palette.textMuted),
          const SizedBox(width: 6),
          Text(
            'Ride #$rideId',
            style: TextStyle(
              fontSize: 12,
              fontWeight: FontWeight.w700,
              color: context.palette.textSecondary,
            ),
          ),
        ],
      ),
    );
  }
}

class _StatusBadge extends StatelessWidget {
  const _StatusBadge({required this.status});

  final String status;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 7),
      decoration: BoxDecoration(
        color: AppColors.success.withValues(alpha: 0.10),
        borderRadius: BorderRadius.circular(12),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(Icons.info_outline_rounded,
              size: 14, color: AppColors.success),
          const SizedBox(width: 6),
          Text(
            status.replaceAll('_', ' '),
            style: TextStyle(
              fontSize: 12,
              fontWeight: FontWeight.w700,
              color: AppColors.success,
            ),
          ),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// ETA helper — haversine distance in km
// ─────────────────────────────────────────────────────────────────────────────

double _haversineKm(LatLng a, LatLng b) {
  const r = 6371.0;
  final dLat = (b.latitude - a.latitude) * math.pi / 180;
  final dLng = (b.longitude - a.longitude) * math.pi / 180;
  final h = math.sin(dLat / 2) * math.sin(dLat / 2) +
      math.cos(a.latitude * math.pi / 180) *
          math.cos(b.latitude * math.pi / 180) *
          math.sin(dLng / 2) *
          math.sin(dLng / 2);
  return r * 2 * math.atan2(math.sqrt(h), math.sqrt(1 - h));
}

/// Returns a human-readable ETA string or null if coordinates unavailable.
String? _driverEta(LatLng? driverPoint, LatLng? pickupPoint) {
  if (driverPoint == null || pickupPoint == null) return null;
  final km = _haversineKm(driverPoint, pickupPoint);
  if (km < 0.05) return 'Arriving now';
  final mins = (km / 25.0 * 60).ceil(); // 25 km/h city average
  return '~$mins min away';
}

class _EtaBadge extends StatelessWidget {
  const _EtaBadge({required this.eta});
  final String eta;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
      decoration: BoxDecoration(
        color: AppColors.success.withValues(alpha: 0.10),
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: AppColors.success.withValues(alpha: 0.30)),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(Icons.directions_car_rounded,
              size: 13, color: AppColors.success),
          const SizedBox(width: 4),
          Text(
            eta,
            style: TextStyle(
              fontSize: 11,
              fontWeight: FontWeight.w700,
              color: AppColors.success,
            ),
          ),
        ],
      ),
    );
  }
}

// ── Emergency Contact Bar ─────────────────────────────────────────────────

class _EmergencyContactBar extends ConsumerStatefulWidget {
  const _EmergencyContactBar();

  @override
  ConsumerState<_EmergencyContactBar> createState() =>
      _EmergencyContactBarState();
}

class _EmergencyContactBarState extends ConsumerState<_EmergencyContactBar> {
  String? _contactName;
  String? _contactPhone;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final userId = await ref.read(secureStorageProvider).getUserId();
      if (userId == null || userId.isEmpty) return;
      final contact = await ref
          .read(bookingRepositoryProvider)
          .fetchEmergencyContact(userId);
      if (mounted) {
        setState(() {
          _contactName = contact.name;
          _contactPhone = contact.phone;
        });
      }
    } catch (_) {}
  }

  Future<void> _call() async {
    final phone = _contactPhone;
    if (phone == null || phone.isEmpty) return;
    // No canLaunchUrl gate: it reports false on Android 11+ without <queries> and on some devices even with them.
    await openExternalOrNotify(context, ref, Uri(scheme: 'tel', path: phone),
        failureMessage: LocateDriverStrings.callContactFailed);
  }

  @override
  Widget build(BuildContext context) {
    if (_contactPhone == null || _contactPhone!.isEmpty) {
      return const SizedBox.shrink();
    }
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      decoration: BoxDecoration(
        color: AppColors.uiFFFFF8E1,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: AppColors.uiFFFFD54F),
      ),
      child: Row(
        children: [
          Container(
            width: 36,
            height: 36,
            decoration: BoxDecoration(
              color: AppColors.uiFFFF8F00.withValues(alpha: 0.12),
              shape: BoxShape.circle,
            ),
            child: Icon(Icons.emergency_rounded,
                color: AppColors.uiFFFF8F00, size: 18),
          ),
          const SizedBox(width: 10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(
                  'Emergency contact',
                  style: TextStyle(
                    fontSize: 11,
                    fontWeight: FontWeight.w700,
                    color: palette.textMuted,
                    letterSpacing: 0.4,
                  ),
                ),
                const SizedBox(height: 1),
                Text(
                  _contactName ?? _contactPhone!,
                  style: TextStyle(
                    fontSize: 14,
                    fontWeight: FontWeight.w800,
                    color: AppColors.uiFFE65100,
                  ),
                ),
              ],
            ),
          ),
          GestureDetector(
            onTap: _call,
            child: Container(
              padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 8),
              decoration: BoxDecoration(
                color: AppColors.uiFFFF8F00,
                borderRadius: BorderRadius.circular(10),
              ),
              child: const Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Icon(Icons.call_rounded, color: AppColors.white, size: 15),
                  SizedBox(width: 5),
                  Text(
                    'Call',
                    style: TextStyle(
                      color: AppColors.white,
                      fontWeight: FontWeight.w800,
                      fontSize: 13,
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────

class _WhatHappensNext extends StatelessWidget {
  const _WhatHappensNext({required this.palette});

  final AppPalette palette;

  static const _steps = [
    (Icons.notifications_active_rounded,
        'You\'ll be notified when a driver accepts'),
    (Icons.local_taxi_rounded, 'Driver will arrive at your pickup point'),
    (Icons.lock_rounded, 'Share OTP with driver to start the ride'),
  ];

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'WHAT HAPPENS NEXT',
            style: TextStyle(
              fontSize: 10,
              fontWeight: FontWeight.w700,
              color: palette.textMuted,
              letterSpacing: 0.8,
            ),
          ),
          const SizedBox(height: 14),
          for (final (icon, text) in _steps) ...[
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Container(
                  width: 28,
                  height: 28,
                  decoration: BoxDecoration(
                    color: AppColors.primary.withValues(alpha: 0.08),
                    shape: BoxShape.circle,
                  ),
                  child: Icon(icon, size: 14, color: AppColors.primary),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: Padding(
                    padding: const EdgeInsets.only(top: 4),
                    child: Text(
                      text,
                      style: TextStyle(
                        fontSize: 13,
                        color: palette.textSecondary,
                        fontWeight: FontWeight.w600,
                        height: 1.4,
                      ),
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 10),
          ],
        ],
      ),
    );
  }
}
