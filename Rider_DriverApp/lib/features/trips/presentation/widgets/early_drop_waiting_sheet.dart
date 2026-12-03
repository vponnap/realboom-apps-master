import 'package:flutter/material.dart';

import '../../../../core/theme/app_theme.dart';
import '../early_drop_controller.dart';
import '../trip_action_strings.dart';

/// Shows the "waiting for the customer" sheet until [controller] reaches a
/// decision, then closes it and answers that final state. The sheet cannot be
/// dismissed: the server (customer or its timeout sweep) always decides.
Future<EarlyDropState> showEarlyDropWaitingSheet(
  BuildContext context,
  EarlyDropController controller,
) async {
  final result = await showModalBottomSheet<EarlyDropState>(
    context: context,
    isDismissible: false,
    enableDrag: false,
    builder: (_) => EarlyDropWaitingSheet(controller: controller),
  );
  return result ?? controller.current;
}

class EarlyDropWaitingSheet extends StatefulWidget {
  const EarlyDropWaitingSheet({super.key, required this.controller});

  final EarlyDropController controller;

  @override
  State<EarlyDropWaitingSheet> createState() => _EarlyDropWaitingSheetState();
}

class _EarlyDropWaitingSheetState extends State<EarlyDropWaitingSheet> {
  late EarlyDropState _state;
  void Function()? _removeListener;
  bool _closed = false;

  @override
  void initState() {
    super.initState();
    _state = widget.controller.current;
    _removeListener = widget.controller.addListener(_onState, fireImmediately: false);
    if (_state.isFinal) WidgetsBinding.instance.addPostFrameCallback((_) => _close(_state));
  }

  void _onState(EarlyDropState next) {
    if (!mounted) return;
    setState(() => _state = next);
    if (next.isFinal) _close(next);
  }

  void _close(EarlyDropState finalState) {
    if (_closed || !mounted) return;
    _closed = true;
    Navigator.of(context).pop(finalState);
  }

  @override
  void dispose() {
    _removeListener?.call();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final remaining = _state.remaining;
    final String timeText;
    if (remaining == null) {
      timeText = '';
    } else if (_state.timeIsUp) {
      timeText = TripActionStrings.earlyDropCheckingResult;
    } else {
      timeText = TripActionStrings.earlyDropCountdown(remaining.inSeconds);
    }
    return PopScope(
      canPop: false,
      child: SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(20, 20, 20, 24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const SizedBox(width: 40, height: 40, child: CircularProgressIndicator()),
              const SizedBox(height: 16),
              Text(TripActionStrings.earlyDropWaitingTitle, style: Theme.of(context).textTheme.titleMedium),
              const SizedBox(height: 6),
              Text(
                TripActionStrings.earlyDropWaitingBody,
                textAlign: TextAlign.center,
                style: TextStyle(color: palette.textSecondary),
              ),
              if (timeText.isNotEmpty) ...[
                const SizedBox(height: 12),
                Text(
                  timeText,
                  key: const ValueKey('early-drop-countdown'),
                  style: TextStyle(color: palette.primary, fontWeight: FontWeight.w800),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}
