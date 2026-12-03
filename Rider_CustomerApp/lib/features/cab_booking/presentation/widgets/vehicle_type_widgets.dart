import 'package:flutter/material.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/vehicle_asset.dart';
import '../../domain/vehicle_type_info.dart';
import '../../vehicle_type_constants.dart';

/// "4 seats" with a person icon, under a vehicle's name.
class SeatCapacity extends StatelessWidget {
  const SeatCapacity({super.key, required this.capacity, required this.code});

  final int capacity;
  final String code;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Row(
      key: ValueKey('vehicle-seats-$code'),
      mainAxisSize: MainAxisSize.min,
      children: [
        Icon(Icons.person_rounded, size: 14, color: palette.textSecondary),
        const SizedBox(width: 2),
        Text(VehicleTypeStrings.seats(capacity), style: TextStyle(color: palette.textSecondary, fontSize: 12)),
      ],
    );
  }
}

/// A small sheet about one vehicle type: picture, name, seats, air conditioning and the description when there is one.
Future<void> showVehicleDetails(BuildContext context, VehicleTypeInfo info) {
  return showModalBottomSheet<void>(
    context: context,
    showDragHandle: true,
    builder: (sheetContext) => VehicleDetailsSheet(info: info),
  );
}

class VehicleDetailsSheet extends StatelessWidget {
  const VehicleDetailsSheet({super.key, required this.info});

  final VehicleTypeInfo info;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return SafeArea(
      child: Padding(
        key: ValueKey('vehicle-details-${info.code}'),
        padding: const EdgeInsets.fromLTRB(20, 0, 20, 16),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                VehicleAsset(vehicleType: info.code, width: 72, height: 56, borderRadius: BorderRadius.circular(12)),
                const SizedBox(width: 14),
                Expanded(
                  child: Text(info.name,
                      style: TextStyle(color: palette.textPrimary, fontSize: 20, fontWeight: FontWeight.w800)),
                ),
              ],
            ),
            const SizedBox(height: 16),
            if (info.passengerCapacity > 0)
              _Fact(
                icon: Icons.event_seat_rounded,
                text: '${VehicleTypeStrings.capacityHeading}: ${VehicleTypeStrings.upToPassengers(info.passengerCapacity)}',
              ),
            if (info.airConditioned) const _Fact(icon: Icons.ac_unit_rounded, text: VehicleTypeStrings.airConditioned),
            if (info.description != null) ...[
              const SizedBox(height: 8),
              Text(info.description!, style: TextStyle(color: palette.textSecondary)),
            ],
            const SizedBox(height: 12),
            Align(
              alignment: Alignment.centerRight,
              child: TextButton(
                onPressed: () => Navigator.of(context).pop(),
                child: const Text(VehicleTypeStrings.close),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _Fact extends StatelessWidget {
  const _Fact({required this.icon, required this.text});

  final IconData icon;
  final String text;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Padding(
      padding: const EdgeInsets.only(bottom: 8),
      child: Row(
        children: [
          Icon(icon, size: 20, color: palette.accent),
          const SizedBox(width: 10),
          Expanded(child: Text(text, style: TextStyle(color: palette.textPrimary, fontSize: 15))),
        ],
      ),
    );
  }
}
