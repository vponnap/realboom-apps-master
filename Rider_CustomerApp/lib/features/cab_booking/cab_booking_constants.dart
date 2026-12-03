/// Fixed vocabulary for the service-area part of cab booking
/// (docs/CITY_SERVICE_AREA_RADIUS_AND_FARES.md sections 7.4, 7.6 and 7.8):
/// backend error codes and the user-facing copy shown for them.
///
/// This app has no localization framework yet (all copy is English, see
/// WalletCreditsStrings for the same pattern), so every new string lives
/// here in one place, ready to move into the app's translation files when
/// localization is introduced. Backend codes, zone names and currency are
/// never translated.
library;

import '../../core/constants/app_constants.dart';

/// Error codes Rider_RideService returns (HTTP 422, standard error envelope)
/// when it refuses to create a ride for service-area reasons.
class RideAreaErrorCodes {
  const RideAreaErrorCodes._();

  static const String notServiceable = 'RIDE_NOT_SERVICEABLE';
  static const String dropOutsideArea = 'RIDE_DROP_OUTSIDE_AREA';
  static const String pickupRestricted = 'RIDE_PICKUP_RESTRICTED';

  /// The organization runs through franchises and none covers this city yet;
  /// shown like [notServiceable] (the customer sees no difference).
  static const String areaNotServed = 'RIDE_AREA_NOT_SERVED';

  /// HTTP status of a service-area refusal.
  static const int httpStatus = 422;

  /// Envelope fields that may carry the machine-readable code, in the order
  /// they are checked. The message fields are checked last, for a backend
  /// that puts the bare code into its message.
  static const List<String> codeFields = ['errorCode', 'code', 'error'];
  static const List<String> messageFields = ['errorMsg', 'message'];

  /// Where a refusal carries its details, and the fields of an
  /// [areaNotServed] refusal's place.
  static const String detailsField = 'object';
  static const String locationIdField = 'locationId';
  static const String applicationCodeField = 'applicationCode';
}

/// Rider_FranchiseService demand votes: "Ask for service here" in a place
/// no franchise serves yet. The person comes from the JWT; a repeated
/// request answers 200 and changes nothing.
class DemandVoteApi {
  const DemandVoteApi._();

  static const String votesPath = '/v1/franchise/demand-votes';

  /// The customer wants the service there (backend code, never translated).
  static const String customerIntent = 'CUSTOMER';
}

/// User-facing copy of the service-area states and fee lines.
class ServiceAreaStrings {
  const ServiceAreaStrings._();

  static const String notServiceableTitle =
      'We are not available in this area yet';
  static const String notServiceableBody =
      'Rides cannot be booked from this pickup point. Try a pickup inside our service area.';
  static const String askForService = 'Ask for service here';
  static const String askForServiceSending = 'Sending your request…';
  static const String askForServiceSent =
      'Thanks! We have noted that you want rides here.';
  static const String askForServiceFailed =
      'Could not send your request. Please try again.';
  static const String askForServiceUnavailable =
      'Requests for service cannot be sent for this area.';
  static const String pickupRestrictedTitle =
      'Pickups are not allowed at this spot';
  static const String pickupRestrictedBody =
      'Move the pickup pin to a nearby point and try again.';
  static const String dropOutsideAreaTitle =
      'Drop is outside our service area';
  static const String dropOutsideAreaBody =
      'Choose a drop point inside our service area.';

  /// Pickup-zone fee line; [zone] is the backend zone name, shown as-is.
  static String zonePickupFee(String? zone) =>
      zone == null ? 'Pickup zone fee' : '$zone pickup fee';

  /// Drop-zone fee line; [zone] is the backend zone name, shown as-is.
  static String zoneDropFee(String? zone) =>
      zone == null ? 'Drop zone fee' : '$zone drop fee';

  /// Outside-area fee line; [km] is the distance outside the area, if known.
  static String outsideAreaFee(String? km) => km == null
      ? 'Outside service area fee'
      : 'Outside service area fee ($km km)';

  /// Long-pickup notice; [amount] is the formatted maximum fee.
  static String longPickupNotice(String amount) =>
      'May include a pickup fee of up to $amount if the nearest driver is far';

  /// Ride details line label for a long-pickup fee already in the fare.
  static const String longPickupFeeLabel = 'Includes long pickup fee';

