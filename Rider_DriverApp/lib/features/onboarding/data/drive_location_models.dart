/// Data of the "Where will you drive?" step of driver self-registration: the organization the
/// applicant joins and, optionally, the franchise (one per city) they drive for.
library;

/// An organization open for public self-signup, as returned by Rider_UAM's
/// `GET /identity/auth/signup-organizations`. Only the public [code] and display [name] exist on
/// purpose: the internal tenant id is never sent to, or accepted from, a client.
class SignupOrganization {
  const SignupOrganization({required this.code, required this.name});

  factory SignupOrganization.fromJson(Map<String, dynamic> json) {
    final code = json['code']?.toString() ?? '';
    final name = json['name']?.toString() ?? '';
    return SignupOrganization(code: code, name: name.isEmpty ? code : name);
  }

  final String code;
  final String name;

  @override
  bool operator ==(Object other) => other is SignupOrganization && other.code == code && other.name == name;

  @override
  int get hashCode => Object.hash(code, name);
}

/// One franchise a new driver may join, from Rider_OnboardingService's
/// `GET /{type}/franchise-options?organizationCode=...`.
class FranchiseOption {
  const FranchiseOption({
    required this.franchiseId,
    required this.code,
    required this.name,
    required this.cityId,
    required this.cityName,
  });

  factory FranchiseOption.fromJson(Map<String, dynamic> json) {
    final code = json['code']?.toString() ?? '';
    final name = json['name']?.toString() ?? '';
    final cityId = json['cityId']?.toString() ?? '';
    final cityName = json['cityName']?.toString() ?? '';
    return FranchiseOption(
      franchiseId: json['franchiseId']?.toString() ?? '',
      code: code,
      name: name.isEmpty ? code : name,
      cityId: cityId,
      cityName: cityName.isEmpty ? cityId : cityName,
    );
  }

  final String franchiseId;
  final String code;
  final String name;
  final String cityId;
  final String cityName;
}

/// A city and the franchises that run rides in it.
class FranchiseCity {
  const FranchiseCity({required this.cityId, required this.cityName, required this.franchises});

  final String cityId;
  final String cityName;
  final List<FranchiseOption> franchises;

  /// Groups [options] by city, cities sorted by name (case-insensitive) and franchises by name
  /// inside each city. Options without a franchise id are dropped (nothing to send).
  static List<FranchiseCity> group(List<FranchiseOption> options) {
    final byCity = <String, List<FranchiseOption>>{};
    final names = <String, String>{};
    for (final option in options) {
      if (option.franchiseId.isEmpty) continue;
      byCity.putIfAbsent(option.cityId, () => []).add(option);
      names.putIfAbsent(option.cityId, () => option.cityName);
    }
    int byName(String a, String b) => a.toLowerCase().compareTo(b.toLowerCase());
    final cities = byCity.entries
        .map((e) => FranchiseCity(
              cityId: e.key,
              cityName: names[e.key] ?? e.key,
              franchises: List.unmodifiable(e.value..sort((a, b) => byName(a.name, b.name))),
            ))
        .toList()
      ..sort((a, b) => byName(a.cityName, b.cityName));
    return List.unmodifiable(cities);
  }
}

/// What the applicant answered: both null means "no organization question was asked, company-run".
class DriveLocationChoice {
  const DriveLocationChoice({this.organizationCode, this.franchiseId, this.cityName});

  /// Public organization code; null when no organization was offered.
  final String? organizationCode;

  /// Name of the picked city (sent when loading the form's schema); null when no city was picked.
  final String? cityName;

  /// The chosen franchise; null for company-run (no franchise).
  final String? franchiseId;
}
