/// Fixed vocabulary of the arrive / start / complete / early-drop calls of
/// Rider_RideService (docs/RIDE_COMPLETION_SHARING_SUPPORT_CASH.md, section 7).
/// These are wire values: never translate or rename them.
library;

import '../../../core/constants/app_constants.dart';

/// `errorCode` values the ride service returns for the trip actions.
class RideErrorCodes {
  const RideErrorCodes._();

  static const String notAtPickup = 'RIDE_NOT_AT_PICKUP';
  static const String notAtDrop = 'RIDE_NOT_AT_DROP';
  static const String locationRequired = 'RIDE_LOCATION_REQUIRED';
  static const String overrideNotAllowed = 'RIDE_LOCATION_OVERRIDE_NOT_ALLOWED';
  static const String notAssignedDriver = 'RIDE_NOT_ASSIGNED_DRIVER';
  static const String earlyDropConfirmationRequired = 'EARLY_DROP_CONFIRMATION_REQUIRED';
  static const String invalidState = 'RIDE_INVALID_STATE';

  /// Every code above, used to spot a code the server put inside its message text.
  static const List<String> all = [
    notAtPickup,
    notAtDrop,
    locationRequired,
    overrideNotAllowed,
    notAssignedDriver,
    earlyDropConfirmationRequired,
    invalidState,
  ];

  /// Envelope fields that may carry the code, in the order they are tried.
  static const List<String> codeFields = ['errorCode', 'code', 'error'];

  /// Envelope fields that may carry the human-readable message.
  static const List<String> messageFields = ['errorMsg', 'message'];

  /// Places the extra error fields (distanceMeters, radiusMeters) may sit in.
  static const List<String> detailFields = ['object', 'data', 'details'];
}

/// `overrideReason` values of the location fix (section 7.1).
class LocationOverrideReasons {
  const LocationOverrideReasons._();

  static const String gpsUnavailable = 'GPS_UNAVAILABLE';
  static const String pickupPinWrong = 'PICKUP_PIN_WRONG';
  static const String dropPinWrong = 'DROP_PIN_WRONG';
  static const String other = 'OTHER';
}

/// Groups of ride statuses ([RideStatuses]) the trip screens react to.
class TripStatusGroups {
  const TripStatusGroups._();

  static const String earlyDropRequested = RideStatuses.earlyDropRequested;

  /// The driver is on the way to (or waiting at) the pickup: navigate to the pickup.
  static const Set<String> toPickup = {
    RideStatuses.driverAssigned,
    RideStatuses.driverAccepted,
    RideStatuses.driverArriving,
    RideStatuses.driverAtPickup,
  };

  /// The driver is carrying the customer: resume to the live trip screen.
  static const Set<String> inTrip = {RideStatuses.rideStarted, RideStatuses.earlyDropRequested};

  /// The ride is finished (completed, being paid or closed).
  static const Set<String> finished = {
    RideStatuses.rideCompleted,
    RideStatuses.paymentPending,
    RideStatuses.paymentCompleted,
    RideStatuses.paymentFailed,
    RideStatuses.closed,
  };

  /// The driver has reached the pickup (or is already past it).
  static const Set<String> atOrPastPickup = {
    RideStatuses.driverAtPickup,
    RideStatuses.rideStarted,
    RideStatuses.earlyDropRequested,
  };

  static const String cancelled = RideStatuses.cancelled;
}

/// WebSocket events of `/topic/rides/{id}` the early-drop wait listens to.
class EarlyDropEvents {
  const EarlyDropEvents._();

  static const String requested = 'EARLY_DROP_REQUESTED';
  static const String accepted = 'EARLY_DROP_ACCEPTED';
  static const String declined = 'EARLY_DROP_DECLINED';
  static const String autoAccepted = 'EARLY_DROP_AUTO_ACCEPTED';
  static const String autoDeclined = 'EARLY_DROP_AUTO_DECLINED';
  static const String rideCompleted = 'RIDE_COMPLETED';
  static const String rideCancelled = 'RIDE_CANCELLED';

  /// The early drop was escalated: the trip is completed and ops review the fare (F3).
  static const String disputeOpened = 'RIDE_DISPUTE_OPENED';
  static const String disputeResolved = 'RIDE_DISPUTE_RESOLVED';
}

/// Ride events of the waiting-at-pickup flow (F2) on `/topic/rides/{id}` and in pushes.
class WaitingEvents {
  const WaitingEvents._();

  static const String driverAtPickup = 'DRIVER_AT_PICKUP';
  static const String driverArrived = 'DRIVER_ARRIVED';
  static const String waitingChargeStarted = 'WAITING_CHARGE_STARTED';

  static const Set<String> all = {driverAtPickup, driverArrived, waitingChargeStarted};
}

/// `disputeStatus` values of a ride (contract section 4); null means no dispute.
class DisputeStatuses {
  const DisputeStatuses._();

  static const String open = 'OPEN';
}

/// Client-side tuning of the trip actions. The real radius is a per-city server
/// setting the app cannot read, so [displayRadiusMeters] is only a hint: the
/// server's 422/409 answers decide.
class TripActionConfig {
  const TripActionConfig._();

  static const double displayRadiusMeters = 500;

  /// How long to wait for a fresh GPS fix before treating GPS as unavailable.
  static const Duration fixTimeout = Duration(seconds: 8);

  /// The fix is optional on start, so the OTP step waits less for it.
  static const Duration startFixTimeout = Duration(seconds: 5);

  /// A fix the screen already holds is reused when it is at most this old.
  static const Duration reuseFixMaxAge = Duration(seconds: 30);

  /// Section 7.3: apps re-read GET /rides/{id} every 3 s while waiting.
  static const Duration earlyDropPollInterval = Duration(seconds: 3);

  static const Duration countdownTick = Duration(seconds: 1);

  /// Longest note the driver may type for an OTHER override.
  static const int overrideNoteMaxLength = 200;
}
