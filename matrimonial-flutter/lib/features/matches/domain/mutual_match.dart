import '../../../core/util/enum_json.dart';

enum MutualMatchStatus { active, unmatched }

extension MutualMatchStatusX on MutualMatchStatus {
  String get apiValue =>
      this == MutualMatchStatus.active ? 'ACTIVE' : 'UNMATCHED';
  static MutualMatchStatus? fromApi(String? raw) =>
      enumFromApi(MutualMatchStatus.values, raw, (v) => v.apiValue);
}

/// `MutualMatchResponse` — created once both sides' Interest reaches
/// ACCEPTED. Distinct from [Interest]: an Interest is directional (A -> B),
/// a MutualMatch is the resulting mutual relationship (A <-> B).
class MutualMatch {
  const MutualMatch({
    required this.id,
    required this.otherProfileId,
    required this.otherProfileFullName,
    this.otherProfilePrimaryPhotoId,
    required this.status,
    required this.createdAt,
    this.unmatchedAt,
  });

  final String id;
  final String otherProfileId;
  final String otherProfileFullName;

  /// Main photo of the matched profile, when they have one.
  final String? otherProfilePrimaryPhotoId;
  final MutualMatchStatus status;
  final DateTime createdAt;
  final DateTime? unmatchedAt;

  factory MutualMatch.fromJson(Map<String, dynamic> json) => MutualMatch(
    id: json['id'] as String,
    otherProfileId: json['otherProfileId'] as String,
    otherProfileFullName: json['otherProfileFullName'] as String,
    otherProfilePrimaryPhotoId: json['otherProfilePrimaryPhotoId'] as String?,
    status:
        MutualMatchStatusX.fromApi(json['status'] as String?) ??
        MutualMatchStatus.active,
    createdAt: DateTime.parse(json['createdAt'] as String),
    unmatchedAt: json['unmatchedAt'] != null
        ? DateTime.parse(json['unmatchedAt'] as String)
        : null,
  );
}
