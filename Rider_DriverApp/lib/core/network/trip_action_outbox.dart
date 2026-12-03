import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'dio_client.dart';

/// Persists trip-mutating actions (accept/cancel/otp/end/cash-confirm) that
/// failed due to a connectivity blip, and replays them once the connection
/// returns — so a driver's tap isn't silently lost if their signal drops for
/// a moment. Scoped to these discrete actions only, not the 5s location-ping
/// stream (which already tolerates drops via its own short retry/TTL design).
class TripActionOutbox {
  TripActionOutbox(this._dio);

  static const _prefsKey = 'trip_action_outbox_v1';

  final Dio _dio;
  bool _flushing = false;

  /// True for a network-class failure (no server response at all) — the only
  /// case worth queuing. A real server response (even an error one) means
  /// the request was handled; queuing it would just replay a resolved action.
  static bool isNetworkFailure(DioException e) {
    return e.response == null &&
        (e.type == DioExceptionType.connectionError ||
            e.type == DioExceptionType.connectionTimeout ||
            e.type == DioExceptionType.receiveTimeout ||
            e.type == DioExceptionType.sendTimeout ||
            e.type == DioExceptionType.unknown);
  }

  Future<void> enqueue({
    required String idempotencyKey,
    required String path,
    required Map<String, dynamic> data,
  }) async {
    final prefs = await SharedPreferences.getInstance();
    final items = _readAll(prefs);
    items.add({
      'id': idempotencyKey,
      'path': path,
      'data': data,
      'createdAt': DateTime.now().toIso8601String(),
    });
    await prefs.setString(_prefsKey, jsonEncode(items));
  }

  /// Replays queued actions in order, oldest first. Stops at the first item
  /// that still fails on network grounds (preserves order for the next
  /// attempt); a server response — success or business rejection — resolves
  /// that item and moves on, since a resolved rejection shouldn't be retried
  /// forever (e.g. a ride offer that expired while offline).
  Future<void> flush() async {
    if (_flushing) return;
    _flushing = true;
    try {
      final prefs = await SharedPreferences.getInstance();
      var items = _readAll(prefs);
      while (items.isNotEmpty) {
        final item = items.first;
        try {
          await _dio.post(
            item['path'] as String,
            data: Map<String, dynamic>.from(item['data'] as Map),
            options: Options(headers: {'Idempotency-Key': item['id']}),
          );
        } on DioException catch (e) {
          if (isNetworkFailure(e)) {
            break; // still offline — leave this and the rest queued
          }
        }
        items = items.sublist(1);
        await prefs.setString(_prefsKey, jsonEncode(items));
      }
    } finally {
      _flushing = false;
    }
  }

  /// Drops every queued action of [rideId] (its path is `.../rides/{rideId}/...`): after the ride was cancelled a
  /// replay could only be refused, or worse, act on a ride that no longer exists for this driver.
  Future<int> removeForRide(String rideId) async {
    final prefs = await SharedPreferences.getInstance();
    final items = _readAll(prefs);
    final marker = '/rides/$rideId/';
    final kept = items.where((item) => !(item['path']?.toString() ?? '').contains(marker)).toList();
    final removed = items.length - kept.length;
    if (removed > 0) await prefs.setString(_prefsKey, jsonEncode(kept));
    return removed;
  }

  List<Map<String, dynamic>> _readAll(SharedPreferences prefs) {
    final raw = prefs.getString(_prefsKey);
    if (raw == null || raw.isEmpty) return [];
    final decoded = jsonDecode(raw) as List;
    return decoded.map((e) => Map<String, dynamic>.from(e as Map)).toList();
  }
}

final tripActionOutboxProvider = Provider<TripActionOutbox>((ref) {
  return TripActionOutbox(ref.watch(rideServiceDioProvider));
});
