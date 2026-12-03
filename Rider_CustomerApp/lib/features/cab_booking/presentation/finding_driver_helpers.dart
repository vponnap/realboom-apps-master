import '../cab_booking_constants.dart';

/// What the "Finding your driver" card says while the search runs (9.7).
enum SearchProgress {
  /// Nobody notified yet, or "0 notified" early on: still searching.
  searching,

  /// Some drivers were asked and none has accepted yet.
  notified,

  /// Still nobody to ask after [FindingDriverConfig.noDriversNearbyAfter]; the search goes on until the server ends it.
  noneYet,
}

/// "0 drivers notified" from the first dispatch wave is not "nobody is around": it reads as searching until the search
/// has run for [FindingDriverConfig.noDriversNearbyAfter].
SearchProgress searchProgress({int? notified, DateTime? startedAt, required DateTime now}) {
  if (notified != null && notified > 0) return SearchProgress.notified;
  if (notified == 0 && startedAt != null && now.difference(startedAt) >= FindingDriverConfig.noDriversNearbyAfter) {
    return SearchProgress.noneYet;
  }
  return SearchProgress.searching;
}
