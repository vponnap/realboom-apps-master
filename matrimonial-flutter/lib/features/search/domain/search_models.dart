import '../../profile/domain/profile_enums.dart';

/// Bound to `SearchRequest` via query params on `GET /api/profiles/search`
/// — a GET with query params, never a request body.
class SearchFilters {
  const SearchFilters({
    this.name,
    this.minAge,
    this.maxAge,
    this.city,
    this.state,
    this.country,
    this.community,
    this.religion,
    this.education,
    this.profession,
    this.diet,
    this.familyType,
  });

  /// Case-insensitive partial match on a profile's full name — for looking
  /// someone up by name instead of browsing by criteria. Not a premium filter.
  final String? name;

  // No gender: the server always searches the viewer's opposite gender and
  // ignores anything a client sends, so offering it as a filter could only
  // mislead. It used to default to "Any", which is how same-gender profiles
  // ended up in results.
  final int? minAge;
  final int? maxAge;
  final String? city;
  final String? state;
  final String? country;
  final String? community;
  final String? religion;
  final String? education;
  final String? profession;
  final Diet? diet;
  final FamilyType? familyType;

  Map<String, dynamic> toQueryParameters({
    required int page,
    required int size,
  }) {
    return {
      if (name != null && name!.trim().isNotEmpty) 'name': name!.trim(),
      if (minAge != null) 'minAge': minAge,
      if (maxAge != null) 'maxAge': maxAge,
      if (city != null && city!.trim().isNotEmpty) 'city': city!.trim(),
      if (state != null && state!.trim().isNotEmpty) 'state': state!.trim(),
      if (country != null && country!.trim().isNotEmpty)
        'country': country!.trim(),
      if (community != null && community!.trim().isNotEmpty)
        'community': community!.trim(),
      if (religion != null && religion!.trim().isNotEmpty)
        'religion': religion!.trim(),
      if (education != null && education!.trim().isNotEmpty)
        'education': education!.trim(),
      if (profession != null && profession!.trim().isNotEmpty)
        'profession': profession!.trim(),
      if (diet != null) 'diet': diet!.apiValue,
      if (familyType != null) 'familyType': familyType!.apiValue,
      'page': page,
      'size': size,
    };
  }

  SearchFilters copyWith({
    String? name,
    bool clearName = false,
    int? minAge,
    int? maxAge,
    String? city,
    String? state,
    String? country,
    String? community,
    String? religion,
    String? education,
    String? profession,
    Diet? diet,
    bool clearDiet = false,
    FamilyType? familyType,
    bool clearFamilyType = false,
  }) {
    return SearchFilters(
      name: clearName ? null : (name ?? this.name),
      minAge: minAge ?? this.minAge,
      maxAge: maxAge ?? this.maxAge,
      city: city ?? this.city,
      state: state ?? this.state,
      country: country ?? this.country,
      community: community ?? this.community,
      religion: religion ?? this.religion,
      education: education ?? this.education,
      profession: profession ?? this.profession,
      diet: clearDiet ? null : (diet ?? this.diet),
      familyType: clearFamilyType ? null : (familyType ?? this.familyType),
    );
  }
}

/// `SearchResultResponse`.
class SearchResult {
  const SearchResult({
    required this.profileId,
    required this.fullName,
    required this.gender,
    required this.age,
    this.city,
    this.state,
    this.community,
    this.diet,
    this.primaryPhotoId,
  });

  final String profileId;
  final String fullName;
  final Gender gender;
  final int age;
  final String? city;
  final String? state;
  final String? community;
  final Diet? diet;

  /// First photo of the profile, when it has one — lets listing cards show a
  /// real image. Null falls back to ProfilePhoto's placeholder.
  final String? primaryPhotoId;

  factory SearchResult.fromJson(Map<String, dynamic> json) => SearchResult(
    profileId: json['profileId'] as String,
    fullName: json['fullName'] as String,
    gender: GenderX.fromApi(json['gender'] as String?) ?? Gender.female,
    age: (json['age'] as num?)?.toInt() ?? 0,
    city: json['city'] as String?,
    state: json['state'] as String?,
    community: json['community'] as String?,
    diet: DietX.fromApi(json['diet'] as String?),
    primaryPhotoId: json['primaryPhotoId'] as String?,
  );
}

/// `MatchResponse` — same shape as [SearchResult] plus a relative [score]
/// (weighted-sum ranking, not a percentage — display as a ranking cue only).
class MatchResult {
  const MatchResult({
    required this.profileId,
    required this.fullName,
    required this.gender,
    required this.age,
    required this.score,
    this.city,
    this.state,
    this.community,
    this.primaryPhotoId,
  });

  final String profileId;
  final String fullName;
  final Gender gender;
  final int age;
  final double score;
  final String? city;
  final String? state;
  final String? community;

  /// See [SearchResult.primaryPhotoId].
  final String? primaryPhotoId;

  factory MatchResult.fromJson(Map<String, dynamic> json) => MatchResult(
    profileId: json['profileId'] as String,
    fullName: json['fullName'] as String,
    gender: GenderX.fromApi(json['gender'] as String?) ?? Gender.female,
    age: (json['age'] as num?)?.toInt() ?? 0,
    score: (json['score'] as num?)?.toDouble() ?? 0,
    city: json['city'] as String?,
    state: json['state'] as String?,
    community: json['community'] as String?,
    primaryPhotoId: json['primaryPhotoId'] as String?,
  );
}
