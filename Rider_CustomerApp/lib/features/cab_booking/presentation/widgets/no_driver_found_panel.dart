import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../cab_booking_constants.dart';
import '../../data/booking_repository.dart';
import '../../providers/booking_flow_provider.dart';

/// Shown when a driver search ended without a driver (NO_DRIVER from the frame, the push or the ride re-read, or the
/// app's own give-up): "Unable to book your ride" with **Try again** (books the same pickup, drop and vehicle again)
/// and **Cancel** (back home). Never leaves the customer on a spinner.
class NoDriverFoundPanel extends ConsumerStatefulWidget {
  const NoDriverFoundPanel({super.key, required this.onRebooked, required this.onCancelled});

  /// The trip was booked again under [rideId] (the screen subscribes to its updates and keeps searching).
  final void Function(String rideId) onRebooked;

  /// The customer gave up; the ride state is already cleared (the screen goes home).
  final VoidCallback onCancelled;

  @override
  ConsumerState<NoDriverFoundPanel> createState() => _NoDriverFoundPanelState();
}

class _NoDriverFoundPanelState extends ConsumerState<NoDriverFoundPanel> {
  bool _busy = false;
  String? _error;

  Future<void> _tryAgain() async {
    if (_busy) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    final userId = await ref.read(secureStorageProvider).getUserId();
    if (!mounted) return;
    if (userId == null || userId.isEmpty) {
      setState(() {
        _busy = false;
        _error = SearchingStrings.retryFailed;
      });
      return;
    }
    try {
      final rideId = await ref.read(bookingFlowProvider.notifier).retryBooking(userId);
      if (!mounted) return;
      setState(() => _busy = false);
      widget.onRebooked(rideId);
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _busy = false;
        _error = SearchingStrings.retryFailed;
      });
    }
  }

  Future<void> _cancel() async {
    if (_busy) return;
    final flow = ref.read(bookingFlowProvider);
    final rideId = flow.rideId;
    // The app gave up but the server still lists the search: end it, best effort (its own timeout ends it anyway).
    if (flow.isSearching && rideId != null && rideId.isNotEmpty) {
      setState(() => _busy = true);
      final userId = await ref.read(secureStorageProvider).getUserId() ?? '';
      try {
        await ref.read(bookingRepositoryProvider).cancelRide(
              rideId: rideId,
              userId: userId,
              reason: SearchingStrings.giveUpCancelReason,
            );
      } catch (_) {
        // Going home anyway.
      }
      if (!mounted) return;
      setState(() => _busy = false);
    }
    ref.read(bookingFlowProvider.notifier).clearEndedSearch();
    widget.onCancelled();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(22),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        children: [
          Container(
            width: 72,
            height: 72,
            decoration: BoxDecoration(color: AppColors.error.withValues(alpha: 0.10), shape: BoxShape.circle),
            child: Icon(Icons.search_off_rounded, color: AppColors.error, size: 36),
          ),
          const SizedBox(height: 16),
          Text(
            SearchingStrings.noDriverTitle,
            textAlign: TextAlign.center,
            style: TextStyle(fontSize: 19, fontWeight: FontWeight.w900, color: palette.textPrimary),
          ),
          const SizedBox(height: 8),
          Text(
            SearchingStrings.noDriverBody,
            textAlign: TextAlign.center,
            style: TextStyle(fontSize: 14, height: 1.4, fontWeight: FontWeight.w600, color: palette.textSecondary),
          ),
          if (_error != null) ...[
            const SizedBox(height: 12),
            Text(
              _error!,
              textAlign: TextAlign.center,
              style: TextStyle(fontSize: 13, fontWeight: FontWeight.w700, color: AppColors.error),
            ),
          ],
          const SizedBox(height: 20),
          SizedBox(
            width: double.infinity,
            child: FilledButton.icon(
              onPressed: _busy ? null : () => unawaited(_tryAgain()),
              icon: _busy
                  ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2))
                  : const Icon(Icons.refresh_rounded),
              label: Text(_busy ? SearchingStrings.retrying : SearchingStrings.tryAgain),
            ),
          ),
          const SizedBox(height: 10),
          SizedBox(
            width: double.infinity,
            child: OutlinedButton(
              onPressed: _busy ? null : () => unawaited(_cancel()),
              child: const Text(SearchingStrings.cancel),
            ),
          ),
        ],
      ),
    );
  }
}

/// "Searching for 01:05": the time since [startedAt], refreshed every second. Nothing when [startedAt] is null.
class SearchElapsedText extends StatefulWidget {
  const SearchElapsedText({super.key, required this.startedAt});

  final DateTime? startedAt;

  @override
  State<SearchElapsedText> createState() => _SearchElapsedTextState();
}

class _SearchElapsedTextState extends State<SearchElapsedText> {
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
    final startedAt = widget.startedAt;
    if (startedAt == null) return const SizedBox.shrink();
    final palette = context.palette;
    return Column(
      children: [
        Text(
          SearchingStrings.searchingFor(DateTime.now().difference(startedAt)),
          textAlign: TextAlign.center,
          style: TextStyle(fontSize: 15, fontWeight: FontWeight.w900, color: palette.textPrimary),
        ),
        const SizedBox(height: 4),
        Text(
          SearchingStrings.usuallyTakes,
          textAlign: TextAlign.center,
          style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: palette.textMuted),
        ),
      ],
    );
  }
}
