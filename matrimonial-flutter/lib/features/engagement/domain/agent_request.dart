import '../../../core/util/enum_json.dart';
import '../../../l10n/generated/app_localizations.dart';

enum AgentRequestStatus {
  requested,
  inProgress,
  meeting,
  familyTalks,
  married,
  closed,
}

extension AgentRequestStatusX on AgentRequestStatus {
  String get apiValue => switch (this) {
    AgentRequestStatus.requested => 'REQUESTED',
    AgentRequestStatus.inProgress => 'IN_PROGRESS',
    AgentRequestStatus.meeting => 'MEETING',
    AgentRequestStatus.familyTalks => 'FAMILY_TALKS',
    AgentRequestStatus.married => 'MARRIED',
    AgentRequestStatus.closed => 'CLOSED',
  };

  String label(AppLocalizations l10n) => switch (this) {
    AgentRequestStatus.requested => l10n.agentStatusRequested,
    AgentRequestStatus.inProgress => l10n.agentStatusInProgress,
    AgentRequestStatus.meeting => l10n.agentStatusMeeting,
    AgentRequestStatus.familyTalks => l10n.agentStatusFamilyTalks,
    AgentRequestStatus.married => l10n.agentStatusMarried,
    AgentRequestStatus.closed => l10n.agentStatusClosed,
  };

  static AgentRequestStatus? fromApi(String? raw) =>
      enumFromApi(AgentRequestStatus.values, raw, (v) => v.apiValue);
}

/// `AgentRequest`: the member's request that their agent introduce them to
/// [profileId].
class AgentRequest {
  const AgentRequest({
    required this.id,
    required this.profileId,
    required this.fullName,
    this.city,
    this.primaryPhotoId,
    required this.status,
    this.meetingAt,
    this.meetingVenue,
    this.createdAt,
    this.updatedAt,
  });

  final String id;
  final String profileId;
  final String fullName;
  final String? city;
  final String? primaryPhotoId;
  final AgentRequestStatus status;

  /// Raw ISO moment; format it through `formatInZone` for display.
  final String? meetingAt;
  final String? meetingVenue;
  final String? createdAt;
  final String? updatedAt;

  factory AgentRequest.fromJson(Map<String, dynamic> json) => AgentRequest(
    id: json['id'].toString(),
    profileId: json['profileId'].toString(),
    fullName: json['fullName'] as String? ?? '',
    city: json['city'] as String?,
    primaryPhotoId: json['primaryPhotoId'] as String?,
    status:
        AgentRequestStatusX.fromApi(json['status'] as String?) ??
        AgentRequestStatus.requested,
    meetingAt: json['meetingAt'] as String?,
    meetingVenue: json['meetingVenue'] as String?,
    createdAt: json['createdAt'] as String?,
    updatedAt: json['updatedAt'] as String?,
  );
}