  /// Ride summary note; [amount] is the formatted fee already in the fare.
  static String longPickupFeeIncluded(String amount) =>
      'Includes a long pickup fee of $amount';
}

/// User-facing copy of a cash ride's payment state on the ride summary.
class CashPaymentStrings {
  const CashPaymentStrings._();

  /// [amount] is the formatted fare, e.g. "₹250".
  static String payInCashTitle(String amount) => "Pay the driver $amount by cash or by scanning the driver's UPI QR";
  static const String payInCashBody =
      'Your driver will confirm once the payment is received.';
  static const String paidInCashTitle = 'Paid in cash';

  /// [amount] is the formatted fare, e.g. "₹250".
  static String paidInCashBody(String amount) =>
      '$amount received by your driver. Your ride is complete.';
}

/// Labels for ride statuses shown in My Trips. Status codes come from the
/// backend and stay untranslated; codes without a label here are shown
/// humanised as they are.
class TripStatusStrings {
  const TripStatusStrings._();

  static const String completed = 'Completed';
  static const String paymentPending = 'Payment pending';
  static const String paymentFailed = 'Payment failed';
  static const String earlyDropRequested = 'Driver asked to end trip';
}

/// How often the ride summary re-reads a cash ride until the driver confirms
/// the cash (the socket push for it can be missed).
/// Text of the ride summary's "pay the driver by UPI" card (cash and UPI rides are paid to the driver directly).
class UpiDirectPaymentStrings {
  const UpiDirectPaymentStrings._();

  /// [amount] is the formatted fare, e.g. "₹250"; [driver] the driver's name.
  static String title(String amount, String driver) => 'Pay $amount to $driver';
  static const String body = "Scan the code with any UPI app, or tap the button to open one. It pays your driver's own UPI ID.";
  static String payButton(String amount) => 'Pay $amount by UPI';
  static String paysTo(String upiId) => 'Pays to $upiId';
  static const String driverFallback = 'your driver';
  static const String waitingForDriver = 'Your driver will confirm once the payment is received.';
  static const String noUpiApp = 'No UPI app could open the payment. Scan the code from another phone or pay in cash.';
  static const String qrLabel = "QR code to pay the driver's UPI ID";
  static const String paidTitle = 'Paid to your driver';

  /// Payment method subtitle on the booking screen.
  static const String methodSubtitle = 'Pay the driver by UPI (scan or tap)';
}

/// The `upi://pay` link the customer app opens (or shows as a QR code) to pay the driver's own UPI id.
class UpiPayConstants {
  const UpiPayConstants._();

  static const String scheme = 'upi://pay';
  static const String currency = 'INR';

  /// Brand shown in the payment note: "BestRide ride 1a2b3c4d" (the driver app's QR uses the same note).
  static const String notePrefix = 'BestRide ride';
  static const int rideIdNoteLength = 8;
  static const int amountDecimals = 2;
  static const double qrSize = 180;

  /// Widget keys (tests and the QA suite find elements by them).
  static const String cardKey = 'summary-upi-direct';
  static const String qrKey = 'summary-upi-direct-qr';
  static const String payButtonKey = 'summary-upi-direct-pay';
}

class CashPaymentConfig {
  const CashPaymentConfig._();

  static const Duration confirmationPollInterval = Duration(seconds: 5);
}

/// Event names of Rider_RideService's lifecycle frames on /topic/rides/{id}
/// (RideEventMessage.event) and of the matching pushes' `type`, as far as
/// this app reacts to them beyond re-reading the ride
/// (docs/RIDE_COMPLETION_SHARING_SUPPORT_CASH.md 7.3).
class RideLifecycleEvents {
  const RideLifecycleEvents._();

  static const String earlyDropRequested = 'EARLY_DROP_REQUESTED';
  static const String earlyDropAccepted = 'EARLY_DROP_ACCEPTED';
  static const String earlyDropDeclined = 'EARLY_DROP_DECLINED';
  static const String earlyDropAutoAccepted = 'EARLY_DROP_AUTO_ACCEPTED';
  static const String earlyDropAutoDeclined = 'EARLY_DROP_AUTO_DECLINED';
  static const String paymentCompleted = 'PAYMENT_COMPLETED';
  static const String paymentFailed = 'PAYMENT_FAILED';

