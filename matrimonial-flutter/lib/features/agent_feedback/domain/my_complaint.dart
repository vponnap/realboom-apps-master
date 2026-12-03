/// Where a complaint stands.
enum ComplaintStatus {
  /// With the member's franchise.
  open,

  /// Passed on to head office.
  escalated,
  resolved;

  static ComplaintStatus fromApi(String? code) {
    switch (code) {
      case 'ESCALATED':
        return ComplaintStatus.escalated;
      case 'RESOLVED':
        return ComplaintStatus.resolved;
      default:
        return ComplaintStatus.open;
    }
  }
}

/// What a complaint is about; the codes are the API's and are never renamed.
const List<String> complaintCategories = [
  'NO_RESPONSE',
  'CONDUCT',
  'FEES',
  'OTHER',
];

/// One of the member's own complaints about their agent.
class MyComplaint {
  const MyComplaint({
    required this.id,
    required this.category,
    required this.message,
    required this.status,
    required this.createdAt,
    this.resolution,
  });

  final String id;
  final String category;
  final String message;
  final ComplaintStatus status;
  final String? resolution;
  final DateTime createdAt;

  factory MyComplaint.fromJson(Map<String, dynamic> json) => MyComplaint(
    id: json['id'] as String,
    category: json['category'] as String? ?? 'OTHER',
    message: json['message'] as String? ?? '',
    status: ComplaintStatus.fromApi(json['status'] as String?),
    resolution: json['resolution'] as String?,
    createdAt:
        DateTime.tryParse(json['createdAt'] as String? ?? '') ?? DateTime.now(),
  );
}
