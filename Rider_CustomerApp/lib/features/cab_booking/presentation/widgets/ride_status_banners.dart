import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/constants/app_constants.dart';
import '../../../../core/theme/app_theme.dart';
import '../../cab_booking_constants.dart';
import '../../domain/ride_waiting.dart';
import '../../providers/booking_flow_provider.dart';
import '../fare_format.dart';
import 'early_drop_sheet.dart' show formatCountdown;

/// Statuses in which the driver is still on the way to the pickup (the nearby banner applies).
const Set<String> _beforePickup = {
  RideStatuses.driverAssigned,
  RideStatuses.driverAccepted,
  RideStatuses.driverArriving,
};

/// The waiting line for [waiting] at [now]: the free time left, then the
/// charge accruing per started minute (F2).
String waitingStatusText(RideWaiting waiting, DateTime now) {
  final snapshot = waiting.at(now);
  if (snapshot.inFreeWindow) return WaitingStrings.freeWaitingLeft(formatCountdown(snapshot.freeLeft));
  final rate = waiting.ratePerMin;
  return WaitingStrings.charging(rate == null ? null : formatFare(rate), snapshot.chargedMinutes);
}

/// "Your driver is nearby (X m)" while the driver is still on the way and the
/// DRIVER_NEARBY frame / push has arrived (F1).
class DriverNearbyBanner extends ConsumerWidget {
  const DriverNearbyBanner({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final meters = ref.watch(bookingFlowProvider.select((s) => s.driverNearbyMeters));
    final status = ref.watch(bookingFlowProvider.select((s) => s.rideStatus));
    if (meters == null || !_beforePickup.contains(status)) return const SizedBox.shrink();
    final palette = context.palette;
    return _Banner(
      key: const ValueKey('driver-nearby-banner'),
      icon: Icons.near_me_rounded,
      color: palette.success,
      title: DriverNearbyStrings.banner(meters),
    );
  }
}

/// "Driver has arrived" with a live countdown of the free waiting time, then
/// "Waiting charges: ₹rate/min, N min so far" (F2), while the driver waits at
/// the pickup.
class WaitingTimerBanner extends ConsumerStatefulWidget {
  const WaitingTimerBanner({super.key, this.now = DateTime.now});

  final DateTime Function() now;

  @override
  ConsumerState<WaitingTimerBanner> createState() => _WaitingTimerBannerState();
}

class _WaitingTimerBannerState extends ConsumerState<WaitingTimerBanner> {
  Timer? _ticker;

  @override
  void initState() {
    super.initState();
    _ticker = Timer.periodic(const Duration(seconds: 1), (_) {
      if (mounted) setState(() {});
    });
  }

  @override
  void dispose() {
    _ticker?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final status = ref.watch(bookingFlowProvider.select((s) => s.rideStatus));
    final waiting = ref.watch(bookingFlowProvider.select((s) => s.waiting));
    if (status != RideStatuses.driverAtPickup) return const SizedBox.shrink();
    final palette = context.palette;
    final charging = waiting != null && !waiting.at(widget.now()).inFreeWindow;
    return _Banner(
      key: const ValueKey('waiting-timer-banner'),
      icon: Icons.hourglass_bottom_rounded,
      color: charging ? palette.warning : palette.primary,
      title: WaitingStrings.driverArrived,
      subtitle: waiting == null ? null : waitingStatusText(waiting, widget.now()),
    );
  }
}

class _Banner extends StatelessWidget {
  const _Banner({super.key, required this.icon, required this.color, required this.title, this.subtitle});

  final IconData icon;
  final Color color;
  final String title;
  final String? subtitle;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      margin: const EdgeInsets.only(bottom: 12),
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: color.withValues(alpha: 0.5)),
      ),
      child: Row(
        children: [
          Icon(icon, color: color),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(title, style: TextStyle(fontWeight: FontWeight.w800, color: palette.textPrimary)),
                if (subtitle != null) ...[
                  const SizedBox(height: 2),
                  Text(subtitle!, style: TextStyle(fontSize: 13, color: palette.textSecondary)),
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }
}

/// The dispute state on the ride summary (F3): under review, or the outcome and final fare.
class RideDisputeBanner extends ConsumerWidget {
  const RideDisputeBanner({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final dispute = ref.watch(bookingFlowProvider.select((s) => s.dispute));
    if (dispute == null) return const SizedBox.shrink();
    final palette = context.palette;
    if (dispute.isOpen) {
      return _Banner(
        key: const ValueKey('dispute-open-banner'),
        icon: Icons.support_agent_rounded,
        color: palette.warning,
        title: RideDisputeStrings.openTitle,
        subtitle: RideDisputeStrings.openBody,
      );
    }
    final fare = dispute.finalFare?.value ?? ref.watch(bookingFlowProvider.select((s) => s.finalAmount));
    return _Banner(
      key: const ValueKey('dispute-resolved-banner'),
      icon: Icons.verified_rounded,
      color: palette.success,
      title: RideDisputeStrings.resolvedTitle,
      subtitle: [
        RideDisputeStrings.outcome(dispute.status),
        if (fare != null) RideDisputeStrings.finalFare(formatFare(fare)),
      ].join(' '),
    );
  }
}
