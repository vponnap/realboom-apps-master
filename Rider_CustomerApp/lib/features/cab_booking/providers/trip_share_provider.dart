import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/constants/app_constants.dart';
import '../../../core/network/api_error.dart';
import '../../../core/platform/external_actions.dart';
import '../cab_booking_constants.dart';
import '../data/booking_repository.dart';
import '../domain/share_link.dart';
import 'booking_flow_provider.dart';

/// What happened when the customer tried to share or stop sharing.
enum TripShareOutcome {
  shared,
  stopped,
  noActiveTrip,
  notAvailable,
  rideEnded,
  notConfigured,
  failed,
  stopFailed,
}

/// User-facing message for an outcome; null when nothing needs saying
/// (the share sheet itself was the feedback).
String? tripShareMessage(TripShareOutcome outcome) => switch (outcome) {
      TripShareOutcome.shared => null,
      TripShareOutcome.stopped => TripShareStrings.stopped,
      TripShareOutcome.noActiveTrip => TripShareStrings.noActiveTrip,
      TripShareOutcome.notAvailable => TripShareStrings.notAvailable,
      TripShareOutcome.rideEnded => TripShareStrings.rideEnded,
      TripShareOutcome.notConfigured => TripShareStrings.notConfigured,
      TripShareOutcome.failed => TripShareStrings.failed,
      TripShareOutcome.stopFailed => TripShareStrings.stopFailed,
    };

class TripShareState {
  const TripShareState({this.link, this.busy = false});

  /// The active live link this app created (or got back) for a ride.
  final TripShareLink? link;
  final bool busy;

  /// The customer is sharing [rideId] live.
  bool isSharing(String? rideId) => rideId != null && link?.rideId == rideId;
}

final tripShareProvider = StateNotifierProvider<TripShareController, TripShareState>((ref) {
  return TripShareController(
    ref.watch(bookingRepositoryProvider),
    ref.watch(textSharerProvider),
  );
});

/// Live trip sharing (docs/RIDE_COMPLETION_SHARING_SUPPORT_CASH.md 7.4):
/// creates the link through the ride service, opens the share sheet with it
/// and remembers it so the customer can stop sharing.
class TripShareController extends StateNotifier<TripShareState> {
  TripShareController(this._repository, this._sharer) : super(const TripShareState());

  final BookingRepository _repository;
  final TextSharer _sharer;

  /// Shares the current ride of [flow]. Only offered while a driver is on the
  /// ride (DRIVER_ASSIGNED..RIDE_STARTED or EARLY_DROP_REQUESTED).
  Future<TripShareOutcome> share(BookingFlowState flow) async {
    final rideId = flow.rideId;
    if (rideId == null || rideId.isEmpty) return TripShareOutcome.noActiveTrip;
    if (!RideStatuses.shareable.contains(flow.rideStatus)) return TripShareOutcome.notAvailable;
    if (state.busy) return TripShareOutcome.failed;
    state = TripShareState(link: state.link, busy: true);
    try {
      // The ride service returns the active link when there is one, so asking again is safe and confirms it still works.
      final link = await _repository.createShareLink(rideId);
      if (link.url.isEmpty) {
        state = TripShareState(link: state.link);
        return TripShareOutcome.failed;
      }
      state = TripShareState(link: link);
      final assignment = flow.driverAssignment;
      await _sharer.share(
        TripShareStrings.message(
          url: link.url,
          driverName: assignment?.driverName,
          // The plate only: vehicleType is a backend code, not something to put in a message.
          vehicle: assignment?.vehicleNumber,
        ),
        subject: TripShareStrings.subject,
      );
      return TripShareOutcome.shared;
    } catch (error) {
      if (ApiError.matches(error, RideErrorCodes.invalidStateHttpStatus, RideErrorCodes.invalidState)) {
        state = const TripShareState();
        return TripShareOutcome.rideEnded;
      }
      state = TripShareState(link: state.link);
      if (ApiError.matches(error, RideErrorCodes.shareNotConfiguredHttpStatus, RideErrorCodes.shareNotConfigured)) {
        return TripShareOutcome.notConfigured;
      }
      return TripShareOutcome.failed;
    }
  }

  /// Revokes the live link of [rideId] (idempotent on the server).
  Future<TripShareOutcome> stop(String rideId) async {
    if (state.busy) return TripShareOutcome.stopFailed;
    state = TripShareState(link: state.link, busy: true);
    try {
      await _repository.revokeShareLink(rideId);
      state = const TripShareState();
      return TripShareOutcome.stopped;
    } catch (_) {
      state = TripShareState(link: state.link);
      return TripShareOutcome.stopFailed;
    }
  }
}
