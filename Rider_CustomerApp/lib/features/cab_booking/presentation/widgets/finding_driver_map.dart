import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:latlong2/latlong.dart';

import '../../../../core/map/app_map.dart';
import '../../../../core/map/app_map_models.dart';
import '../../../../core/theme/app_theme.dart';
import '../../cab_booking_constants.dart';
import '../../domain/map_models.dart';

/// Draws a ride map around [center] with [markers]. The app uses [AppMap]; tests swap in a plain box (no tile traffic).
typedef RideMapBuilder = Widget Function(LatLng center, List<AppMapMarker> markers);

final rideMapBuilderProvider = Provider<RideMapBuilder>(
  (ref) => (center, markers) => AppMap(
        initialCenter: center,
        initialZoom: FindingDriverConfig.mapZoom,
        markers: markers,
      ),
);

/// The pickup pin and the vehicles around it while a driver is being found (9.7).
class FindingDriverMap extends ConsumerWidget {
  const FindingDriverMap({super.key, required this.pickup, required this.nearby});

  final LatLng? pickup;
  final List<NearbyVehicle> nearby;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final center = pickup;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        ClipRRect(
          key: const ValueKey('finding-driver-map'),
          borderRadius: BorderRadius.circular(20),
          child: SizedBox(
            height: FindingDriverConfig.mapHeight,
            child: center == null
                ? ColoredBox(
                    color: palette.card,
                    child: Center(child: Icon(Icons.map_outlined, size: 48, color: palette.textMuted)),
                  )
                : ref.watch(rideMapBuilderProvider)(center, [
                    for (final (index, vehicle) in nearby.indexed)
                      AppMapMarker(
                        id: 'vehicle-$index',
                        point: vehicle.point,
                        icon: Icons.directions_car_filled,
                        color: palette.textPrimary,
                        iconSize: 28,
                        boxSize: 36,
                      ),
                    AppMapMarker(
                      id: 'pickup',
                      point: center,
                      icon: Icons.trip_origin,
                      color: AppColors.success,
                      iconSize: 32,
                      boxSize: 40,
                    ),
                  ]),
          ),
        ),
        const SizedBox(height: 8),
        Text(
          SearchProgressStrings.nearbyOnMap(nearby.length),
          textAlign: TextAlign.center,
          style: TextStyle(fontSize: 12, color: palette.textSecondary, fontWeight: FontWeight.w600),
        ),
      ],
    );
  }
}
