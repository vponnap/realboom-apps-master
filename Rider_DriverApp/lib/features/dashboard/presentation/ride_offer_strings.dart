/// Driver-facing text of ride offers (this app has no localization framework; strings live here in one place).
class RideOfferStrings {
  const RideOfferStrings._();

  static const String acceptFailed = 'Could not accept this ride. Try again.';
  static const String timerExpiredReason = 'Request timer expired';
  static const String declinedFromPopupReason = 'Driver declined from popup';

  static const String expiredMessage = 'Ride request expired';
  static const String takenMessage = 'Ride accepted by another driver';
  static const String takenTitle = 'Ride unavailable';
  static const String takenBody = 'This ride was accepted by another driver.';
  static const String takenNotificationTitle = 'Ride Unavailable';
  static const String takenNotificationBody = 'This ride was accepted by another driver';

  static const String cancelledTitle = 'Ride cancelled';
  static const String cancelledNotificationTitle = 'Ride Cancelled';
  static const String cancelledBody = 'The customer cancelled this ride.';
  static const String noLongerAvailableBody = 'This ride request is no longer available.';

  /// Ride statuses (sent as the reason of a withdrawn offer) that mean the search ended, not that the customer cancelled.
  static const Set<String> searchEndedReasons = {'NO_DRIVER', 'EXPIRED'};

  /// What to tell the driver when an open offer is withdrawn because the ride ended with [reason].
  static String withdrawnBody(String? reason) {
    if (reason == null || reason.isEmpty) return cancelledBody;
    if (searchEndedReasons.contains(reason.toUpperCase())) return noLongerAvailableBody;
    if (reason.toUpperCase() == 'CANCELLED') return cancelledBody;
    return '$cancelledBody Reason: $reason';
  }
}
