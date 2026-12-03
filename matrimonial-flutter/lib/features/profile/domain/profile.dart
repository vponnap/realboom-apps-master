import '../../../core/money/money.dart';
import 'profile_enums.dart';

String formatApiDate(DateTime date) {
  String pad(int v) => v.toString().padLeft(2, '0');
  return '${date.year.toString().padLeft(4, '0')}-${pad(date.month)}-${pad(date.day)}';
}

/// The mutable shape shared by `CreateProfileRequest`/`UpdateProfileRequest`
/// — both are full-replace payloads with identical fields, so one class
/// serves both `POST /api/profiles` and `PUT /api/profiles/me`. When
/// editing, always resend every field the profile currently has: an
/// omitted optional field is cleared server-side, not left unchanged.
class ProfileInput {
  const ProfileInput({
    required this.fullName,
    required this.gender,
    required this.dateOfBirth,
    required this.maritalStatus,
    this.heightCm,
    this.community,
    this.religion,
    this.motherTongue,
    this.education,
    this.profession,
    this.annualIncome,
    this.country,
    this.state,
    this.city,
    this.aboutMe,
    this.diet,
    this.gothram,
    this.nakshatra,
    this.bodyType,
    this.familyType,
    this.familyValues,
    this.createdBy,
  });

  final String fullName;
  final Gender gender;
  final DateTime dateOfBirth;
  final MaritalStatus maritalStatus;
  final int? heightCm;
  final String? community;
  final String? religion;
  final String? motherTongue;
  final String? education;
  final String? profession;
  /// `{code, value}` on the wire (a legacy bare number is still read).
  final Money? annualIncome;
  final String? country;
  final String? state;
  final String? city;
  final String? aboutMe;
  final Diet? diet;
  final String? gothram;
  final String? nakshatra;
  final BodyType? bodyType;
  final FamilyType? familyType;
  final FamilyValues? familyValues;
  final CreatedBy? createdBy;

  Map<String, dynamic> toJson() => {
    'fullName': fullName,
    'gender': gender.apiValue,
    'dateOfBirth': formatApiDate(dateOfBirth),
    'maritalStatus': maritalStatus.apiValue,
    'heightCm': heightCm,
    'community': community,
    'religion': religion,
    'motherTongue': motherTongue,
    'education': education,
    'profession': profession,
    'annualIncome': annualIncome?.toJson(),
    'country': country,
    'state': state,
    'city': city,
    'aboutMe': aboutMe,
    'diet': diet?.apiValue,
    'gothram': gothram,
    'nakshatra': nakshatra,
    'bodyType': bodyType?.apiValue,
    'familyType': familyType?.apiValue,
    'familyValues': familyValues?.apiValue,
    'createdBy': createdBy?.apiValue,
  };

  ProfileInput copyWith({
    String? fullName,
    Gender? gender,
    DateTime? dateOfBirth,
    MaritalStatus? maritalStatus,
    int? heightCm,
    String? community,
    String? religion,
    String? motherTongue,
    String? education,
    String? profession,
    Money? annualIncome,
    String? country,
    String? state,
    String? city,
    String? aboutMe,
    Diet? diet,
    String? gothram,
    String? nakshatra,
    BodyType? bodyType,
    FamilyType? familyType,
    FamilyValues? familyValues,
    CreatedBy? createdBy,
  }) {
    return ProfileInput(
      fullName: fullName ?? this.fullName,
      gender: gender ?? this.gender,
      dateOfBirth: dateOfBirth ?? this.dateOfBirth,
      maritalStatus: maritalStatus ?? this.maritalStatus,
      heightCm: heightCm ?? this.heightCm,
      community: community ?? this.community,
      religion: religion ?? this.religion,
      motherTongue: motherTongue ?? this.motherTongue,
      education: education ?? this.education,
      profession: profession ?? this.profession,
      annualIncome: annualIncome ?? this.annualIncome,
      country: country ?? this.country,
      state: state ?? this.state,
      city: city ?? this.city,
      aboutMe: aboutMe ?? this.aboutMe,
      diet: diet ?? this.diet,
      gothram: gothram ?? this.gothram,
      nakshatra: nakshatra ?? this.nakshatra,
      bodyType: bodyType ?? this.bodyType,
      familyType: familyType ?? this.familyType,
      familyValues: familyValues ?? this.familyValues,
      createdBy: createdBy ?? this.createdBy,
    );
  }
}

