/// Rider_FranchiseService demand votes, as the driver app uses them: "I want to
/// drive here" in a place no franchise runs rides in yet. The organization and
/// the driver come from the JWT.
class DemandApi {
  const DemandApi._();

  /// Which place a point is in, and whether a franchise covers it.
  static const String placePath = '/v1/franchise/demand-votes/place';

  /// Records the signed-in driver's vote.
  static const String votesPath = '/v1/franchise/demand-votes';

  /// The ride application (Rider_RideService rider.operator.application-code).
  static const String rideApplicationCode = 'BESTRIDE_RIDER_APP';

  /// The driver wants to work there.
  static const String providerIntent = 'PROVIDER';

  /// 4xx answers worth trying the vote again on (timeout, rate limit). Any other 4xx is a refusal (place switched off,
  /// application not used by the organization, not allowed): the card is withdrawn instead of offering a retry.
  static const Set<int> retryableClientStatuses = {408, 429};
}

/// Texts of the "I want to drive here" card.
class DrivePromptStrings {
  const DrivePromptStrings._();

  static const String title = 'Want to drive here?';
  static String body(String place) =>
      'Rides are not offered in $place yet. Tell us you want to drive here and we will plan for it.';
  static const String action = 'I want to drive here';
  static const String sending = 'Sending…';
  static String sent(String place) => 'Thanks, we have noted that you want to drive in $place.';
  static const String failed = 'Could not send it. Try again.';
}
