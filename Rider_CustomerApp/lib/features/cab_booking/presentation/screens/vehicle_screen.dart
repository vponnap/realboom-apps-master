import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:latlong2/latlong.dart';

import '../../../../core/map/app_map.dart';
import '../../../../core/map/app_map_models.dart';
import '../../../../core/map/map_provider.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/screenshot_ui.dart';
import '../../../../core/widgets/vehicle_asset.dart';
import '../../domain/vehicle_type_info.dart';
import '../../place_search_constants.dart';
import '../../providers/booking_flow_provider.dart';
import '../../vehicle_type_constants.dart';
import '../widgets/service_area_widgets.dart';
import '../widgets/vehicle_type_widgets.dart';

/// The vehicle types offered for a trip, in display order: every type of [offered] (the organization's Config
/// catalogue minus the types Pricing has no fare for) is listed, each with its fare from Pricing when there is one
/// (contract 9.6). With no [offered] list yet the built-in types are listed. Nothing is cached per type.
List<({String type, double? fare, VehicleTypeInfo info})> vehicleOptions(Map<String, double> fares,
        [List<VehicleTypeInfo> offered = const []]) =>
    [
      for (final info in offered.isEmpty ? VehicleTypeCatalogConfig.fallback : offered)
        (type: info.code, fare: fares[info.code], info: info),
    ];

/// The type to pre-select: the last chosen one when it has a fare now, else the cheapest priced one.
String? preselectedVehicle(Map<String, double> fares, String? lastChosen) {
  if (lastChosen != null && fares.containsKey(lastChosen)) return lastChosen;
  if (fares.isEmpty) return null;
  return (fares.entries.toList()..sort((a, b) => a.value.compareTo(b.value))).first.key;
}

class VehicleScreen extends ConsumerStatefulWidget {
  const VehicleScreen({super.key, this.mapProvider});

  /// Overrides the build's map library. For tests.
  final MapProvider? mapProvider;

  @override
  ConsumerState<VehicleScreen> createState() => _VehicleScreenState();
}

class _VehicleScreenState extends ConsumerState<VehicleScreen> {
  String? _selected;

  @override
  Widget build(BuildContext context) {
    final flow = ref.watch(bookingFlowProvider);
    final palette = context.palette;
    final options = vehicleOptions(flow.fares, flow.offeredVehicleTypes);
    final selected = (_selected != null && flow.fares.containsKey(_selected))
        ? _selected
        : preselectedVehicle(flow.fares, flow.vehicleType);
    final pickup = flow.pickup?.point;
    final drop = flow.drop?.point;
    final route = flow.route;

    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          SizedBox(
            height: MediaQuery.sizeOf(context).height * 0.34,
            child: Stack(
              children: [
                if (pickup != null)
                  Positioned.fill(
                    child: AppMap(
                      key: ValueKey('vehicle-map-${pickup.latitude}-${drop?.latitude}'),
                      initialCenter: drop == null
                          ? pickup
                          : LatLng((pickup.latitude + drop.latitude) / 2, (pickup.longitude + drop.longitude) / 2),
                      initialZoom: _zoomFor(route?.distanceKm),
                      provider: widget.mapProvider,
                      polylines: [
                        // Only a real road geometry is drawn; no straight line pretending to be the route.
                        if (route != null && route.geometry.length > 1)
                          AppMapPolyline(points: route.geometry, color: AppColors.primary, strokeWidth: 5),
                      ],
                      markers: [
                        AppMapMarker(
                            id: 'pickup',
                            point: pickup,
                            icon: Icons.trip_origin,
                            color: AppColors.success,
                            frameColor: palette.card),
                        if (drop != null)
                          AppMapMarker(
                              id: 'drop',
                              point: drop,
                              icon: Icons.location_on_rounded,
                              color: AppColors.error,
                              frameColor: palette.card),
                      ],
                    ),
                  ),
                Positioned(
                  top: MediaQuery.paddingOf(context).top + 8,
                  left: 12,
                  child: Material(
                    color: palette.card,
                    shape: const CircleBorder(),
                    elevation: 3,
                    child: IconButton(
                      icon: const Icon(Icons.arrow_back_rounded),
                      onPressed: () => context.canPop() ? context.pop() : context.go(PlaceRoutes.home),
                    ),
                  ),
                ),
              ],
            ),
          ),
          Expanded(
            child: Container(
              decoration: BoxDecoration(
                color: palette.card,
                borderRadius: const BorderRadius.vertical(top: Radius.circular(24)),
              ),
              child: Column(
                children: [
                  _TripHeader(
                    pickup: flow.pickup?.name,
                    drop: flow.drop?.name,
                    distanceKm: route?.distanceKm,
                    durationMinutes: route?.durationMinutes,
                  ),
                  if (flow.isLoading) const LinearProgressIndicator(minHeight: 2),
                  const Divider(height: 1),
                  Expanded(
                    child: ListView(
                      padding: const EdgeInsets.fromLTRB(16, 12, 16, 12),
                      children: [
                        if (flow.serviceAreaIssue != null) ...[
                          ServiceAreaNotice(issue: flow.serviceAreaIssue!, serviceRequest: flow.areaServiceRequest),
                          const SizedBox(height: 12),
                        ],
                        if (!flow.isLoading && flow.fares.isEmpty && route == null && flow.drop != null)
                          _NoFares(
                            message: flow.error ?? VehicleSelectStrings.noFares,
                            onRetry: () => ref.read(bookingFlowProvider.notifier).refreshFares(),
                          ),
                        for (final option in options)
                          _RideOption(
                            key: ValueKey('vehicle-${option.type}'),
                            type: option.type,
                            info: option.info,
                            fare: option.fare,
                            loading: flow.isLoading,
                            tripMinutes: route?.durationMinutes,
                            selected: selected == option.type,
                            // Tapping the chosen ride again shows its details; another priced ride is chosen.
                            onTap: option.fare == null
                                ? null
                                : () {
                                    if (selected == option.type) {
                                      showVehicleDetails(context, option.info);
                                    } else {
                                      setState(() => _selected = option.type);
                                    }
                                  },
                            onDetails: () => showVehicleDetails(context, option.info),
                          ),
                      ],
                    ),
                  ),
                  Padding(
                    padding: EdgeInsets.fromLTRB(16, 8, 16, 12 + MediaQuery.paddingOf(context).bottom),
                    child: ScreenshotPrimaryButton(
                      label: VehicleSelectStrings.book,
                      onPressed: selected == null || !flow.canBook || flow.isLoading
                          ? null
                          : () {
                              ref.read(bookingFlowProvider.notifier).selectVehicle(selected);
                              context.push('/confirm-details');
                            },
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }

  /// A rough zoom that keeps both ends on screen.
  static double _zoomFor(double? distanceKm) {
    if (distanceKm == null) return BookingMapConfig.streetZoom - 2;
    if (distanceKm < 2) return 14;
    if (distanceKm < 5) return 13;
    if (distanceKm < 12) return 12;
    if (distanceKm < 30) return 11;
    return 9;
  }
}

class _TripHeader extends StatelessWidget {
  const _TripHeader({this.pickup, this.drop, this.distanceKm, this.durationMinutes});

  final String? pickup;
  final String? drop;
  final double? distanceKm;
  final double? durationMinutes;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final facts = [
      if (distanceKm != null) '${distanceKm!.toStringAsFixed(1)} ${VehicleSelectStrings.km}',
      if (durationMinutes != null && durationMinutes! > 0)
        '${durationMinutes!.ceil()} ${VehicleSelectStrings.tripMinutes}',
    ].join(' · ');
    return Padding(
      padding: const EdgeInsets.fromLTRB(20, 16, 20, 12),
      child: Row(
        children: [
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(VehicleSelectStrings.title,
                    style: TextStyle(fontSize: 20, fontWeight: FontWeight.w800, color: palette.textPrimary)),
                const SizedBox(height: 2),
                Text(
                  [pickup, drop].whereType<String>().join('  →  '),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(color: palette.textSecondary),
                ),
              ],
            ),
          ),
          if (facts.isNotEmpty)
            Container(
              key: const ValueKey('trip-facts'),
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
              decoration: BoxDecoration(color: palette.accentSoft, borderRadius: BorderRadius.circular(16)),
              child: Text(facts, style: TextStyle(color: palette.accent, fontWeight: FontWeight.w700)),
            ),
        ],
      ),
    );
  }
}

class _NoFares extends StatelessWidget {
  const _NoFares({required this.message, required this.onRetry});

  final String message;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 12),
      child: Row(
        children: [
          Expanded(child: Text(message, style: TextStyle(color: AppColors.error))),
          TextButton(onPressed: onRetry, child: const Text(VehicleSelectStrings.retry)),
        ],
      ),
    );
  }
}