/// `ProfileResponse` — the caller's own full profile.
class MyProfile {
  const MyProfile({
    required this.id,
    required this.fullName,
    required this.gender,
    required this.dateOfBirth,
    required this.maritalStatus,
    required this.photoIds,
    required this.reviewStatus,
    required this.referralCode,
    required this.completionPercentage,
    this.heightCm,
    this.community,
    this.religion,
    this.motherTongue,
    this.education,
    this.profession,
    this.annualIncome,
    this.country,
    this.state,
    this.city,
    this.aboutMe,
    this.diet,
    this.gothram,
    this.nakshatra,
    this.bodyType,
    this.familyType,
    this.familyValues,
    this.createdBy,
  });

  final String id;
  final String fullName;
  final Gender gender;
  final DateTime dateOfBirth;
  final MaritalStatus maritalStatus;
  final List<String> photoIds;
  final ReviewStatus reviewStatus;
  final String referralCode;

  /// Server-computed, 0-100 (`ProfileCompletionCalculator`). Every Profile field counts
  /// equally, including the always-filled required ones, so a new profile starts well
  /// above zero rather than at 0%.
  final int completionPercentage;

  final int? heightCm;
  final String? community;
  final String? religion;
  final String? motherTongue;
  final String? education;
  final String? profession;
  /// `{code, value}` on the wire (a legacy bare number is still read).
  final Money? annualIncome;
  final String? country;
  final String? state;
  final String? city;
  final String? aboutMe;
  final Diet? diet;
  final String? gothram;
  final String? nakshatra;
  final BodyType? bodyType;
  final FamilyType? familyType;
  final FamilyValues? familyValues;
  final CreatedBy? createdBy;

  factory MyProfile.fromJson(Map<String, dynamic> json) => MyProfile(
    id: json['id'] as String,
    fullName: json['fullName'] as String,
    gender: GenderX.fromApi(json['gender'] as String?) ?? Gender.female,
    dateOfBirth: DateTime.parse(json['dateOfBirth'] as String),
    maritalStatus:
        MaritalStatusX.fromApi(json['maritalStatus'] as String?) ??
        MaritalStatus.neverMarried,
    photoIds: (json['photoIds'] as List?)?.cast<String>() ?? const [],
    reviewStatus:
        ReviewStatusX.fromApi(json['reviewStatus'] as String?) ??
        ReviewStatus.pendingReview,
    referralCode: json['referralCode'] as String? ?? '',
    completionPercentage: (json['completionPercentage'] as num?)?.toInt() ?? 0,
    heightCm: (json['heightCm'] as num?)?.toInt(),
    community: json['community'] as String?,
    religion: json['religion'] as String?,
    motherTongue: json['motherTongue'] as String?,
    education: json['education'] as String?,
    profession: json['profession'] as String?,
    annualIncome: Money.fromJson(json['annualIncome']),
    country: json['country'] as String?,
    state: json['state'] as String?,
    city: json['city'] as String?,
    aboutMe: json['aboutMe'] as String?,
    diet: DietX.fromApi(json['diet'] as String?),
    gothram: json['gothram'] as String?,
    nakshatra: json['nakshatra'] as String?,
    bodyType: BodyTypeX.fromApi(json['bodyType'] as String?),
    familyType: FamilyTypeX.fromApi(json['familyType'] as String?),
    familyValues: FamilyValuesX.fromApi(json['familyValues'] as String?),
    createdBy: CreatedByX.fromApi(json['createdBy'] as String?),
  );

  /// Prefills the edit form — always resend every field on `PUT`.
  ProfileInput toInput() => ProfileInput(
    fullName: fullName,
    gender: gender,
    dateOfBirth: dateOfBirth,
    maritalStatus: maritalStatus,
    heightCm: heightCm,
    community: community,
    religion: religion,
    motherTongue: motherTongue,
    education: education,
    profession: profession,
    annualIncome: annualIncome,
    country: country,
    state: state,
    city: city,
    aboutMe: aboutMe,
    diet: diet,
    gothram: gothram,
    nakshatra: nakshatra,
    bodyType: bodyType,
    familyType: familyType,
    familyValues: familyValues,
    createdBy: createdBy,
  );
}

