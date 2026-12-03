/// Wire constants for the "Ask for service here" card (Rider_FranchiseService
/// demand votes, see docs/OPERATING_MODEL_DESIGN.md section 5). Paths are
/// relative to `AppConfig.franchiseServiceBaseUrl` (`<gateway>/api`). The
/// organization and the member come from the JWT, never from the request.
/// UI copy lives in the ARB files (`demandPrompt*` keys in lib/l10n).
library;

abstract final class DemandVoteApi {
  /// Which place a city is, and whether a franchise covers it for this app
  /// (privilege FRANCHISE_DEMAND_PLACE_READ).
  static const String placePath = '/v1/franchise/demand-votes/place';

  /// Records the member's vote (privilege FRANCHISE_DEMAND_VOTE_CREATE):
  /// 201 when new, 200 when already asked (nothing changes).
  static const String votesPath = '/v1/franchise/demand-votes';

  static const String applicationCodeParam = 'applicationCode';
  static const String cityParam = 'city';
  static const String stateParam = 'state';

  static const String applicationCodeField = 'applicationCode';
  static const String locationIdField = 'locationId';
  static const String intentField = 'intent';
  static const String requestObjectField = 'requestObject';
  static const String responseObjectField = 'responseObject';

  /// A member wants the service in their place.
  static const String customerIntent = 'CUSTOMER';

  /// 4xx answers worth trying the vote again on (timeout, rate limit). Any
  /// other 4xx is a refusal (place switched off, application not used by the
  /// organization, not allowed) and withdraws the card instead.
  static const Set<int> retryableClientStatuses = {408, 429};
}
