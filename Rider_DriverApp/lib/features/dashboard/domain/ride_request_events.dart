/// What the driver did with a ride offer, as recorded by `DashboardRepository.recordRideRequestEvent`.
class RideRequestEvents {
  const RideRequestEvents._();

  static const String declined = 'DECLINED';

  /// The offer's timer ran out on the driver's screen.
  static const String missed = 'MISSED';

  /// Events that hand the offer back to Rider_DispatchService (POST /dispatch/offers/{rideId}/decline).
  static const Set<String> _declining = {declined, missed};

  static bool declinesOffer(String eventType) => _declining.contains(eventType);
}

/// Event names on the driver's offers topic (/topic/drivers/{driverId}/offers), as Rider_DispatchService sends them.
class RideOfferFrames {
  const RideOfferFrames._();

  static const String offer = 'ride_offer';
  static const String taken = 'ride_taken';
  static const String cancelled = 'ride_cancelled_by_user';

  /// The offer timed out unanswered on the server; the ride went to the next driver.
  static const String expired = 'offer_expired';

  /// Frames that end the driver's open offer of a ride.
  static const Set<String> ending = {taken, cancelled, expired};

  /// Frames this topic handles (an untagged payload counts as an offer).
  static const Set<String> handled = {offer, taken, cancelled, expired};
}
