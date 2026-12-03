import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/models/money.dart';
import '../../../../core/socket/driver_socket_service.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../dashboard/data/dashboard_repository.dart';
import '../../domain/trip_action_constants.dart';
import '../../domain/waiting_charge.dart';
import '../trip_action_strings.dart';

/// Waiting at the pickup after "Arrived" (F2): the free waiting countdown, then the accruing waiting charge. Reads the
/// arrival time, free minutes and rate from the ride (GET /rides/{id}) and keeps them current from the ride's
/// `DRIVER_AT_PICKUP` / `DRIVER_ARRIVED` / `WAITING_CHARGE_STARTED` frames. Shows nothing until the arrival time is known.
class WaitingAtPickupSection extends ConsumerStatefulWidget {
  const WaitingAtPickupSection({super.key, required this.rideId, this.initial, this.now});

  final String rideId;
  final WaitingInfo? initial;

  /// For tests.
  final DateTime Function()? now;

  @override
  ConsumerState<WaitingAtPickupSection> createState() => _WaitingAtPickupSectionState();
}

class _WaitingAtPickupSectionState extends ConsumerState<WaitingAtPickupSection> {
  WaitingInfo? _waiting;
  StreamSubscription<Map<String, dynamic>>? _eventSub;
  Timer? _ticker;

  DateTime _now() => (widget.now ?? DateTime.now)().toUtc();

  @override
  void initState() {
    super.initState();
    _waiting = widget.initial;
    _eventSub = ref.read(driverSocketProvider.notifier).rideEvents.listen(_onEvent);
    _ticker = Timer.periodic(TripActionConfig.countdownTick, (_) {
      if (mounted && _waiting != null) setState(() {});
    });
    unawaited(_load());
  }

  @override
  void dispose() {
    _eventSub?.cancel();
    _ticker?.cancel();
    super.dispose();
  }

  Future<void> _load() async {
    try {
      final ride = await ref.read(dashboardRepositoryProvider).fetchRide(widget.rideId);
      final waiting = ride?.waiting;
      if (mounted && waiting != null) setState(() => _waiting = waiting);
    } catch (_) {
      // The ride's frames still fill it in; nothing is shown until then.
    }
  }

  void _onEvent(Map<String, dynamic> event) {
    final rideId = event['rideId']?.toString();
    if (rideId != null && rideId.isNotEmpty && rideId != widget.rideId) return;
    if (!WaitingEvents.all.contains(event['event']?.toString())) return;
    final current = _waiting;
    final next = current == null ? WaitingInfo.fromMap(event) : current.merge(event);
    if (mounted && next != null) setState(() => _waiting = next);
  }

  @override
  Widget build(BuildContext context) {
    final waiting = _waiting;
    if (waiting == null) return const SizedBox.shrink();
    final palette = context.palette;
    final now = _now();
    final left = waiting.freeRemaining(now);
    final minutes = waiting.chargeableMinutes(now);
    final rate = waiting.ratePerMin;
    final charging = left == Duration.zero && minutes > 0;
    final String headline;
    String? detail;
    if (!charging) {
      headline = TripActionStrings.freeWaitingLeft(left);
    } else if (rate != null) {
      headline = TripActionStrings.waitingCharge(_money(rate), minutes);
      detail = TripActionStrings.waitingChargeSoFar(rate.withValue(WaitingChargeMath.charge(minutes, rate.amount)).format());
    } else {
      headline = TripActionStrings.waitingChargeNoRate(minutes);
    }
    final color = charging ? palette.warning : palette.success;
    return Container(
      key: const ValueKey('waiting-at-pickup'),
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.10),
        borderRadius: BorderRadius.circular(10),
      ),
      child: Row(
        children: [
          Icon(Icons.timer_outlined, size: 18, color: color),
          const SizedBox(width: 8),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(TripActionStrings.waitingTitle,
                    style: TextStyle(color: palette.textSecondary, fontSize: 11, fontWeight: FontWeight.w600)),
                Text(headline, style: TextStyle(color: color, fontWeight: FontWeight.w800, fontSize: 13)),
                if (detail != null)
                  Text(detail, style: TextStyle(color: palette.textSecondary, fontSize: 11)),
              ],
            ),
          ),
        ],
      ),
    );
  }

  /// "2" for a whole rupee rate, "1.50" otherwise.
  /// A whole rate without decimals (`₹2`), otherwise with the currency's decimals.
  static String _money(Money rate) =>
      rate.format(decimalDigits: rate.value == rate.value.roundToDouble() ? 0 : null);
}