  // docs/RIDE_FLOW_FIXES_2026-11.md section 3.
  static const String driverNearby = 'DRIVER_NEARBY';
  static const String driverArrived = 'DRIVER_ARRIVED';
  static const String driverAtPickup = 'DRIVER_AT_PICKUP';
  static const String waitingChargeStarted = 'WAITING_CHARGE_STARTED';
  static const String rideStarted = 'RIDE_STARTED';
  static const String rideCompleted = 'RIDE_COMPLETED';
  static const String paymentPending = 'PAYMENT_PENDING';
  static const String rideClosed = 'RIDE_CLOSED';
  static const String disputeOpened = 'RIDE_DISPUTE_OPENED';
  static const String disputeResolved = 'RIDE_DISPUTE_RESOLVED';

  /// Nobody accepted the ride in time (frame); the push of the same outcome is NO_DRIVER_FOUND.
  static const String noDriver = 'NO_DRIVER';
  static const String noDriverFound = 'NO_DRIVER_FOUND';

  /// The early drop was accepted (by the customer or by the timeout): the ride is completed.
  static const Set<String> earlyDropCompleted = {earlyDropAccepted, earlyDropAutoAccepted};

  /// The early drop was declined (by the customer or by the timeout): the trip goes on.
  static const Set<String> earlyDropRejected = {earlyDropDeclined, earlyDropAutoDeclined};

  static const Set<String> earlyDrop = {
    earlyDropRequested,
    earlyDropAccepted,
    earlyDropDeclined,
    earlyDropAutoAccepted,
    earlyDropAutoDeclined,
  };
}

/// Ride-service error codes (standard envelope `errorCode`) the ride screens
/// react to.
class RideErrorCodes {
  const RideErrorCodes._();

  /// The ride is no longer in a state that allows the call (e.g. the early
  /// drop was already decided, or the trip ended before a share link).
  static const String invalidState = 'RIDE_INVALID_STATE';
  static const int invalidStateHttpStatus = 409;

  /// The live tracking page is not set up for this deployment.
  static const String shareNotConfigured = 'RIDE_SHARE_NOT_CONFIGURED';
  static const int shareNotConfiguredHttpStatus = 503;
}

/// Copy of the "driver wants to end the trip here" sheet.
class EarlyDropStrings {
  const EarlyDropStrings._();

  static const String title = 'Your driver wants to end the trip here';
  static const String body =
      'If you agree, the trip ends at your current spot. You still pay the fare estimated at booking.';

  /// [amount] is the formatted fare, e.g. "₹250".
  static String fare(String amount) => 'Fare: $amount';
  static const String fareUnknown = 'Fare: as estimated at booking';

  /// [time] is the remaining time, e.g. "0:45".
  static String countdown(String time) => 'Answer within $time';
  static const String expired = 'Waiting for the ride to update...';
  static const String accept = 'End trip here';
  static const String decline = 'Continue to my drop';
  static const String acceptFailed = 'Could not end the trip. Please try again.';
  static const String declineFailed = 'Could not send your answer. Please try again.';
  static const String alreadyDecided = 'This request was already answered. Your ride has been updated.';
  static const String declinedNotice = 'The trip continues to your drop.';
  static const String mapMarkerLabel = 'Requested drop point';

  /// Notification shown when the request arrives.
  static const String notificationTitle = 'Driver wants to end the trip';
  static const String notificationBody = 'Open the app to accept or continue to your drop.';
}

/// How often the ride is re-read while an early-drop request waits for the
/// customer's answer (7.3: a lost frame must never block the app).
class EarlyDropConfig {
  const EarlyDropConfig._();

  static const Duration pollInterval = Duration(seconds: 3);
}

/// Copy of live trip sharing.
class TripShareStrings {
  const TripShareStrings._();

  static const String share = 'Share trip';
  static const String sharing = 'Sharing...';
  static const String stop = 'Stop sharing';
  static const String subject = 'Track my ride live';

  /// Message sent through the share sheet. [url] is the tracking link; the
  /// driver and vehicle lines are added only when known.
  static String message({required String url, String? driverName, String? vehicle}) => [
        'Track my ride live: $url',
        if (driverName != null && driverName.trim().isNotEmpty) 'Driver: ${driverName.trim()}',
        if (vehicle != null && vehicle.trim().isNotEmpty) 'Vehicle: ${vehicle.trim()}',
      ].join('\n');