/// `OtherProfileResponse` — privacy-gated view of someone else's profile.
/// Fields are always present in shape; check [fullProfileVisible] before
/// treating a null gated field as "not provided" vs "hidden from you".
class OtherProfile {
  const OtherProfile({
    required this.id,
    required this.fullName,
    required this.gender,
    required this.age,
    required this.maritalStatus,
    required this.photoIds,
    required this.fullProfileVisible,
    this.emailVerified = false,
    this.phoneVerified = false,
    this.photoVerified = false,
    this.verificationLevel = ProfileVerificationLevel.unverified,
    this.city,
    this.state,
    this.country,
    this.community,
    this.religion,
    this.heightCm,
    this.motherTongue,
    this.education,
    this.profession,
    this.annualIncome,
    this.aboutMe,
    this.diet,
    this.gothram,
    this.nakshatra,
    this.bodyType,
    this.familyType,
    this.familyValues,
    this.createdBy,
    this.managingAgent,
  });

  final String id;
  final String fullName;
  final Gender gender;
  final int age;
  final MaritalStatus maritalStatus;
  final List<String> photoIds;
  final bool fullProfileVisible;
  final bool emailVerified;
  final bool phoneVerified;
  final bool photoVerified;
  final ProfileVerificationLevel verificationLevel;
  final String? city;
  final String? state;
  final String? country;
  final String? community;
  final String? religion;
  final int? heightCm;
  final String? motherTongue;
  final String? education;
  final String? profession;
  /// `{code, value}` on the wire (a legacy bare number is still read).
  final Money? annualIncome;
  final String? aboutMe;
  final Diet? diet;
  final String? gothram;
  final String? nakshatra;
  final BodyType? bodyType;
  final FamilyType? familyType;
  final FamilyValues? familyValues;
  final CreatedBy? createdBy;
  /// Whom to call to be introduced; the profile owner's own phone and email are never sent.
  final ManagingAgent? managingAgent;

  factory OtherProfile.fromJson(Map<String, dynamic> json) => OtherProfile(
    id: json['id'] as String,
    fullName: json['fullName'] as String,
    gender: GenderX.fromApi(json['gender'] as String?) ?? Gender.female,
    age: (json['age'] as num?)?.toInt() ?? 0,
    maritalStatus:
        MaritalStatusX.fromApi(json['maritalStatus'] as String?) ??
        MaritalStatus.neverMarried,
    photoIds: (json['photoIds'] as List?)?.cast<String>() ?? const [],
    fullProfileVisible: json['fullProfileVisible'] as bool? ?? false,
    emailVerified: json['emailVerified'] as bool? ?? false,
    phoneVerified: json['phoneVerified'] as bool? ?? false,
    photoVerified: json['photoVerified'] as bool? ?? false,
    verificationLevel:
        ProfileVerificationLevelX.fromApi(
          json['verificationLevel'] as String?,
        ) ??
        ProfileVerificationLevel.unverified,
    city: json['city'] as String?,
    state: json['state'] as String?,
    country: json['country'] as String?,
    community: json['community'] as String?,
    religion: json['religion'] as String?,
    heightCm: (json['heightCm'] as num?)?.toInt(),
    motherTongue: json['motherTongue'] as String?,
    education: json['education'] as String?,
    profession: json['profession'] as String?,
    annualIncome: Money.fromJson(json['annualIncome']),
    aboutMe: json['aboutMe'] as String?,
    diet: DietX.fromApi(json['diet'] as String?),
    gothram: json['gothram'] as String?,
    nakshatra: json['nakshatra'] as String?,
    bodyType: BodyTypeX.fromApi(json['bodyType'] as String?),
    familyType: FamilyTypeX.fromApi(json['familyType'] as String?),
    familyValues: FamilyValuesX.fromApi(json['familyValues'] as String?),
    createdBy: CreatedByX.fromApi(json['createdBy'] as String?),
    managingAgent: json['managingAgent'] is Map<String, dynamic>
        ? ManagingAgent.fromJson(json['managingAgent'] as Map<String, dynamic>)
        : null,
  );
}

