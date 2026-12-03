import 'dart:convert';

import 'package:latlong2/latlong.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../domain/map_models.dart';
import '../place_search_constants.dart';

/// One recent place: which end of a trip it was used for, and the place itself (with its coordinates, so tapping it
/// selects it directly instead of searching again).
class RecentPlace {
  const RecentPlace({required this.mode, required this.place});

  final PlaceMode mode;
  final PlaceSuggestion place;

  Map<String, dynamic> toJson() => {
        'mode': mode.name,
        'name': place.name,
        'label': place.label,
        'lat': place.point.latitude,
        'lng': place.point.longitude,
      };

  /// Null for an entry that cannot be read (older format, missing coordinates).
  static RecentPlace? tryFromJson(Object? raw) {
    if (raw is! Map) return null;
    final lat = (raw['lat'] as num?)?.toDouble();
    final lng = (raw['lng'] as num?)?.toDouble();
    final name = raw['name']?.toString() ?? '';
    if (lat == null || lng == null || name.isEmpty) return null;
    return RecentPlace(
      mode: PlaceMode.fromQuery(raw['mode']?.toString()),
      place: PlaceSuggestion(
        name: name,
        label: raw['label']?.toString() ?? name,
        point: LatLng(lat, lng),
      ),
    );
  }
}

/// Keeps the recent pickups and drops on the device (contract 9.2): at most [PlaceSearchConfig.recentLimit] per mode,
/// newest first, de-duplicated by place (same name or within [PlaceSearchConfig.sameRecentMeters]). Whatever is stored
/// is trimmed to that rule when it is read, so a longer list written by an older build shrinks on first use.
class RecentPlacesStore {
  RecentPlacesStore({Future<SharedPreferences> Function()? prefs})
      : _prefs = prefs ?? SharedPreferences.getInstance;

  final Future<SharedPreferences> Function() _prefs;
  static const _distance = Distance();

  /// All recents, pickups and drops, newest first; trimmed (and the trimmed list stored back) when it was too long.
  Future<List<RecentPlace>> load() async {
    try {
      final prefs = await _prefs();
      final raw = prefs.getString(PlaceSearchConfig.recentPrefsKey);
      if (raw == null) return const [];
      final decoded = jsonDecode(raw);
      final all = decoded is List ? decoded.map(RecentPlace.tryFromJson).whereType<RecentPlace>().toList() : <RecentPlace>[];
      final trimmed = trim(all);
      if (trimmed.length != all.length) await _save(prefs, trimmed);
      return trimmed;
    } catch (_) {
      return const [];
    }
  }

  /// The recents of one mode, newest first.
  Future<List<PlaceSuggestion>> forMode(PlaceMode mode) async =>
      (await load()).where((r) => r.mode == mode).map((r) => r.place).toList();

  /// Puts [place] first in its mode, dropping an older copy of the same place and anything past the limit.
  Future<List<RecentPlace>> add(PlaceMode mode, PlaceSuggestion place) async {
    final current = await load();
    final updated = trim([RecentPlace(mode: mode, place: place), ...current]);
    try {
      await _save(await _prefs(), updated);
    } catch (_) {
      // A recent that cannot be stored is only a convenience lost.
    }
    return updated;
  }

  /// Forgets every recent (sign-out: the next account must not see them).
  Future<void> clear() async {
    try {
      final prefs = await _prefs();
      await prefs.remove(PlaceSearchConfig.recentPrefsKey);
    } catch (_) {}
  }

  /// Newest-first list reduced to the limit per mode, without duplicates of the same place within a mode.
  static List<RecentPlace> trim(List<RecentPlace> newestFirst) {
    final kept = <RecentPlace>[];
    for (final entry in newestFirst) {
      final sameMode = kept.where((k) => k.mode == entry.mode).toList();
      if (sameMode.length >= PlaceSearchConfig.recentLimit) continue;
      if (sameMode.any((k) => isSamePlace(k.place, entry.place))) continue;
      kept.add(entry);
    }
    return kept;
  }

  static bool isSamePlace(PlaceSuggestion a, PlaceSuggestion b) {
    if (a.name.trim().toLowerCase() == b.name.trim().toLowerCase() &&
        a.label.trim().toLowerCase() == b.label.trim().toLowerCase()) {
      return true;
    }
    return _distance.as(LengthUnit.Meter, a.point, b.point) <= PlaceSearchConfig.sameRecentMeters;
  }

  Future<void> _save(SharedPreferences prefs, List<RecentPlace> list) =>
      prefs.setString(PlaceSearchConfig.recentPrefsKey, jsonEncode(list.map((r) => r.toJson()).toList()));
}
