import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:latlong2/latlong.dart';

import '../../../../core/map/app_map.dart';
import '../../../../core/map/app_map_models.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../providers/booking_flow_provider.dart';

class PickupMapScreen extends ConsumerWidget {
  const PickupMapScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final flow = ref.watch(bookingFlowProvider);
    final pickup = flow.pickup?.point ?? const LatLng(20.5937, 78.9629);
    final drop = flow.drop?.point;
    // Only the routed road geometry is drawn; never a straight pickup-to-drop line pretending to be the route.
    final points = flow.route?.geometry ?? const <LatLng>[];

    void onBack() {
      if (context.canPop()) context.pop();
      else context.go('/home');
    }

    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) onBack();
      },
      child: Scaffold(
      body: Stack(
        children: [
          AppMap(
            initialCenter: pickup,
            initialZoom: 13,
            polylines: [
              if (points.length > 1)
                AppMapPolyline(points: points, color: AppColors.primary, strokeWidth: 6),
            ],
            markers: [
              for (final (index, vehicle) in flow.nearbyVehicles.indexed)
                AppMapMarker(
                  id: 'vehicle-$index',
                  point: vehicle.point,
                  icon: Icons.local_taxi_rounded,
                  color: AppColors.primary,
                  iconSize: 26,
                  boxSize: 42,
                  frameColor: context.palette.card,
                  tooltip: [
                    vehicle.vehicleModel,
                    vehicle.vehicleNumber,
                    vehicle.distanceKm == null
                        ? null
                        : '${vehicle.distanceKm!.toStringAsFixed(1)} km away',
                  ].whereType<String>().join(' - '),
                ),
              AppMapMarker(
                id: 'pickup',
                point: pickup,
                icon: Icons.trip_origin,
                color: AppColors.success,
                iconSize: 26,
                boxSize: 48,
                frameColor: context.palette.card,
              ),
              if (drop != null)
                AppMapMarker(
                  id: 'drop',
                  point: drop,
                  icon: Icons.location_on_rounded,
                  color: AppColors.error,
                  iconSize: 26,
                  boxSize: 48,
                  frameColor: context.palette.card,
                ),
            ],
          ),
          Positioned(
            top: 0,
            left: 0,
            right: 0,
            child: AppScreenHeader(
              title: 'Confirm Route',
              subtitle: 'Review pickup and destination',
              onBack: onBack,
              actions: [
                IconButton(
                  onPressed: () => context.go('/home'),
                  icon: Icon(
                    Icons.edit_location_alt_rounded,
                    color: context.palette.textOnPrimary,
                  ),
                ),
              ],
            ),
          ),
          Positioned(
            left: 16,
            right: 16,
            bottom: 18,
            child: _RoutePreviewSheet(
              vehicleCount: flow.nearbyVehicles.length,
              pickup: flow.pickup?.label ?? 'Pickup',
              drop: flow.drop?.label ?? 'Destination',
              distance: flow.route?.distanceKm,
              duration: flow.route?.durationMinutes,
              canContinue: flow.route != null,
              onContinue: () => context.push('/vehicle-select'),
            ),
          ),
        ],
      ),
      ),
    );
  }
}

class _RoutePreviewSheet extends StatelessWidget {
  const _RoutePreviewSheet({
    required this.vehicleCount,
    required this.pickup,
    required this.drop,
    required this.distance,
    required this.duration,
    required this.canContinue,
    required this.onContinue,
  });

  final int vehicleCount;
  final String pickup;
  final String drop;
  final double? distance;
  final double? duration;
  final bool canContinue;
  final VoidCallback onContinue;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: context.palette.card,
        borderRadius: BorderRadius.circular(24),
        boxShadow: [
          BoxShadow(
            color: AppColors.black.withValues(alpha: 0.14),
            blurRadius: 28,
            offset: const Offset(0, 14),
          ),
        ],
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Row(
            children: [
              Container(
                padding: const EdgeInsets.all(10),
                decoration: BoxDecoration(
                  color: context.palette.secondarySoft,
                  borderRadius: BorderRadius.circular(14),
                ),
                child: Icon(Icons.local_taxi_rounded, color: AppColors.primary),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      vehicleCount == 0
                          ? 'Finding nearby drivers'
                          : '$vehicleCount driver${vehicleCount == 1 ? '' : 's'} nearby',
                      style: TextStyle(
                        fontSize: 15,
                        fontWeight: FontWeight.w900,
                        color: context.palette.textPrimary,
                      ),
                    ),
                    Text(
                      distance == null
                          ? 'Route estimate will appear after map loads'
                          : '${distance!.toStringAsFixed(1)} km - ${duration?.toStringAsFixed(0) ?? '-'} min',
                      style: TextStyle(
                        fontSize: 12,
                        color: context.palette.textSecondary,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 16),
          _RouteLine(title: pickup, color: AppColors.success),
          const SizedBox(height: 8),
          _RouteLine(title: drop, color: AppColors.error),
          const SizedBox(height: 18),
          FilledButton(
            onPressed: canContinue ? onContinue : null,
            child: Text('Choose vehicle'),
          ),
        ],
      ),
    );
  }
}

class _RouteLine extends StatelessWidget {
  const _RouteLine({required this.title, required this.color});

  final String title;
  final Color color;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Container(
          width: 10,
          height: 10,
          decoration: BoxDecoration(color: color, shape: BoxShape.circle),
        ),
        const SizedBox(width: 10),
        Expanded(
          child: Text(
            title,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(
              fontSize: 14,
              color: context.palette.textPrimary,
              fontWeight: FontWeight.w700,
            ),
          ),
        ),
      ],
    );
  }
}
