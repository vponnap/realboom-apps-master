import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/constants/app_constants.dart';
import '../../../../core/theme/app_theme.dart';
import '../../cab_booking_constants.dart';
import '../../domain/early_drop.dart';
import '../../providers/booking_flow_provider.dart';
import '../fare_format.dart';

/// Remaining answer time as `m:ss`.
String formatCountdown(Duration left) {
  final minutes = left.inMinutes;
  final seconds = left.inSeconds.remainder(60).toString().padLeft(2, '0');
  return '$minutes:$seconds';
}

/// Wraps a ride screen: while the ride is EARLY_DROP_REQUESTED it opens the
/// [EarlyDropSheet] and re-reads the ride every
/// [EarlyDropConfig.pollInterval] (a lost frame never blocks the answer).
/// When a request is declined (by the customer or by the timeout) it says the
/// trip goes on.
class EarlyDropListener extends ConsumerStatefulWidget {
  const EarlyDropListener({super.key, required this.child, this.now = DateTime.now});

  final Widget child;
  final DateTime Function() now;

  @override
  ConsumerState<EarlyDropListener> createState() => _EarlyDropListenerState();
}

class _EarlyDropListenerState extends ConsumerState<EarlyDropListener> {
  Timer? _poll;
  bool _sheetOpen = false;

  @override
  void initState() {
    super.initState();
    if (ref.read(bookingFlowProvider).awaitingEarlyDropAnswer) {
      WidgetsBinding.instance.addPostFrameCallback((_) => _onRequested());
    }
  }

  @override
  void dispose() {
    _poll?.cancel();
    super.dispose();
  }

  void _onRequested() {
    if (!mounted) return;
    _poll ??= Timer.periodic(EarlyDropConfig.pollInterval, (_) => unawaited(_refresh()));
    if (_sheetOpen) return;
    _sheetOpen = true;
    showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      isDismissible: false,
      enableDrag: false,
      backgroundColor: AppColors.transparent,
      builder: (_) => EarlyDropSheet(now: widget.now),
    ).whenComplete(() => _sheetOpen = false);
  }

  Future<void> _refresh() async {
    try {
      await ref.read(bookingFlowProvider.notifier).refreshRideStatus();
    } catch (_) {
      // The next tick retries.
    }
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(bookingFlowProvider.select((s) => s.rideStatus), (previous, next) {
      if (next == RideStatuses.earlyDropRequested) {
        if (previous != next) _onRequested();
        return;
      }
      _poll?.cancel();
      _poll = null;
      if (previous == RideStatuses.earlyDropRequested && next == RideStatuses.rideStarted) {
        ScaffoldMessenger.maybeOf(context)
            ?.showSnackBar(const SnackBar(content: Text(EarlyDropStrings.declinedNotice)));
      }
    });
    return widget.child;
  }
}

/// "Your driver wants to end the trip here": the fare (the original
/// estimate), a countdown to the answer deadline and Accept / Decline. Closes
/// itself as soon as the ride is no longer waiting for the answer.
class EarlyDropSheet extends ConsumerStatefulWidget {
  const EarlyDropSheet({super.key, this.now = DateTime.now});

  final DateTime Function() now;

  @override
  ConsumerState<EarlyDropSheet> createState() => _EarlyDropSheetState();
}

class _EarlyDropSheetState extends ConsumerState<EarlyDropSheet> {
  Timer? _ticker;
  bool _busy = false;
  bool _closed = false;
  String? _error;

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

  void _close() {
    if (_closed || !mounted) return;
    _closed = true;
    Navigator.of(context).pop();
  }

  Future<void> _answer({required bool accept}) async {
    if (_busy) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    final messenger = ScaffoldMessenger.maybeOf(context);
    final notifier = ref.read(bookingFlowProvider.notifier);
    try {
      final result = accept ? await notifier.acceptEarlyDrop() : await notifier.declineEarlyDrop();
      if (result == EarlyDropAnswerResult.alreadyDecided) {
        messenger?.showSnackBar(const SnackBar(content: Text(EarlyDropStrings.alreadyDecided)));
      }
      if (!ref.read(bookingFlowProvider).awaitingEarlyDropAnswer) _close();
    } catch (_) {
      if (mounted) {
        setState(() => _error = accept ? EarlyDropStrings.acceptFailed : EarlyDropStrings.declineFailed);
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(bookingFlowProvider.select((s) => s.rideStatus), (_, next) {
      if (next != RideStatuses.earlyDropRequested) _close();
    });
    final request = ref.watch(bookingFlowProvider.select((s) => s.earlyDrop));
    final estimate = ref.watch(bookingFlowProvider.select((s) => s.selectedFare));
    final fare = request?.fare?.value ?? estimate;
    final left = request?.remaining(widget.now());
    final palette = context.palette;

    return SafeArea(
      top: false,
      child: Container(
        padding: const EdgeInsets.fromLTRB(24, 14, 24, 24),
        decoration: BoxDecoration(
          color: palette.card,
          borderRadius: const BorderRadius.vertical(top: Radius.circular(28)),
        ),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Center(
              child: Container(
                width: 42,
                height: 4,
                decoration: BoxDecoration(color: palette.border, borderRadius: BorderRadius.circular(4)),
              ),
            ),
            const SizedBox(height: 20),
            Icon(Icons.wrong_location_rounded, size: 44, color: palette.warning),
            const SizedBox(height: 12),
            Text(
              EarlyDropStrings.title,
              textAlign: TextAlign.center,
              style: TextStyle(fontSize: 19, fontWeight: FontWeight.w900, color: palette.textPrimary),
            ),
            const SizedBox(height: 8),
            Text(
              EarlyDropStrings.body,
              textAlign: TextAlign.center,
              style: TextStyle(fontSize: 13, color: palette.textSecondary, height: 1.4),
            ),
            const SizedBox(height: 16),
            Text(
              fare == null ? EarlyDropStrings.fareUnknown : EarlyDropStrings.fare(formatFare(fare)),
              textAlign: TextAlign.center,
              style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800, color: palette.textPrimary),
            ),
            if (left != null) ...[
              const SizedBox(height: 6),
              Text(
                left == Duration.zero
                    ? EarlyDropStrings.expired
                    : EarlyDropStrings.countdown(formatCountdown(left)),
                textAlign: TextAlign.center,
                style: TextStyle(fontSize: 13, fontWeight: FontWeight.w700, color: palette.warning),
              ),
            ],
            if (_error != null) ...[
              const SizedBox(height: 10),
              Text(
                _error!,
                textAlign: TextAlign.center,
                style: TextStyle(fontSize: 13, color: palette.error),
              ),
            ],
            const SizedBox(height: 20),
            FilledButton(
              onPressed: _busy ? null : () => _answer(accept: true),
              child: const Text(EarlyDropStrings.accept),
            ),
            const SizedBox(height: 10),
            OutlinedButton(
              onPressed: _busy ? null : () => _answer(accept: false),
              child: const Text(EarlyDropStrings.decline),
            ),
          ],
        ),
      ),
    );
  }
}