/// The agent who manages a profile; [name] is null when the agent has no profile of their own.
class ManagingAgent {
  const ManagingAgent({
    required this.agentUserId,
    this.name,
    this.phoneNumber,
    this.email,
  });

  final String agentUserId;
  final String? name;
  final String? phoneNumber;
  final String? email;

  factory ManagingAgent.fromJson(Map<String, dynamic> json) => ManagingAgent(
    agentUserId: json['agentUserId'] as String,
    name: json['name'] as String?,
    phoneNumber: json['phoneNumber'] as String?,
    email: json['email'] as String?,
  );
}

class PreferenceInput {
  const PreferenceInput({
    required this.minAge,
    required this.maxAge,
    this.preferredCommunities = const [],
    this.preferredLocations = const [],
    this.preferredEducation = const [],
    this.preferredProfessions = const [],
    this.preferredDiets = const [],
    this.minHeightCm,
    this.maxHeightCm,
    this.preferredMaritalStatuses = const [],
    this.minAnnualIncome,
    this.maxAnnualIncome,
  });

  final int minAge;
  final int maxAge;
  final List<String> preferredCommunities;
  final List<String> preferredLocations;
  final List<String> preferredEducation;
  final List<String> preferredProfessions;
  final List<Diet> preferredDiets;
  final int? minHeightCm;
  final int? maxHeightCm;
  final List<MaritalStatus> preferredMaritalStatuses;
  final Money? minAnnualIncome;
  final Money? maxAnnualIncome;

  Map<String, dynamic> toJson() => {
    'minAge': minAge,
    'maxAge': maxAge,
    'preferredCommunities': preferredCommunities,
    'preferredLocations': preferredLocations,
    'preferredEducation': preferredEducation,
    'preferredProfessions': preferredProfessions,
    'preferredDiets': preferredDiets.map((d) => d.apiValue).toList(),
    'minHeightCm': minHeightCm,
    'maxHeightCm': maxHeightCm,
    'preferredMaritalStatuses': preferredMaritalStatuses
        .map((m) => m.apiValue)
        .toList(),
    'minAnnualIncome': minAnnualIncome?.toJson(),
    'maxAnnualIncome': maxAnnualIncome?.toJson(),
  };

  PreferenceInput copyWith({
    int? minAge,
    int? maxAge,
    List<String>? preferredCommunities,
    List<String>? preferredLocations,
    List<String>? preferredEducation,
    List<String>? preferredProfessions,
    List<Diet>? preferredDiets,
    int? minHeightCm,
    int? maxHeightCm,
    List<MaritalStatus>? preferredMaritalStatuses,
    Money? minAnnualIncome,
    Money? maxAnnualIncome,
  }) {
    return PreferenceInput(
      minAge: minAge ?? this.minAge,
      maxAge: maxAge ?? this.maxAge,
      preferredCommunities: preferredCommunities ?? this.preferredCommunities,
      preferredLocations: preferredLocations ?? this.preferredLocations,
      preferredEducation: preferredEducation ?? this.preferredEducation,
      preferredProfessions: preferredProfessions ?? this.preferredProfessions,
      preferredDiets: preferredDiets ?? this.preferredDiets,
      minHeightCm: minHeightCm ?? this.minHeightCm,
      maxHeightCm: maxHeightCm ?? this.maxHeightCm,
      preferredMaritalStatuses:
          preferredMaritalStatuses ?? this.preferredMaritalStatuses,
      minAnnualIncome: minAnnualIncome ?? this.minAnnualIncome,
      maxAnnualIncome: maxAnnualIncome ?? this.maxAnnualIncome,
    );
  }
}

class Preference {
  const Preference({this.minAge, this.maxAge, required this.input});

  final int? minAge;
  final int? maxAge;
  final PreferenceInput input;

