/// User-visible text of the arrive / complete / early-drop flows. The driver
/// app has no localization setup yet, so these stay English here (same
/// pattern as TripSummaryStrings) until one exists.
class TripActionStrings {
  const TripActionStrings._();

  /// "350 m" under a kilometre, "1.2 km" above.
  static String distance(double meters) =>
      meters < 1000 ? '${meters.round()} m' : '${(meters / 1000).toStringAsFixed(1)} km';

  static String fromPickup(double meters) => 'You are ${distance(meters)} from the pickup';
  static String fromDrop(double meters) => 'You are ${distance(meters)} from the drop';
  static const String nearPickup = 'You are at the pickup';
  static const String nearDrop = 'You are at the drop';
  static const String distanceUnknown = 'Waiting for GPS to show the distance';

  // Navigation (B1): one button per phase, pickup before the OTP, drop after it.
  static const String navigateToPickup = 'Navigate to pickup';
  static const String navigateToDrop = 'Navigate to drop';
  static const String navigationUnavailable = 'Unable to open maps navigation.';
  static String etaTo(double minutes, double km, String target) =>
      '${minutes.round()} min · ${km.toStringAsFixed(1)} km to $target';
  static const String targetPickup = 'pickup';
  static const String targetDrop = 'drop';

  // Waiting at the pickup (F2)
  static String freeWaitingLeft(Duration left) {
    final minutes = left.inMinutes;
    final seconds = (left.inSeconds % 60).toString().padLeft(2, '0');
    return 'Free waiting: $minutes:$seconds left';
  }

  /// [rate] and [amount] below are already formatted with their currency (Money.format).
  static String waitingCharge(String rate, int minutes) =>
      'Waiting charge $rate/min - $minutes min';
  static String waitingChargeNoRate(int minutes) => 'Waiting charge applies - $minutes min';
  static String waitingChargeSoFar(String amount) => '$amount so far, added to the fare when the trip starts.';
  static const String waitingTitle = 'Waiting at pickup';

  // Arrive
  static const String arrived = "I've Arrived";
  static const String arriving = 'Marking arrived...';
  static const String enterOtpAndStart = 'Enter OTP & Start';
  static const String arriveFarTitle = 'Not at the pickup yet?';
  static String arriveFarMessage(double meters) =>
      '${fromPickup(meters)}. Mark as arrived anyway? The server checks your position.';
  static const String arriveAnyway = 'Mark Arrived';
  static const String notYet = 'Not Yet';

  // Complete
  static const String completeTitle = 'Complete Trip?';
  static const String completeMessage = 'Confirm you have reached the drop location and the trip is finished.';
  static String completeFarMessage(double meters) =>
      '${fromDrop(meters)}. Complete the trip here? The customer may be asked to confirm.';
  static const String completeConfirm = 'Complete Trip';

  // Early drop
  static const String earlyDropAction = 'Customer wants to get down here';
  static const String earlyDropTitle = 'Customer wants to get down here?';
  static const String earlyDropMessage =
      'We will ask the customer to confirm ending the trip here. The fare stays the estimated fare.';
  static String earlyDropFarMessage(double meters) =>
      '${fromDrop(meters)}. Does the customer want to get down here? We will ask them to confirm.';
  static const String earlyDropConfirm = 'Ask Customer';
  static const String earlyDropRequesting = 'Asking customer...';
  static const String earlyDropWaitingTitle = 'Waiting for the customer';
  static const String earlyDropWaitingBody =
      'The customer is asked to confirm ending the trip here (app, SMS, then a phone call). '
      'Without an answer the trip is completed and support reviews the fare.';
  /// The customer has minutes to answer (default 180 s), so show "2:45" from a minute up.
  static String earlyDropCountdown(int seconds) => seconds < 60
      ? 'Time left: ${seconds}s'
      : 'Time left: ${seconds ~/ 60}:${(seconds % 60).toString().padLeft(2, '0')}';
  static const String earlyDropCheckingResult = 'Time is up. Checking the result...';
  static const String earlyDropDeclined = 'The customer wants to continue. Please drive to the drop.';
  static const String earlyDropAutoDeclined = 'The customer did not answer. Please continue the trip to the drop.';
  static const String earlyDropCancelled = 'This ride was cancelled.';
  static const String earlyDropAccepted = 'The customer agreed to end the trip here.';
  static const String earlyDropEscalated = 'Trip completed. Support will review the fare.';
  static const String disputeResolved = 'Support has reviewed the fare of this trip.';

  // Location reason picker
  static const String reasonTitle = 'Location not available';
  static const String reasonBody = 'Your position could not be read. Tell us why so the trip can continue.';
  static const String reasonServerBody = 'The server needs your position to continue. Tell us why it is missing.';
  static const String reasonGpsUnavailable = 'GPS is not working';
  static const String reasonPickupPinWrong = 'The pickup pin is in the wrong place';
  static const String reasonDropPinWrong = 'The drop pin is in the wrong place';
  static const String reasonOther = 'Other';
  static const String reasonNoteHint = 'Describe the problem';
  static const String reasonNoteRequired = 'Please describe the problem.';
  static const String reasonContinue = 'Continue';
  static const String cancel = 'Cancel';

  // Server answers
  static const String overrideNotAllowed =
      'Your position is required here. Turn on GPS (and allow location for this app) and try again.';
  static const String notAssignedDriver = 'This ride is not assigned to you.';
  static const String invalidState = 'This ride has already moved on. Refresh and try again.';
  static const String locationStillRequired = 'The server still needs your position. Turn on GPS and try again.';
  static const String network = 'Could not reach the server. Check your connection and try again.';
  static String failedWithStatus(int status) => 'Something went wrong (error $status). Please try again.';
  static const String failed = 'Something went wrong. Please try again.';

  // In-ride chat / call
  static const String callFailed = 'Could not start the call. Please try again.';
  static const String callSessionMissing = 'Your session has expired. Please sign in again to call.';
  static const String chatSessionMissing = 'Your session has expired. Please sign in again to chat.';
}
