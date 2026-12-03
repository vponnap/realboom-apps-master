import '../../profile/domain/profile_enums.dart';

/// `AccountSelfResponse` — auth-identity + verification/security fields for
/// the current user, distinct from [MyProfile] (matrimonial profile data).
class AccountSelf {
  const AccountSelf({
    required this.userId,
    required this.email,
    required this.totpEnabled,
    required this.emailVerified,
    required this.phoneVerified,
    required this.photoVerified,
    required this.verificationLevel,
    this.phoneNumber,
    this.accountStatus,
  });

  final String userId;
  final String email;
  final bool totpEnabled;
  final bool emailVerified;
  final String? phoneNumber;
  final bool phoneVerified;
  final bool photoVerified;
  final ProfileVerificationLevel verificationLevel;

  /// Raw API status (ACTIVE, PENDING_ACTIVATION, ...). Kept as a string so a
  /// status added server-side later can't break parsing of the whole account.
  final String? accountStatus;

  /// True until Ops confirms the offline payment and activates the account -
  /// interests and contact reveals are refused by the API in the meantime.
  bool get isPendingActivation => accountStatus == 'PENDING_ACTIVATION';

  factory AccountSelf.fromJson(Map<String, dynamic> json) => AccountSelf(
    userId: json['userId'] as String,
    email: json['email'] as String,
    totpEnabled: json['totpEnabled'] as bool? ?? false,
    emailVerified: json['emailVerified'] as bool? ?? false,
    phoneNumber: json['phoneNumber'] as String?,
    accountStatus: json['accountStatus'] as String?,
    phoneVerified: json['phoneVerified'] as bool? ?? false,
    photoVerified: json['photoVerified'] as bool? ?? false,
    verificationLevel:
        ProfileVerificationLevelX.fromApi(
          json['verificationLevel'] as String?,
        ) ??
        ProfileVerificationLevel.unverified,
  );
}