  static const String notAvailable = 'Live sharing is available once a driver is assigned, until the trip ends.';
  static const String noActiveTrip = 'No active trip is available to share';
  static const String viewTrips = 'View trips';
  static const String rideEnded = 'This trip can no longer be shared.';
  static const String notConfigured = 'Trip sharing is not set up yet. Please contact support.';
  static const String failed = 'Could not create the sharing link. Please try again.';
  static const String stopped = 'Live sharing stopped';
  static const String stopFailed = 'Could not stop sharing. Please try again.';
  static const String safetySubtitleActive = 'Send a live tracking link';
  static const String safetySubtitleSharing = 'Live link active - tap to share again';
  static const String safetySubtitleIdle = 'Available during a ride';
}

/// Copy of the in-ride chat and call with the driver.
class RideChatStrings {
  const RideChatStrings._();

  static const String loadFailed = 'Could not load messages. Retrying...';
  static const String sendFailed = 'Failed to send message. Try again.';
  static const String callNotAllowed = 'Calling is not available at this stage of the ride.';
  static const String callFailed = 'Could not start the call. Please try again.';
  static const String micUnavailable = 'Could not access the microphone for the call.';
  static const String sessionExpired = 'Your session has expired. Please sign in again.';
  static const String retry = 'Retry';
}

/// Copy of the "finding / meeting your driver" screen.
class LocateDriverStrings {
  const LocateDriverStrings._();

  static const String callContactFailed = 'Could not start a call to your emergency contact.';
}

/// Copy of the driver search: the elapsed-time line while searching and the "nobody accepted" outcome (NO_DRIVER).
class SearchingStrings {
  const SearchingStrings._();

  /// "Searching for 01:05", [elapsed] as minutes:seconds.
  static String searchingFor(Duration elapsed) {
    final total = elapsed.isNegative ? 0 : elapsed.inSeconds;
    final minutes = (total ~/ 60).toString().padLeft(2, '0');
    final seconds = (total % 60).toString().padLeft(2, '0');
    return 'Searching for $minutes:$seconds';
  }

  static const String usuallyTakes = 'Drivers usually accept within a few minutes.';
  static const String headerStatus = 'Not booked';
  static const String headerTitle = 'No driver found';
  static const String headerBody = 'Your ride request has ended.';
  static const String noDriverTitle = 'Unable to book your ride';
  static const String noDriverBody = 'No drivers accepted. Please try again.';
  static const String tryAgain = 'Try again';
  static const String cancel = 'Cancel';
  static const String retrying = 'Booking again...';
  static const String retryFailed = 'Could not book your ride again. Please try again.';

  /// Reason sent when a search the app gave up on is cancelled before booking again.
  static const String giveUpCancelReason = 'No driver found';
}

/// Timing of the driver search on this side.
class SearchingConfig {
  const SearchingConfig._();

  /// The server ends a search after `ride.search.noDriverTimeoutSeconds` (180 to 300 s) plus its sweep interval; if the
  /// app still has no answer this long after booking (server or network down), it stops the spinner and offers a retry.
  static const Duration clientGiveUp = Duration(seconds: 330);
}

/// Copy of the ride lifecycle notifications added in docs/RIDE_FLOW_FIXES_2026-11.md (used when the push carries no
/// notification text of its own, and for the socket frames).
class RidePushStrings {
  const RidePushStrings._();

  static const String driverNearbyTitle = 'Your driver is nearby';

  /// [meters] is the driver's distance from the pickup.
  static String driverNearbyBody(int? meters) => meters == null || meters <= 0
      ? 'Your driver is almost at your pickup point.'
      : 'Your driver is about $meters m from your pickup point.';
  static const String waitingChargeTitle = 'Waiting charges have started';

  /// [rate] is the formatted rate, e.g. "₹2".
  static String waitingChargeBody(String? rate) => rate == null
      ? 'Your free waiting time is over. Please meet your driver.'
      : 'Your free waiting time is over. Waiting is charged at $rate per minute.';
  static const String rideCompletedTitle = 'Ride completed';
  static const String paymentPendingTitle = 'Payment due';

