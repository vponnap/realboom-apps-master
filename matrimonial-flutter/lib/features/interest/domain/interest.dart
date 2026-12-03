import '../../../core/util/enum_json.dart';
import '../../../l10n/generated/app_localizations.dart';

enum InterestStatus { pending, accepted, declined }

extension InterestStatusX on InterestStatus {
  String get apiValue => switch (this) {
    InterestStatus.pending => 'PENDING',
    InterestStatus.accepted => 'ACCEPTED',
    InterestStatus.declined => 'DECLINED',
  };
  String label(AppLocalizations l10n) => switch (this) {
    InterestStatus.pending => l10n.interestStatusPending,
    InterestStatus.accepted => l10n.interestStatusAccepted,
    InterestStatus.declined => l10n.interestStatusDeclined,
  };
  static InterestStatus? fromApi(String? raw) =>
      enumFromApi(InterestStatus.values, raw, (v) => v.apiValue);
}

/// `InterestResponse`. A freshly-sent interest can already come back
/// `ACCEPTED` if the other side had independently sent one first (mutual
/// auto-accept) — never assume a new interest is always `PENDING`.
class Interest {
  const Interest({
    required this.id,
    required this.senderProfileId,
    required this.senderFullName,
    this.senderPrimaryPhotoId,
    required this.receiverProfileId,
    required this.receiverFullName,
    this.receiverPrimaryPhotoId,
    required this.status,
    required this.messagingAllowed,
    required this.createdAt,
    required this.updatedAt,
  });

  final String id;
  final String senderProfileId;
  final String senderFullName;

  /// Main photo of each party. Both sides are carried because the list shows
  /// whichever one is "the other person", and that flips between the Received
  /// and Sent tabs.
  final String? senderPrimaryPhotoId;
  final String receiverProfileId;
  final String receiverFullName;
  final String? receiverPrimaryPhotoId;
  final InterestStatus status;

  /// Whether these two can still message each other. ACCEPTED is not enough on
  /// its own: either side may have unmatched since, which revokes messaging but
  /// leaves the interest ACCEPTED forever (the status records what happened,
  /// not what is still true). Gate the chat affordance on this, never on the
  /// status — otherwise the app offers a chat the server then refuses.
  final bool messagingAllowed;

  /// An accepted interest whose match has since been called off, by either
  /// side. Worth naming and showing: a row reading only "Accepted" with no way
  /// to act on it is more confusing than one that says what happened.
  bool get isUnmatched =>
      status == InterestStatus.accepted && !messagingAllowed;
  final DateTime createdAt;
  final DateTime updatedAt;

  factory Interest.fromJson(Map<String, dynamic> json) => Interest(
    id: json['id'] as String,
    senderProfileId: json['senderProfileId'] as String,
    senderFullName: json['senderFullName'] as String,
    senderPrimaryPhotoId: json['senderPrimaryPhotoId'] as String?,
    receiverProfileId: json['receiverProfileId'] as String,
    receiverFullName: json['receiverFullName'] as String,
    receiverPrimaryPhotoId: json['receiverPrimaryPhotoId'] as String?,
    // Absent (an API server that predates this field) means "assume the old
    // behaviour": an accepted interest could always be chatted. Defaulting to
    // false instead would silently strip the chat button off every accepted
    // interest the moment the app ran against an older server.
    messagingAllowed:
        json['messagingAllowed'] as bool? ??
        InterestStatusX.fromApi(json['status'] as String?) ==
            InterestStatus.accepted,
    status:
        InterestStatusX.fromApi(json['status'] as String?) ??
        InterestStatus.pending,
    createdAt: DateTime.parse(json['createdAt'] as String),
    updatedAt: DateTime.parse(json['updatedAt'] as String),
  );
}
