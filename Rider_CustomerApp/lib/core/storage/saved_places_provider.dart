import 'dart:convert';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:latlong2/latlong.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../features/cab_booking/data/booking_repository.dart';
import 'secure_storage.dart';
import 'session_reset.dart';

// ─────────────────────────────────────────────────────────────────────────────
// Model
// ─────────────────────────────────────────────────────────────────────────────

class SavedPlace {
  const SavedPlace({
    required this.key,
    required this.label,
    required this.address,
    required this.point,
  });

  /// Unique key — 'home' | 'work' | any custom string
  final String key;
  final String label;
  final String address;
  final LatLng point;

  /// False for a place stored without coordinates (it can be shown but not booked to).
  bool get hasPoint => point.latitude != 0 || point.longitude != 0;

  Map<String, dynamic> toJson() => {
        'key': key,
        'label': label,
        'address': address,
        'lat': point.latitude,
        'lng': point.longitude,
      };

  factory SavedPlace.fromJson(Map<String, dynamic> json) => SavedPlace(
        key: json['key'] as String? ?? (json['label'] as String? ?? '').toLowerCase(),
        label: json['label'] as String? ?? '',
        address: json['address'] as String? ?? '',
        point: LatLng(
          double.tryParse(json['lat']?.toString() ?? '') ??
              double.tryParse(json['latitude']?.toString() ?? '') ?? 0.0,
          double.tryParse(json['lng']?.toString() ?? '') ??
              double.tryParse(json['longitude']?.toString() ?? '') ?? 0.0,
        ),
      );
}

// ─────────────────────────────────────────────────────────────────────────────
// Provider
// ─────────────────────────────────────────────────────────────────────────────

const _kPrefsKey = 'saved_places_v1';

final savedPlacesProvider =
    StateNotifierProvider<SavedPlacesNotifier, List<SavedPlace>>((ref) {
  final notifier = SavedPlacesNotifier(ref);
  // Sign-out forgets this account's places, on the device too (contract 9.14).
  SessionResetHooks.register(_kSessionResetKey, notifier.clearLocal);
  ref.onDispose(() => SessionResetHooks.unregister(_kSessionResetKey));
  return notifier;
});

const _kSessionResetKey = 'savedPlaces';

class SavedPlacesNotifier extends StateNotifier<List<SavedPlace>> {
  SavedPlacesNotifier(this._ref) : super(const []) {
    _load();
  }

  final Ref _ref;

  Future<String?> get _userId => _ref.read(secureStorageProvider).getUserId();
  BookingRepository get _repo => _ref.read(bookingRepositoryProvider);

  /// Loads again (after a new sign-in the list must be that account's).
  Future<void> reload() => _load();

  /// Forgets the places in memory and on the device; the server copy stays.
  Future<void> clearLocal() async {
    if (mounted) state = const [];
    try {
      final prefs = await SharedPreferences.getInstance();
      await prefs.remove(_kPrefsKey);
    } catch (_) {}
  }

  // ── Load: prefer backend when user is logged in, fall back to SharedPreferences ──

  Future<void> _load() async {
    // Always load SharedPreferences first for instant UI
    await _loadFromPrefs();

    // Then overlay with backend data (server is authoritative for logged-in users)
    final userId = await _userId;
    if (userId == null || userId.isEmpty) return;
    try {
      final remote = await _repo.fetchSavedPlaces(userId);
      if (remote.isNotEmpty) {
        final places = remote.map(SavedPlace.fromJson).toList();
        state = places;
        await _persist(); // keep prefs in sync
      }
    } catch (_) {
      // backend unreachable — local prefs data already shown
    }
  }

  Future<void> _loadFromPrefs() async {
    try {
      final prefs = await SharedPreferences.getInstance();
      final raw = prefs.getString(_kPrefsKey);
      if (raw == null) return;
      final list = (jsonDecode(raw) as List)
          .whereType<Map<String, dynamic>>()
          .map(SavedPlace.fromJson)
          .toList();
      state = list;
    } catch (_) {}
  }

  Future<void> _persist() async {
    try {
      final prefs = await SharedPreferences.getInstance();
      await prefs.setString(
          _kPrefsKey, jsonEncode(state.map((p) => p.toJson()).toList()));
    } catch (_) {}
  }

  // ── Mutations ──────────────────────────────────────────────────────────────

  Future<void> save(SavedPlace place) async {
    state = [
      place,
      ...state.where((p) => p.key != place.key),
    ];
    await _persist();

    final userId = await _userId;
    if (userId == null || userId.isEmpty) return;
    try {
      await _repo.savePlace(
        userId: userId,
        label: place.label,
        address: place.address,
        latitude: place.point.latitude,
        longitude: place.point.longitude,
      );
    } catch (_) {
      // save locally regardless — backend sync is best-effort
    }
  }

  Future<void> remove(String key) async {
    final place = find(key);
    state = state.where((p) => p.key != key).toList();
    await _persist();

    if (place == null) return;
    final userId = await _userId;
    if (userId == null || userId.isEmpty) return;
    try {
      await _repo.deleteSavedPlace(userId: userId, label: place.label);
    } catch (_) {}
  }

  SavedPlace? find(String key) =>
      state.where((p) => p.key == key).firstOrNull;
}
