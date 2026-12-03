import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../../core/storage/secure_storage.dart';
import '../cab_booking_constants.dart';
import '../data/booking_repository.dart';

final rideRatingStoreProvider = Provider<RideRatingStore>((ref) {
  final repository = ref.watch(bookingRepositoryProvider);
  final storage = ref.watch(secureStorageProvider);
  return RideRatingStore(
    fetchRatedRideIds: () async {
      final userId = await storage.getUserId();
      if (userId == null || userId.isEmpty) return const <String>{};
      return repository.fetchRatedRideIds(userId);
    },
  );
});

/// The ride whose trip ended while the customer was watching it in this run of the app (set by the finding-driver and
/// live screens as they move on to the summary). Only that ride offers the rating sheet by itself (9.9): a ride
/// restored after a restart, or opened later, shows the "Rate your driver" button instead.
final liveFinishedRideIdProvider = StateProvider<String?>((ref) => null);

/// Remembers, per ride id, that the post-ride rating was submitted or skipped, so the sheet is offered once per ride
/// (9.9). Kept on the device (SharedPreferences, the most recent [RideRatingConfig.maxRemembered] ids) and checked
/// against the customer's ratings on Rider_CustomerService, so a ride rated elsewhere is not asked again.
class RideRatingStore {
  RideRatingStore({
    required Future<Set<String>> Function() fetchRatedRideIds,
    Future<SharedPreferences> Function()? preferences,
  })  : _fetchRatedRideIds = fetchRatedRideIds,
        _preferences = preferences ?? SharedPreferences.getInstance;

  final Future<Set<String>> Function() _fetchRatedRideIds;
  final Future<SharedPreferences> Function() _preferences;

  Future<List<String>> _handledIds() async {
    try {
      return (await _preferences()).getStringList(RideRatingConfig.handledRidesKey) ?? const [];
    } catch (_) {
      return const [];
    }
  }

  /// Whether the rating of [rideId] was already given or skipped (here or, for given ratings, on the server). A server
  /// that cannot be asked counts as "not rated": the local memory still prevents repeats after Submit or Skip.
  Future<bool> isHandled(String rideId) async {
    if (rideId.isEmpty) return true;
    if ((await _handledIds()).contains(rideId)) return true;
    try {
      if ((await _fetchRatedRideIds()).contains(rideId)) {
        await markHandled(rideId);
        return true;
      }
    } catch (_) {
      // Best effort.
    }
    return false;
  }

  /// Remembers that [rideId] was rated or skipped.
  Future<void> markHandled(String rideId) async {
    if (rideId.isEmpty) return;
    try {
      final prefs = await _preferences();
      final ids = [...(prefs.getStringList(RideRatingConfig.handledRidesKey) ?? const <String>[])]
        ..remove(rideId)
        ..add(rideId);
      final kept = ids.length > RideRatingConfig.maxRemembered
          ? ids.sublist(ids.length - RideRatingConfig.maxRemembered)
          : ids;
      await prefs.setStringList(RideRatingConfig.handledRidesKey, kept);
    } catch (_) {
      // Storage unavailable: the sheet may be offered once more, never a crash.
    }
  }
}