  factory Preference.fromJson(Map<String, dynamic> json) {
    final diets =
        (json['preferredDiets'] as List?)
            ?.map((e) => DietX.fromApi(e as String?))
            .whereType<Diet>()
            .toList() ??
        const <Diet>[];
    final maritalStatuses =
        (json['preferredMaritalStatuses'] as List?)
            ?.map((e) => MaritalStatusX.fromApi(e as String?))
            .whereType<MaritalStatus>()
            .toList() ??
        const <MaritalStatus>[];
    return Preference(
      minAge: (json['minAge'] as num?)?.toInt(),
      maxAge: (json['maxAge'] as num?)?.toInt(),
      input: PreferenceInput(
        minAge: (json['minAge'] as num?)?.toInt() ?? 18,
        maxAge: (json['maxAge'] as num?)?.toInt() ?? 60,
        preferredCommunities:
            (json['preferredCommunities'] as List?)?.cast<String>() ?? const [],
        preferredLocations:
            (json['preferredLocations'] as List?)?.cast<String>() ?? const [],
        preferredEducation:
            (json['preferredEducation'] as List?)?.cast<String>() ?? const [],
        preferredProfessions:
            (json['preferredProfessions'] as List?)?.cast<String>() ?? const [],
        preferredDiets: diets,
        minHeightCm: (json['minHeightCm'] as num?)?.toInt(),
        maxHeightCm: (json['maxHeightCm'] as num?)?.toInt(),
        preferredMaritalStatuses: maritalStatuses,
        minAnnualIncome: Money.fromJson(json['minAnnualIncome']),
        maxAnnualIncome: Money.fromJson(json['maxAnnualIncome']),
      ),
    );
  }
}

/// `ProfileViewResponse` — a recent viewer of the caller's own profile.
/// `ProfileViewerResponse` — someone who opened your profile.
///
/// The field names are the server's (`profileId`/`fullName`), not
/// `viewerProfileId`/`viewerFullName`: reading the latter made every parse
/// throw on a null cast, so the screen showed "something went wrong" over a
/// perfectly good 200 response.
class ProfileViewer {
  const ProfileViewer({
    required this.profileId,
    required this.fullName,
    required this.viewedAt,
    this.primaryPhotoId,
  });

  final String profileId;
  final String fullName;
  final DateTime viewedAt;

  /// First photo of the viewer's profile, when they have one.
  final String? primaryPhotoId;

  factory ProfileViewer.fromJson(Map<String, dynamic> json) => ProfileViewer(
    profileId: json['profileId'] as String,
    // A deleted or anonymised viewer comes back without a name.
    fullName: json['fullName'] as String? ?? 'Someone',
    viewedAt: DateTime.parse(json['viewedAt'] as String),
    primaryPhotoId: json['primaryPhotoId'] as String?,
  );
}

/// `FavoriteResponse` — a shortlisted profile, independent of Interest.
class FavoriteProfile {
  const FavoriteProfile({
    required this.profileId,
    required this.fullName,
    required this.favoritedAt,
    this.primaryPhotoId,
  });

  final String profileId;
  final String fullName;
  final DateTime favoritedAt;

  /// First photo of the shortlisted profile, when it has one.
  final String? primaryPhotoId;

  factory FavoriteProfile.fromJson(Map<String, dynamic> json) =>
      FavoriteProfile(
        profileId: json['profileId'] as String,
        fullName: json['fullName'] as String,
        favoritedAt: DateTime.parse(json['favoritedAt'] as String),
        primaryPhotoId: json['primaryPhotoId'] as String?,
      );
}

class BlockedProfile {
  const BlockedProfile({
    required this.profileId,
    required this.fullName,
    required this.blockedAt,
  });

  final String profileId;
  final String fullName;
  final DateTime blockedAt;

  factory BlockedProfile.fromJson(Map<String, dynamic> json) => BlockedProfile(
    profileId: json['profileId'] as String,
    fullName: json['fullName'] as String,
    blockedAt: DateTime.parse(json['blockedAt'] as String),
  );
}

class ReferredUser {
  const ReferredUser({
    required this.referredUserId,
    required this.createdAt,
    this.referredProfileId,
    this.referredProfileFullName,
  });

  final String referredUserId;
  final DateTime createdAt;
  final String? referredProfileId;
  final String? referredProfileFullName;

  factory ReferredUser.fromJson(Map<String, dynamic> json) => ReferredUser(
    referredUserId: json['referredUserId'] as String,
    createdAt: DateTime.parse(json['createdAt'] as String),
    referredProfileId: json['referredProfileId'] as String?,
    referredProfileFullName: json['referredProfileFullName'] as String?,
  );
}
