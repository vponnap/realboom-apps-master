import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:geolocator/geolocator.dart';
import 'package:latlong2/latlong.dart';

import '../../../core/api/app_providers.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_radius.dart';
import '../../../shared/widgets/app_button.dart';
import '../../../shared/widgets/app_search_bar.dart';

class LocationPickerScreen extends ConsumerStatefulWidget {
  const LocationPickerScreen({super.key});

  @override
  ConsumerState<LocationPickerScreen> createState() =>
      _LocationPickerScreenState();
}

class _LocationPickerScreenState extends ConsumerState<LocationPickerScreen> {
  final controller = MapController();
  final search = TextEditingController();
  Timer? debounce;
  LatLng selected = const LatLng(17.385, 78.4867);
  Map<String, dynamic>? place;
  List<Map<String, dynamic>> suggestions = [];
  bool loading = false;

  @override
  void dispose() {
    debounce?.cancel();
    search.dispose();
    super.dispose();
  }

  Future<void> currentLocation() async {
    var permission = await Geolocator.checkPermission();
    if (permission == LocationPermission.denied) {
      permission = await Geolocator.requestPermission();
    }
    if (permission == LocationPermission.denied ||
        permission == LocationPermission.deniedForever)
      return;
    final position = await Geolocator.getCurrentPosition();
    await choose(LatLng(position.latitude, position.longitude));
  }

  Future<void> choose(LatLng point) async {
    setState(() {
      selected = point;
      loading = true;
      suggestions = [];
    });
    controller.move(point, 16);
    try {
      place = await ref
          .read(appRepositoryProvider)
          .reverseLocation(point.latitude, point.longitude);
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  void changed(String value) {
    debounce?.cancel();
    debounce = Timer(const Duration(milliseconds: 350), () async {
      if (value.trim().length < 2) return;
      final result = await ref
          .read(appRepositoryProvider)
          .searchPlaces(
            value,
            latitude: selected.latitude,
            longitude: selected.longitude,
          );
      if (mounted) setState(() => suggestions = result);
    });
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Select delivery location')),
    body: Stack(
      children: [
        FlutterMap(
          mapController: controller,
          options: MapOptions(
            initialCenter: selected,
            initialZoom: 13,
            onTap: (_, point) => choose(point),
          ),
          children: [
            TileLayer(
              urlTemplate: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
              userAgentPackageName: 'com.fooddelivery.customer',
            ),
            MarkerLayer(
              markers: [
                Marker(
                  point: selected,
                  width: 48,
                  height: 48,
                  child: const Icon(
                    Icons.location_pin,
                    color: AppColors.accent,
                    size: 44,
                  ),
                ),
              ],
            ),
          ],
        ),
        Positioned(
          left: 16,
          right: 16,
          top: 16,
          child: Material(
            elevation: 4,
            shadowColor: AppColors.border,
            color: Colors.white,
            borderRadius: AppRadius.lgAll,
            child: Column(
              children: [
                Padding(
                  padding: const EdgeInsets.all(6),
                  child: AppSearchBar(
                    controller: search,
                    onChanged: changed,
                    hintText: 'Search area, street or landmark',
                  ),
                ),
                for (final item in suggestions.take(5))
                  ListTile(
                    dense: true,
                    leading: const Icon(
                      Icons.location_on_outlined,
                      color: AppColors.textSecondary,
                    ),
                    title: Text(item['label'].toString()),
                    onTap: () {
                      place = item;
                      search.text = item['label'].toString();
                      choose(
                        LatLng(
                          (item['latitude'] as num).toDouble(),
                          (item['longitude'] as num).toDouble(),
                        ),
                      );
                    },
                  ),
              ],
            ),
          ),
        ),
        Positioned(
          right: 16,
          bottom: 126,
          child: FloatingActionButton.small(
            onPressed: currentLocation,
            backgroundColor: Colors.white,
            foregroundColor: AppColors.primary,
            child: const Icon(Icons.my_location),
          ),
        ),
        Positioned(
          left: 16,
          right: 16,
          bottom: 18,
          child: Card(
            child: Padding(
              padding: const EdgeInsets.all(14),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Row(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Container(
                        width: 36,
                        height: 36,
                        decoration: const BoxDecoration(
                          color: AppColors.primaryLight,
                          shape: BoxShape.circle,
                        ),
                        child: const Icon(
                          Icons.location_on_rounded,
                          color: AppColors.primary,
                          size: 18,
                        ),
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: Padding(
                          padding: const EdgeInsets.only(top: 8),
                          child: Text(
                            loading
                                ? 'Finding address…'
                                : place?['label']?.toString() ??
                                    'Move the pin to your address',
                            style: const TextStyle(
                              fontWeight: FontWeight.w600,
                              color: AppColors.textPrimary,
                            ),
                          ),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 12),
                  AppButton(
                    label: 'Confirm location',
                    loading: loading,
                    onPressed:
                        () => Navigator.pop(context, {
                          ...?place,
                          'latitude': selected.latitude,
                          'longitude': selected.longitude,
                        }),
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
