import '../../../core/util/enum_json.dart';
import '../../../l10n/generated/app_localizations.dart';

enum Gender { male, female }

extension GenderX on Gender {
  String get apiValue => this == Gender.male ? 'MALE' : 'FEMALE';
  String label(AppLocalizations l10n) =>
      this == Gender.male ? l10n.genderMale : l10n.genderFemale;
  static Gender? fromApi(String? raw) =>
      enumFromApi(Gender.values, raw, (v) => v.apiValue);
}

enum MaritalStatus { neverMarried, divorced, widowed, awaitingDivorce }

extension MaritalStatusX on MaritalStatus {
  String get apiValue => switch (this) {
    MaritalStatus.neverMarried => 'NEVER_MARRIED',
    MaritalStatus.divorced => 'DIVORCED',
    MaritalStatus.widowed => 'WIDOWED',
    MaritalStatus.awaitingDivorce => 'AWAITING_DIVORCE',
  };
  String label(AppLocalizations l10n) => switch (this) {
    MaritalStatus.neverMarried => l10n.maritalStatusNeverMarried,
    MaritalStatus.divorced => l10n.maritalStatusDivorced,
    MaritalStatus.widowed => l10n.maritalStatusWidowed,
    MaritalStatus.awaitingDivorce => l10n.maritalStatusAwaitingDivorce,
  };
  static MaritalStatus? fromApi(String? raw) =>
      enumFromApi(MaritalStatus.values, raw, (v) => v.apiValue);
}

enum Diet { vegetarian, nonVegetarian, eggetarian, vegan }

extension DietX on Diet {
  String get apiValue => switch (this) {
    Diet.vegetarian => 'VEGETARIAN',
    Diet.nonVegetarian => 'NON_VEGETARIAN',
    Diet.eggetarian => 'EGGETARIAN',
    Diet.vegan => 'VEGAN',
  };
  String label(AppLocalizations l10n) => switch (this) {
    Diet.vegetarian => l10n.dietVegetarian,
    Diet.nonVegetarian => l10n.dietNonVegetarian,
    Diet.eggetarian => l10n.dietEggetarian,
    Diet.vegan => l10n.dietVegan,
  };
  static Diet? fromApi(String? raw) =>
      enumFromApi(Diet.values, raw, (v) => v.apiValue);
}

enum BodyType { slim, average, athletic, heavy }

extension BodyTypeX on BodyType {
  String get apiValue => switch (this) {
    BodyType.slim => 'SLIM',
    BodyType.average => 'AVERAGE',
    BodyType.athletic => 'ATHLETIC',
    BodyType.heavy => 'HEAVY',
  };
  String label(AppLocalizations l10n) => switch (this) {
    BodyType.slim => l10n.bodyTypeSlim,
    BodyType.average => l10n.bodyTypeAverage,
    BodyType.athletic => l10n.bodyTypeAthletic,
    BodyType.heavy => l10n.bodyTypeHeavy,
  };
  static BodyType? fromApi(String? raw) =>
      enumFromApi(BodyType.values, raw, (v) => v.apiValue);
}

enum FamilyType { nuclear, joint }

extension FamilyTypeX on FamilyType {
  String get apiValue => this == FamilyType.nuclear ? 'NUCLEAR' : 'JOINT';
  String label(AppLocalizations l10n) =>
      this == FamilyType.nuclear ? l10n.familyTypeNuclear : l10n.familyTypeJoint;
  static FamilyType? fromApi(String? raw) =>
      enumFromApi(FamilyType.values, raw, (v) => v.apiValue);
}

enum FamilyValues { traditional, moderate, liberal }

extension FamilyValuesX on FamilyValues {
  String get apiValue => switch (this) {
    FamilyValues.traditional => 'TRADITIONAL',
    FamilyValues.moderate => 'MODERATE',
    FamilyValues.liberal => 'LIBERAL',
  };
  String label(AppLocalizations l10n) => switch (this) {
    FamilyValues.traditional => l10n.familyValuesTraditional,
    FamilyValues.moderate => l10n.familyValuesModerate,
    FamilyValues.liberal => l10n.familyValuesLiberal,
  };
  static FamilyValues? fromApi(String? raw) =>
      enumFromApi(FamilyValues.values, raw, (v) => v.apiValue);
}

enum CreatedBy { self, parent, sibling, relative, friend }

extension CreatedByX on CreatedBy {
  String get apiValue => switch (this) {
    CreatedBy.self => 'SELF',
    CreatedBy.parent => 'PARENT',
    CreatedBy.sibling => 'SIBLING',
    CreatedBy.relative => 'RELATIVE',
    CreatedBy.friend => 'FRIEND',
  };
  String label(AppLocalizations l10n) => switch (this) {
    CreatedBy.self => l10n.createdBySelf,
    CreatedBy.parent => l10n.createdByParent,
    CreatedBy.sibling => l10n.createdBySibling,
    CreatedBy.relative => l10n.createdByRelative,
    CreatedBy.friend => l10n.createdByFriend,
  };
  static CreatedBy? fromApi(String? raw) =>
      enumFromApi(CreatedBy.values, raw, (v) => v.apiValue);
}

enum ProfileVerificationLevel { unverified, partiallyVerified, fullyVerified }

extension ProfileVerificationLevelX on ProfileVerificationLevel {
  String get apiValue => switch (this) {
    ProfileVerificationLevel.unverified => 'UNVERIFIED',
    ProfileVerificationLevel.partiallyVerified => 'PARTIALLY_VERIFIED',
    ProfileVerificationLevel.fullyVerified => 'FULLY_VERIFIED',
  };
  String label(AppLocalizations l10n) => switch (this) {
    ProfileVerificationLevel.unverified => l10n.verificationLevelUnverified,
    ProfileVerificationLevel.partiallyVerified =>
      l10n.verificationLevelPartiallyVerified,
    ProfileVerificationLevel.fullyVerified => l10n.verificationLevelFullyVerified,
  };
  static ProfileVerificationLevel? fromApi(String? raw) =>
      enumFromApi(ProfileVerificationLevel.values, raw, (v) => v.apiValue);
}

enum ReviewStatus { pendingReview, approved, rejected }

extension ReviewStatusX on ReviewStatus {
  String get apiValue => switch (this) {
    ReviewStatus.pendingReview => 'PENDING_REVIEW',
    ReviewStatus.approved => 'APPROVED',
    ReviewStatus.rejected => 'REJECTED',
  };
  static ReviewStatus? fromApi(String? raw) =>
      enumFromApi(ReviewStatus.values, raw, (v) => v.apiValue);
}