class _RideOption extends StatelessWidget {
  const _RideOption({
    super.key,
    required this.type,
    required this.info,
    required this.fare,
    required this.loading,
    required this.selected,
    required this.onTap,
    required this.onDetails,
    this.tripMinutes,
  });

  final String type;
  final VehicleTypeInfo info;
  final double? fare;
  final bool loading;
  final bool selected;
  final double? tripMinutes;
  final VoidCallback? onTap;
  final VoidCallback onDetails;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final available = fare != null;
    final priceText = available
        ? '₹${fare!.toStringAsFixed(0)}'
        : (loading ? VehicleSelectStrings.loadingFares : VehicleSelectStrings.fareUnavailable);
    return Padding(
      padding: const EdgeInsets.only(bottom: 10),
      child: Opacity(
        opacity: available || loading ? 1 : 0.55,
        child: InkWell(
          onTap: onTap,
          borderRadius: BorderRadius.circular(16),
          child: Container(
            padding: const EdgeInsets.fromLTRB(8, 8, 16, 8),
            decoration: BoxDecoration(
              color: selected ? palette.accentSoft : palette.backgroundSoft,
              borderRadius: BorderRadius.circular(16),
              border: Border.all(color: selected ? palette.accent : palette.border, width: selected ? 1.5 : 1),
            ),
            child: Row(
              children: [
                VehicleAsset(vehicleType: type, width: 84, height: 64, borderRadius: BorderRadius.circular(12)),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(info.name,
                          style: TextStyle(color: palette.textPrimary, fontSize: 16, fontWeight: FontWeight.w700)),
                      if (info.passengerCapacity > 0) SeatCapacity(capacity: info.passengerCapacity, code: type),
                      if (tripMinutes != null && tripMinutes! > 0)
                        Text('${tripMinutes!.ceil()} ${VehicleSelectStrings.tripMinutes}',
                            style: TextStyle(color: palette.textSecondary, fontSize: 12)),
                    ],
                  ),
                ),
                IconButton(
                  key: ValueKey('vehicle-info-$type'),
                  tooltip: VehicleTypeStrings.detailsTooltip,
                  visualDensity: VisualDensity.compact,
                  icon: Icon(Icons.info_outline_rounded, size: 20, color: palette.textSecondary),
                  onPressed: onDetails,
                ),
                Text(
                  priceText,
                  style: TextStyle(
                    color: available ? palette.textPrimary : palette.textMuted,
                    fontSize: available ? 18 : 12,
                    fontWeight: available ? FontWeight.w800 : FontWeight.w600,
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
