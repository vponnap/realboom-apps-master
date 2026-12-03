import 'package:flutter/material.dart';

import '../../../../core/theme/app_theme.dart';
import '../../domain/trip_action_constants.dart';
import '../trip_action_strings.dart';

/// Which point the driver is checking in at.
enum TripTarget { pickup, drop }

/// The reason (and note) the driver picked.
class LocationOverride {
  const LocationOverride(this.reason, {this.note});

  final String reason;
  final String? note;
}

/// Asks the driver why there is no usable position. Null when cancelled.
/// [serverAsked] changes the explanation when the server, not the device,
/// reported the missing position (RIDE_LOCATION_REQUIRED).
Future<LocationOverride?> showLocationReasonPicker(
  BuildContext context, {
  required TripTarget target,
  bool serverAsked = false,
}) {
  return showModalBottomSheet<LocationOverride>(
    context: context,
    isScrollControlled: true,
    builder: (_) => LocationReasonSheet(target: target, serverAsked: serverAsked),
  );
}

class LocationReasonSheet extends StatefulWidget {
  const LocationReasonSheet({super.key, required this.target, this.serverAsked = false});

  final TripTarget target;
  final bool serverAsked;

  @override
  State<LocationReasonSheet> createState() => _LocationReasonSheetState();
}

class _LocationReasonSheetState extends State<LocationReasonSheet> {
  final _noteController = TextEditingController();
  String _reason = LocationOverrideReasons.gpsUnavailable;
  String? _noteError;

  List<(String, String)> get _options => [
        (LocationOverrideReasons.gpsUnavailable, TripActionStrings.reasonGpsUnavailable),
        widget.target == TripTarget.pickup
            ? (LocationOverrideReasons.pickupPinWrong, TripActionStrings.reasonPickupPinWrong)
            : (LocationOverrideReasons.dropPinWrong, TripActionStrings.reasonDropPinWrong),
        (LocationOverrideReasons.other, TripActionStrings.reasonOther),
      ];

  @override
  void dispose() {
    _noteController.dispose();
    super.dispose();
  }

  void _submit() {
    final note = _noteController.text.trim();
    if (_reason == LocationOverrideReasons.other && note.isEmpty) {
      setState(() => _noteError = TripActionStrings.reasonNoteRequired);
      return;
    }
    Navigator.of(context).pop(LocationOverride(_reason, note: note.isEmpty ? null : note));
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Padding(
      padding: EdgeInsets.fromLTRB(16, 16, 16, 16 + MediaQuery.of(context).viewInsets.bottom),
      child: SafeArea(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(TripActionStrings.reasonTitle, style: Theme.of(context).textTheme.titleMedium),
            const SizedBox(height: 6),
            Text(
              widget.serverAsked ? TripActionStrings.reasonServerBody : TripActionStrings.reasonBody,
              style: TextStyle(color: palette.textSecondary),
            ),
            const SizedBox(height: 8),
            for (final option in _options)
              ListTile(
                key: ValueKey('reason-${option.$1}'),
                contentPadding: EdgeInsets.zero,
                leading: Icon(
                  _reason == option.$1 ? Icons.radio_button_checked : Icons.radio_button_unchecked,
                  color: palette.primary,
                ),
                title: Text(option.$2),
                onTap: () => setState(() {
                  _reason = option.$1;
                  _noteError = null;
                }),
              ),
            if (_reason == LocationOverrideReasons.other)
              TextField(
                key: const ValueKey('reason-note'),
                controller: _noteController,
                maxLength: TripActionConfig.overrideNoteMaxLength,
                decoration: InputDecoration(
                  hintText: TripActionStrings.reasonNoteHint,
                  errorText: _noteError,
                ),
              ),
            const SizedBox(height: 8),
            Row(
              children: [
                Expanded(
                  child: OutlinedButton(
                    onPressed: () => Navigator.of(context).pop(),
                    child: const Text(TripActionStrings.cancel),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: FilledButton(
                    onPressed: _submit,
                    child: const Text(TripActionStrings.reasonContinue),
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
