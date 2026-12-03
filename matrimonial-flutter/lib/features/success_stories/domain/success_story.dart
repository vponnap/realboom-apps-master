import '../../profile/domain/profile_enums.dart';

/// `SuccessStoryResponse`. Reuses the same PENDING_REVIEW/APPROVED/REJECTED
/// [ReviewStatus] the backend's own Profile review queue uses.
class SuccessStory {
  const SuccessStory({
    required this.id,
    required this.submitterProfileId,
    required this.submitterFullName,
    required this.partnerProfileId,
    required this.partnerFullName,
    required this.title,
    required this.story,
    required this.status,
    required this.createdAt,
    this.reviewerUserId,
    this.reviewedAt,
    this.reviewNotes,
  });

  final String id;
  final String submitterProfileId;
  final String submitterFullName;
  final String partnerProfileId;
  final String partnerFullName;
  final String title;
  final String story;
  final ReviewStatus status;
  final DateTime createdAt;
  final String? reviewerUserId;
  final DateTime? reviewedAt;
  final String? reviewNotes;

  factory SuccessStory.fromJson(Map<String, dynamic> json) => SuccessStory(
    id: json['id'] as String,
    submitterProfileId: json['submitterProfileId'] as String,
    submitterFullName: json['submitterFullName'] as String,
    partnerProfileId: json['partnerProfileId'] as String,
    partnerFullName: json['partnerFullName'] as String,
    title: json['title'] as String,
    story: json['story'] as String,
    status:
        ReviewStatusX.fromApi(json['status'] as String?) ??
        ReviewStatus.pendingReview,
    createdAt: DateTime.parse(json['createdAt'] as String),
    reviewerUserId: json['reviewerUserId'] as String?,
    reviewedAt: json['reviewedAt'] != null
        ? DateTime.parse(json['reviewedAt'] as String)
        : null,
    reviewNotes: json['reviewNotes'] as String?,
  );
}
