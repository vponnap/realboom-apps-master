import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/network/dio_client.dart';
import '../domain/vehicle_type_info.dart';
import '../vehicle_type_constants.dart';

final vehicleTypeRepositoryProvider = Provider<VehicleTypeRepository>((ref) {
  return VehicleTypeRepository(dio: ref.watch(configServiceDioProvider));
});

/// The vehicle types the customer can book, from Rider_ConfigService's catalogue
/// (`GET /config/public/vehicle-types`: the session organization's active types, in display order, with the seats each
/// has). A list is reused for [VehicleTypeCatalogConfig.freshFor]; the last one Config gave is kept on the device and
/// used when Config cannot be reached; the built-in list is used only when no list was ever loaded.
class VehicleTypeRepository {
  VehicleTypeRepository({
    required Dio dio,
    Future<SharedPreferences> Function()? prefs,
    DateTime Function()? now,
  })  : _dio = dio,
        _prefs = prefs ?? SharedPreferences.getInstance,
        _now = now ?? DateTime.now;

  final Dio _dio;
  final Future<SharedPreferences> Function() _prefs;
  final DateTime Function() _now;

  List<VehicleTypeInfo>? _memory;
  DateTime? _fetchedAt;

  /// The current list; never throws.
  Future<List<VehicleTypeInfo>> load() async {
    final memory = _memory;
    final fetchedAt = _fetchedAt;
    if (memory != null && fetchedAt != null && _now().difference(fetchedAt) < VehicleTypeCatalogConfig.freshFor) {
      return memory;
    }
    try {
      final fetched = await _fetch();
      _memory = fetched;
      _fetchedAt = _now();
      await _store(fetched);
      return fetched;
    } catch (_) {
      return memory ?? await _stored() ?? VehicleTypeCatalogConfig.fallback;
    }
  }

  Future<List<VehicleTypeInfo>> _fetch() async {
    final response = await _dio.get(ConfigServiceEndpoints.vehicleTypes());
    final body = response.data;
    final list = body is Map ? body['responseObject'] : body;
    if (list is! List) throw const FormatException('vehicle types: not a list');
    return parse(list);
  }

  /// Usable entries of a catalogue list, sorted by their display order (ties keep Config's order).
  static List<VehicleTypeInfo> parse(List<Object?> raw) {
    final items = raw.map(VehicleTypeInfo.tryFromJson).whereType<VehicleTypeInfo>().toList();
    final indexed = [for (var i = 0; i < items.length; i++) (i, items[i])];
    indexed.sort((a, b) {
      final byOrder = a.$2.sortOrder.compareTo(b.$2.sortOrder);
      return byOrder != 0 ? byOrder : a.$1.compareTo(b.$1);
    });
    return [for (final entry in indexed) entry.$2];
  }

  Future<void> _store(List<VehicleTypeInfo> types) async {
    try {
      final prefs = await _prefs();
      await prefs.setString(VehicleTypeCatalogConfig.prefsKey, jsonEncode(types.map((t) => t.toJson()).toList()));
    } catch (_) {
      // A list that cannot be kept on the device only loses the offline copy.
    }
  }

  Future<List<VehicleTypeInfo>?> _stored() async {
    try {
      final prefs = await _prefs();
      final raw = prefs.getString(VehicleTypeCatalogConfig.prefsKey);
      if (raw == null) return null;
      final decoded = jsonDecode(raw);
      return decoded is List ? parse(decoded) : null;
    } catch (_) {
      return null;
    }
  }
}
