import 'package:dio/dio.dart';

/// Every matrimonial-api error response shares one envelope:
/// {timestamp, status, errorCode, message, fieldErrors?}. Repositories
/// never hand-parse dio errors themselves — this is the single place that
/// happens, so every feature branches on the same stable [errorCode].
class ApiException implements Exception {
  const ApiException({
    required this.status,
    required this.errorCode,
    required this.message,
    this.fieldErrors,
  });

  final int status;
  final String errorCode;
  final String message;
  final Map<String, String>? fieldErrors;

  factory ApiException.fromDioException(DioException error) {
    final data = error.response?.data;
    if (data is Map) {
      final map = Map<String, dynamic>.from(data);
      final rawFieldErrors = map['fieldErrors'];
      return ApiException(
        // Spring's error body has a numeric `status`, but Rider services wrap
        // theirs as `{status: false, ...}` — only a number is a status code.
        status:
            (map['status'] is num ? (map['status'] as num).toInt() : null) ??
            error.response?.statusCode ??
            0,
        errorCode: map['errorCode']?.toString() ?? ApiErrorCodes.unknown,
        message:
            map['message']?.toString() ??
            error.message ??
            'Something went wrong. Please try again.',
        fieldErrors: rawFieldErrors is Map
            ? rawFieldErrors.map(
                (key, value) => MapEntry(key.toString(), value.toString()),
              )
            : null,
      );
    }
    final isTimeout =
        error.type == DioExceptionType.connectionTimeout ||
        error.type == DioExceptionType.receiveTimeout ||
        error.type == DioExceptionType.sendTimeout;
    final isConnection = error.type == DioExceptionType.connectionError;
    return ApiException(
      status: error.response?.statusCode ?? 0,
      errorCode: isTimeout || isConnection
          ? ApiErrorCodes.network
          : ApiErrorCodes.unknown,
      message: isTimeout || isConnection
          ? 'Unable to reach the server. Check your connection and try again.'
          : (error.message ?? 'Something went wrong. Please try again.'),
    );
  }

  bool get isNetworkError => errorCode == ApiErrorCodes.network;

  @override
  String toString() => 'ApiException($status, $errorCode, $message)';
}

/// Stable errorCode catalog confirmed from matrimonial-api's controllers —
/// branch on these constants, never on [ApiException.message] (localized).
abstract final class ApiErrorCodes {
  static const validationError = 'VALIDATION_ERROR';
  static const internalError = 'INTERNAL_ERROR';
  static const accessDenied = 'ACCESS_DENIED';
  static const invalidCredentials = 'INVALID_CREDENTIALS';
  static const duplicateEmail = 'DUPLICATE_EMAIL';
  static const invalidOrExpiredToken = 'INVALID_OR_EXPIRED_TOKEN';
  static const emailNotVerified = 'EMAIL_NOT_VERIFIED';
  static const totpRequired = 'TOTP_REQUIRED';
  static const invalidTotpCode = 'INVALID_TOTP_CODE';
  static const totpAlreadyEnabled = 'TOTP_ALREADY_ENABLED';
  static const totpNotEnrolled = 'TOTP_NOT_ENROLLED';
  static const invalidGoogleAccount = 'INVALID_GOOGLE_ACCOUNT';
  static const passwordLoginNotAvailable = 'PASSWORD_LOGIN_NOT_AVAILABLE';
  static const tooManyRequests = 'TOO_MANY_REQUESTS';
  static const profileNotFound = 'PROFILE_NOT_FOUND';
  static const profileAlreadyExists = 'PROFILE_ALREADY_EXISTS';
  static const invalidProfileData = 'INVALID_PROFILE_DATA';
  static const invalidPhoto = 'INVALID_PHOTO';
  static const maxPhotosExceeded = 'MAX_PHOTOS_EXCEEDED';
  static const photoNotFound = 'PHOTO_NOT_FOUND';
  static const interestNotFound = 'INTEREST_NOT_FOUND';
  static const duplicateInterest = 'DUPLICATE_INTEREST';
  static const invalidInterest = 'INVALID_INTEREST';
  static const invalidInterestState = 'INVALID_INTEREST_STATE';
  static const interestAccessDenied = 'INTEREST_ACCESS_DENIED';
  static const conversationNotFound = 'CONVERSATION_NOT_FOUND';
  static const conversationAccessDenied = 'CONVERSATION_ACCESS_DENIED';
  static const invalidMessage = 'INVALID_MESSAGE';
  static const messagingNotAllowed = 'MESSAGING_NOT_ALLOWED';
  static const invalidBlock = 'INVALID_BLOCK';
  static const invalidReport = 'INVALID_REPORT';
  static const reportNotFound = 'REPORT_NOT_FOUND';
  static const platformConfigOptionNotFound =
      'PLATFORM_CONFIG_OPTION_NOT_FOUND';
  static const successStoryNotFound = 'SUCCESS_STORY_NOT_FOUND';
  static const invalidSuccessStory = 'INVALID_SUCCESS_STORY';
  static const accountSuspended = 'ACCOUNT_SUSPENDED';

