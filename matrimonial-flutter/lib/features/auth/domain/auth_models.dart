/// The session Rider_UAM issues on a successful OTP verification or refresh.
///
/// UAM publishes the same JWT under `token`, `accessToken` and `access_token`
/// (different clients read different names), so all three are accepted.
class UamSession {
  const UamSession({
    required this.accessToken,
    required this.refreshToken,
    this.userId,
    this.fullName,
    this.email,
    this.timezone,
  });

  final String accessToken;

  /// Opaque and single-use: UAM rotates it on every refresh, so whatever a
  /// refresh returns must replace what was stored. Null only if the server
  /// omitted it, in which case the session cannot be renewed.
  final String? refreshToken;

  final String? userId;
  final String? fullName;
  final String? email;

  /// The user's saved IANA timezone as returned by UAM (`timezone`), null when absent. Display only;
  /// validated and applied by `SessionTimezone`.
  final String? timezone;

  /// Returns null when [json] carries no access token at all — that is how a
  /// refused or malformed answer is told apart from a real session.
  static UamSession? tryParse(Map<String, dynamic> json) {
    final access = _firstNonEmpty([
      json['token'],
      json['accessToken'],
      json['access_token'],
    ]);
    if (access == null) return null;
    return UamSession(
      accessToken: access,
      refreshToken: _firstNonEmpty([json['refreshToken']]),
      userId: _firstNonEmpty([json['userId']]),
      fullName: _firstNonEmpty([json['fullName']]),
      email: _firstNonEmpty([json['email']]),
      timezone: _firstNonEmpty([json['timezone']]),
    );
  }

  static String? _firstNonEmpty(List<Object?> candidates) {
    for (final candidate in candidates) {
      final text = candidate?.toString();
      if (text != null && text.isNotEmpty) return text;
    }
    return null;
  }
}

/// How a member receives and proves a one-time code.
enum SignInChannel { phone, email }

/// Where an OTP went: handed to the OTP screen as the route `extra`.
class OtpTarget {
  const OtpTarget(this.channel, this.value);

  final SignInChannel channel;

  /// The 10-digit mobile number, or the email address.
  final String value;
}

/// Answer of `POST /identity/auth/phone/send-otp` and `.../email/send-otp`.
class OtpSent {
  const OtpSent({this.maskedDestination, this.expiresInMinutes});

  /// Masked phone number or email address the code was sent to.
  final String? maskedDestination;
  final int? expiresInMinutes;

  factory OtpSent.fromJson(Map<String, dynamic> json) => OtpSent(
    maskedDestination: (json['maskedPhone'] ?? json['maskedEmail']) as String?,
    expiresInMinutes: (json['expiresInMinutes'] as num?)?.toInt(),
  );
}

/// Answer of `POST /identity/auth/phone/verify-otp`: either a session, or —
/// for an account with MFA enrolled that sent no `totpCode` — a challenge
/// asking the client to resubmit the same OTP together with the code.
class OtpVerifyResult {
  const OtpVerifyResult.signedIn(UamSession this.session) : mfaRequired = false;

  const OtpVerifyResult.mfaChallenge() : session = null, mfaRequired = true;

  final UamSession? session;
  final bool mfaRequired;
}

/// Why a Google sign-in did not produce a session. The screen maps each to a
/// localized message; the UAM refusal for an account without PASUPU_KUMKUMA_MATRIMONY_APP access
/// ([noAccess]) also points the person at registration.
enum GoogleSignInFailure {
  /// The person closed the Google account chooser.
  cancelled,

  /// No connection, on either the Google/Firebase leg or the UAM call.
  network,

  /// Firebase or Google sign-in is not configured for this build (no Firebase
  /// project, missing SHA fingerprint / client id).
  notConfigured,

  /// UAM answered 403: the Google account has no access to this application.
  /// UAM creates a bare identity for an unknown Google email and then refuses
  /// it for lack of PASUPU_KUMKUMA_MATRIMONY_APP access, so "never registered" looks like this too.
  noAccess,

  /// Anything else from Google, Firebase or UAM (bad token, server error).
  failed,
}

/// Thrown by the Google credential step and by the sign-in controller path;
/// carries only the [GoogleSignInFailure] so no raw platform text reaches a UI.
class GoogleSignInException implements Exception {
  const GoogleSignInException(this.failure);

  final GoogleSignInFailure failure;

  @override
  String toString() => 'GoogleSignInException($failure)';
}
