/// The place a member's profile city is, as Rider_FranchiseService answers it,
/// and whether a franchise already covers it for this app.
class DemandPlace {
  const DemandPlace({
    required this.found,
    required this.covered,
    this.locationId,
    this.name,
  });

  /// No place to ask for (unknown city, or the lookup failed).
  static const DemandPlace none = DemandPlace(found: false, covered: false);

  factory DemandPlace.fromJson(Map<String, dynamic> json) => DemandPlace(
    found: json['found'] == true,
    covered: json['covered'] == true,
    locationId: json['locationId']?.toString(),
    name: json['name']?.toString(),
  );

  final bool found;
  final bool covered;
  final String? locationId;
  final String? name;

  /// Only a place that exists, has a name to show and no franchise covers
  /// gets the card.
  bool get worthAsking =>
      found &&
      !covered &&
      (locationId?.isNotEmpty ?? false) &&
      (name?.trim().isNotEmpty ?? false);
}

/// The profile place to look up: its city and, when known, its state.
typedef DemandPlaceQuery = ({String city, String? state});

/// One member's vote for one place (the member is part of the key so a
/// different account signed in on the same device starts afresh).
typedef DemandVoteKey = ({String profileId, String locationId});

/// Where a vote stands: [failed] may be retried; [unavailable] (refused:
/// place or application not offered, not allowed) may not and hides the card.
enum DemandVoteStatus { idle, sending, sent, failed, unavailable }