  /// Agent-led mode: direct messaging is off, the member's agent handles it.
  static const agentLedEngagement = 'AGENT_LED_ENGAGEMENT';

  /// Agent-led mode: name, gender and date of birth are verified by the agent.
  static const personalDetailsLocked = 'PERSONAL_DETAILS_LOCKED';

  /// Text carries a phone number, e-mail address or link.
  static const contactInfoNotAllowed = 'CONTACT_INFO_NOT_ALLOWED';

  /// Agent-led mode: withdrawing an agent request the agent already started.
  static const invalidProposal = 'INVALID_PROPOSAL';

  /// Registered but not yet activated by Ops (offline payment pending).
  static const accountNotActivated = 'ACCOUNT_NOT_ACTIVATED';
  static const cannotDeactivateSelf = 'CANNOT_DEACTIVATE_SELF';
  static const invalidCurrentPassword = 'INVALID_CURRENT_PASSWORD';
  static const invalidFavorite = 'INVALID_FAVORITE';
  static const invalidMutualMatchState = 'INVALID_MUTUAL_MATCH_STATE';
  static const mutualMatchAccessDenied = 'MUTUAL_MATCH_ACCESS_DENIED';
  static const mutualMatchNotFound = 'MUTUAL_MATCH_NOT_FOUND';
  static const invalidPhoneOtp = 'INVALID_PHONE_OTP';
  static const messageAccessDenied = 'MESSAGE_ACCESS_DENIED';
  static const messageNotFound = 'MESSAGE_NOT_FOUND';
  static const sessionNotFound = 'SESSION_NOT_FOUND';
  static const invalidSessionRevocation = 'INVALID_SESSION_REVOCATION';

  /// Monetization (credits/subscriptions).
  static const creditPackNotFound = 'CREDIT_PACK_NOT_FOUND';
  static const subscriptionPlanNotFound = 'SUBSCRIPTION_PLAN_NOT_FOUND';
  static const subscriptionNotFound = 'SUBSCRIPTION_NOT_FOUND';
  static const insufficientCredits = 'INSUFFICIENT_CREDITS';
  static const paymentNotSucceeded = 'PAYMENT_NOT_SUCCEEDED';

  /// The configured gateway rejected us (typically unset/wrong Razorpay
  /// credentials on that environment) — a 502, not the user's fault.
  static const paymentGatewayUnavailable = 'PAYMENT_GATEWAY_UNAVAILABLE';
  static const paymentTransactionNotFound = 'PAYMENT_TRANSACTION_NOT_FOUND';
  static const paymentTransactionAccessDenied =
      'PAYMENT_TRANSACTION_ACCESS_DENIED';

  /// Client-side only — no response body to parse (timeout/no connection).
  static const network = 'NETWORK_ERROR';
  static const unknown = 'UNKNOWN_ERROR';
}