  /// [amount] is the formatted fare, or null when unknown.
  static String paymentPendingBody(String? amount) =>
      amount == null ? 'Your trip has ended. Please complete the payment.' : 'Your trip has ended. Fare: $amount.';
  static const String paymentCompletedTitle = 'Payment received';
  static String paymentCompletedBody(String? amount) =>
      amount == null ? 'Thank you, your payment was received.' : 'Thank you, $amount was received.';
  static const String paymentFailedTitle = 'Payment failed';
  static const String paymentFailedBody = 'Your payment did not go through. Open the app to try again.';
  static const String rideClosedTitle = 'Trip closed';
  static const String rideClosedBody = 'Your trip is complete. Thank you for riding with us.';
  static const String earlyDropOutcomeTitle = 'Trip update';
  static const String earlyDropAcceptedBody = 'The trip ended at the requested point.';
  static const String earlyDropDeclinedBody = 'The trip continues to your drop.';
  static const String disputeOpenedTitle = 'Trip under review';
  static const String disputeOpenedBody = 'Our support team is reviewing this trip.';
  static const String disputeResolvedTitle = 'Trip review complete';
  static const String disputeResolvedBody = 'Our support team has reviewed your trip. Open the app for details.';
}

/// Copy of the driver-nearby banner (F1).
class DriverNearbyStrings {
  const DriverNearbyStrings._();

  /// [meters] is the distance from the pickup, when known.
  static String banner(int? meters) =>
      meters == null || meters <= 0 ? 'Your driver is nearby' : 'Your driver is nearby ($meters m)';
}

/// Copy of the waiting timer and the waiting charge line (F2).
class WaitingStrings {
  const WaitingStrings._();

  static const String driverArrived = 'Driver has arrived';

  /// [time] is the remaining free time as m:ss.
  static String freeWaitingLeft(String time) => 'Free waiting time left: $time';

  /// [rate] is the formatted rate per minute or null when unknown; [minutes] the started minutes charged so far.
  static String charging(String? rate, int minutes) => rate == null
      ? 'Waiting charges apply: $minutes min so far'
      : 'Waiting charges: $rate/min, $minutes min so far';
  static const String fareLine = 'Waiting charge';

  /// Ride summary note; [amount] is the formatted waiting charge already in the fare.
  static String includedInFare(String amount) => 'Includes a waiting charge of $amount';

  /// Fare breakdown line with the charged minutes, when known.
  static String fareLineWithMinutes(int? minutes) =>
      minutes == null || minutes <= 0 ? fareLine : 'Waiting charge ($minutes min)';
}

/// Copy of an early-drop dispute on the ride summary (F3).
class RideDisputeStrings {
  const RideDisputeStrings._();

  static const String openTitle = 'Trip under review';
  static const String openBody = 'Our support team is reviewing this trip.';
  static const String resolvedTitle = 'Trip review complete';

  /// Outcome label per dispute status code; an unknown code falls back to [resolvedGeneric].
  static const Map<String, String> outcomes = {
    'RESOLVED_ACCEPTED': 'The early end of the trip was confirmed.',
    'RESOLVED_ADJUSTED': 'The fare was adjusted.',
    'RESOLVED_REFUNDED': 'The fare was refunded.',
  };
  static const String resolvedGeneric = 'Our support team has resolved this trip.';
  static String outcome(String status) => outcomes[status] ?? resolvedGeneric;

  /// [amount] is the formatted final fare.
  static String finalFare(String amount) => 'Final fare: $amount';
}

/// Honest copy of the driver search while no driver has been notified yet (9.7): "still searching" at first, "no
/// drivers nearby yet" only after [SearchingConfig.noDriversNearbyAfter].
class SearchProgressStrings {
  const SearchProgressStrings._();

  static const String searching = 'Searching for drivers near you...';
  static const String searchingBody = 'This usually takes a minute. You can cancel at any time.';
  static const String noneYetTitle = 'No drivers nearby yet';
  static const String noneYetBody = 'We are still looking. You will be notified as soon as a driver accepts.';

  /// [count] drivers were asked so far.
  static String notified(int count) => '$count driver${count == 1 ? '' : 's'} notified';
  static const String waitingForAccept = 'Waiting for a driver to accept your request...';

