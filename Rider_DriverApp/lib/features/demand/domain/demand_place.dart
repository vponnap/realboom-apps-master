/// The place a point is in, as Rider_FranchiseService answers it, and whether
/// a franchise already covers it for the ride application.
class DemandPlace {
  const DemandPlace({
    required this.found,
    required this.covered,
    this.locationId,
    this.name,
  });

  factory DemandPlace.fromJson(Map<String, dynamic> json) => DemandPlace(
        found: json['found'] == true,
        covered: json['covered'] == true,
        locationId: json['locationId'] as String?,
        name: json['name'] as String?,
      );

  final bool found;
  final bool covered;
  final String? locationId;
  final String? name;

  /// Only a place that exists and no franchise covers gets the prompt.
  bool get worthAsking => found && !covered && (locationId?.isNotEmpty ?? false);
}
