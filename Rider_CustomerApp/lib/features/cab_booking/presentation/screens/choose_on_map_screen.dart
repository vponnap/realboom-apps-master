import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:latlong2/latlong.dart';

import '../../../../core/map/app_map.dart';
import '../../../../core/map/map_provider.dart';
import '../../../../core/theme/app_theme.dart';
import '../../data/booking_repository.dart';
import '../../data/device_location.dart';
import '../../domain/map_models.dart';
import '../../place_search_constants.dart';
import '../../providers/booking_flow_provider.dart';
import '../widgets/favorite_places.dart';

/// Choose on map (contract 9.4): a fixed pin in the middle, the map moves under it; when the map stops, the point
/// under the pin is named by reverse geocoding; "Confirm pickup/drop" pops with that place. Works with either map
/// library through [AppMap].
class ChooseOnMapScreen extends ConsumerStatefulWidget {
  const ChooseOnMapScreen({super.key, required this.mode, this.mapProvider});

  final PlaceMode mode;

  /// Overrides the build's map library. For tests.
  final MapProvider? mapProvider;

  @override
  ConsumerState<ChooseOnMapScreen> createState() => _ChooseOnMapScreenState();
}

class _ChooseOnMapScreenState extends ConsumerState<ChooseOnMapScreen> {
  late LatLng _center;
  late final bool _hasStartPoint;
  PlaceSuggestion? _place;
  bool _resolving = false;
  Timer? _settle;
  int _generation = 0;

  @override
  void initState() {
    super.initState();
    final flow = ref.read(bookingFlowProvider);
    final start = widget.mode == PlaceMode.pickup
        ? (flow.pickup?.point ?? flow.drop?.point)
        : (flow.drop?.point ?? flow.pickup?.point);
    _hasStartPoint = start != null;
    _center = start ?? const LatLng(BookingMapConfig.defaultLat, BookingMapConfig.defaultLng);
    // OpenStreetMap reports no idle before the first drag, so the starting point is named right away.
    WidgetsBinding.instance.addPostFrameCallback((_) => _resolve(_center));
  }

  @override
  void dispose() {
    _settle?.cancel();
    super.dispose();
  }

  void _onCameraIdle(LatLng center) {
    _settle?.cancel();
    _settle = Timer(BookingMapConfig.pinSettle, () => _resolve(center));
  }

  Future<void> _resolve(LatLng center) async {
    final generation = ++_generation;
    setState(() {
      _center = center;
      _resolving = true;
    });
    PlaceSuggestion place;
    try {
      place = await ref.read(bookingRepositoryProvider).reverseGeocode(center);
    } catch (_) {
      place = PlaceSuggestion(name: ChooseOnMapStrings.unknownPlace, label: nearLabel(center), point: center);
    }
    if (!mounted || generation != _generation) return;
    setState(() {
      // The pin's point is what gets booked, even when the provider snapped the name to a nearby feature.
      _place = PlaceSuggestion(name: place.name, label: place.label, point: center);
      _resolving = false;
    });
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final isPickup = widget.mode == PlaceMode.pickup;
    final place = _place;
    return Scaffold(
      body: Stack(
        children: [
          Positioned.fill(
            child: AppMap(
              initialCenter: _center,
              initialZoom: _hasStartPoint ? BookingMapConfig.streetZoom : BookingMapConfig.defaultZoom,
              onCameraIdle: _onCameraIdle,
              provider: widget.mapProvider,
            ),
          ),
          // The pin's tip sits on the map centre.
          IgnorePointer(
            child: Center(
              child: Padding(
                padding: const EdgeInsets.only(bottom: 44),
                child: Icon(Icons.location_on_rounded,
                    key: const ValueKey('center-pin'), size: 48, color: isPickup ? AppColors.success : AppColors.error),
              ),
            ),
          ),
          Positioned(
            top: MediaQuery.paddingOf(context).top + 8,
            left: 12,
            right: 12,
            child: Row(
              children: [
                Material(
                  color: palette.card,
                  shape: const CircleBorder(),
                  elevation: 3,
                  child: IconButton(icon: const Icon(Icons.arrow_back_rounded), onPressed: () => context.pop()),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: Material(
                    color: palette.card,
                    elevation: 3,
                    borderRadius: BorderRadius.circular(14),
                    child: const Padding(
                      padding: EdgeInsets.symmetric(horizontal: 14, vertical: 12),
                      child: Text(ChooseOnMapStrings.title, maxLines: 1, overflow: TextOverflow.ellipsis),
                    ),
                  ),
                ),
              ],
            ),
          ),
          Positioned(
            left: 12,
            right: 12,
            bottom: 12 + MediaQuery.paddingOf(context).bottom,
            child: Material(
              color: palette.card,
              elevation: 6,
              borderRadius: BorderRadius.circular(20),
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Row(
                      children: [
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                _resolving || place == null ? ChooseOnMapStrings.locating : place.name,
                                key: const ValueKey('pin-address'),
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: TextStyle(
                                    fontSize: 16, fontWeight: FontWeight.w800, color: palette.textPrimary),
                              ),
                              if (!_resolving && place != null && place.label != place.name)
                                Text(place.label,
                                    maxLines: 2,
                                    overflow: TextOverflow.ellipsis,
                                    style: TextStyle(color: palette.textSecondary)),
                            ],
                          ),
                        ),
                        IconButton(
                          tooltip: PlaceSearchStrings.saveAsFavorite,
                          icon: const Icon(Icons.star_border_rounded),
                          onPressed: _resolving || place == null ? null : () => showSaveFavoriteSheet(context, ref, place),
                        ),
                      ],
                    ),
                    const SizedBox(height: 12),
                    FilledButton(
                      key: const ValueKey('confirm-pin'),
                      onPressed: _resolving || place == null ? null : () => context.pop(place),
                      child: Text(isPickup ? ChooseOnMapStrings.confirmPickup : ChooseOnMapStrings.confirmDrop),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }
}