  /// [count] available vehicles are shown on the map around the pickup.
  static String nearbyOnMap(int count) =>
      count == 0 ? 'Looking for drivers around your pickup' : '$count vehicle${count == 1 ? '' : 's'} around your pickup';
}

/// Timing and size of the "Finding your driver" map (9.7).
class FindingDriverConfig {
  const FindingDriverConfig._();

  /// Before this, "0 drivers notified" from the first dispatch wave still reads as "searching".
  static const Duration noDriversNearbyAfter = Duration(seconds: 60);

  /// How often the vehicles around the pickup are re-read while searching.
  static const Duration nearbyRefreshInterval = Duration(seconds: 15);
  static const double mapHeight = 260;
  static const double mapZoom = 15;
}

/// Customer cancellation with a reason (9.8): `GET /api/v1/ride/cancellation-reasons`, sent as `cancellationReason`.
class CancelRideConfig {
  const CancelRideConfig._();

  /// Statuses the ride service lets a customer cancel from (RideService.cancel: freely before the driver is on the
  /// way, with the configured fee from DRIVER_ARRIVING; never once the trip has started).
  static const Set<String> cancellableStatuses = {
    RideStatuses.localPending,
    RideStatuses.created,
    RideStatuses.searching,
    RideStatuses.driverAssigned,
    RideStatuses.driverAccepted,
    RideStatuses.driverArriving,
  };

  /// Cancelling from these may cost the customer the configured cancellation fee.
  static const Set<String> feeStatuses = {RideStatuses.driverArriving};

  /// Catalog `appliesTo` values a customer sees.
  static const Set<String> customerAudiences = {'RIDER', 'BOTH'};

  /// Code of the free-text reason; always offered, even when the catalog cannot be read.
  static const String otherCode = 'OTHER';

  /// Body field of POST /rides/{id}/cancel that carries the reason.
  static const String reasonField = 'cancellationReason';
  static const int maxOtherLength = 300;
}

/// Copy of the cancel-with-reason sheet and its outcome.
class CancelRideStrings {
  const CancelRideStrings._();

  static const String button = 'Cancel ride';
  static const String title = 'Why are you cancelling?';
  static const String otherLabel = 'Other';
  static const String otherHint = 'Tell us why you are cancelling';
  static const String otherRequired = 'Please tell us the reason';
  static const String confirm = 'Cancel ride';
  static const String keep = 'Keep my ride';
  static const String feeWarning = 'Your driver is already on the way, so a cancellation fee may be charged.';
  static const String cancelled = 'Ride cancelled';

  /// [amount] is the formatted fee, e.g. "₹50".
  static String cancelledWithFee(String amount) => 'Ride cancelled. A cancellation fee of $amount applies.';
  static const String failed = 'Could not cancel the ride. Please try again.';
}

/// Copy of "Need help with this ride" (9.10).
class RideHelpStrings {
  const RideHelpStrings._();

  static const String button = 'Need help with this ride';
  static const String subtitle = "We're a tap away";
}

/// Post-ride rating (9.9): shown once per ride, remembered after Submit or Skip.
class RideRatingConfig {
  const RideRatingConfig._();

  /// SharedPreferences key of the ride ids already rated or skipped on this device.
  static const String handledRidesKey = 'ride_rating_handled_ids';

  /// Only the most recent ride ids are kept.
  static const int maxRemembered = 100;

  /// The summary waits this long before offering the rating sheet.
  static const Duration promptDelay = Duration(milliseconds: 1200);
}

/// Copy of the post-ride rating sheet.
class RideRatingStrings {
  const RideRatingStrings._();

  static const String title = 'How was your ride?';

  /// [driver] is the driver's name.
  static String subtitle(String driver) => 'Rate your experience with $driver';
  static const String rateDriver = 'Rate your driver';
  static const String rated = 'Thanks for rating this ride';
  static const String skip = 'Skip';
  static const String submit = 'Submit';
  static const String commentHint = 'Add a comment (optional)';
  static const List<String> quickTags = ['Great driver', 'Very punctual', 'Clean vehicle', 'Safe ride'];
  static const List<String> starLabels = ['', 'Terrible', 'Bad', 'Okay', 'Good', 'Excellent'];
}
