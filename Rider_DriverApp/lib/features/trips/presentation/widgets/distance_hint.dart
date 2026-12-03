import 'package:flutter/material.dart';

import '../../../../core/theme/app_theme.dart';
import '../../domain/trip_action_constants.dart';
import '../trip_action_strings.dart';
import 'location_reason_picker.dart';

/// "You are 350 m from the pickup" from the device GPS. Green inside the
/// display radius (a hint only: the server's per-city radius decides).
class DistanceHint extends StatelessWidget {
  const DistanceHint({super.key, required this.meters, required this.target});

  /// Null while the position is unknown.
  final double? meters;
  final TripTarget target;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final m = meters;
    final inside = m != null && m <= TripActionConfig.displayRadiusMeters;
    final String text;
    if (m == null) {
      text = TripActionStrings.distanceUnknown;
    } else if (inside) {
      text = target == TripTarget.pickup ? TripActionStrings.nearPickup : TripActionStrings.nearDrop;
    } else {
      text = target == TripTarget.pickup ? TripActionStrings.fromPickup(m) : TripActionStrings.fromDrop(m);
    }
    final color = m == null ? palette.textSecondary : (inside ? palette.success : palette.warning);
    return Container(
      key: const ValueKey('distance-hint'),
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.10),
        borderRadius: BorderRadius.circular(10),
      ),
      child: Row(
        children: [
          Icon(m == null ? Icons.gps_not_fixed : Icons.near_me_rounded, size: 16, color: color),
          const SizedBox(width: 8),
          Expanded(
            child: Text(text, style: TextStyle(color: color, fontWeight: FontWeight.w700, fontSize: 12)),
          ),
        ],
      ),
    );
  }
}
