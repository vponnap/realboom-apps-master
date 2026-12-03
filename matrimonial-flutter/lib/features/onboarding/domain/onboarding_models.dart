import '../../profile/domain/profile.dart';

/// Onboarding type code for a matrimony applicant (Rider_OnboardingService's
/// `MATRIMONY_MEMBER`).
const String kMatrimonyOnboardingType = 'MATRIMONY_MEMBER';

/// Submission lifecycle values this app branches on (SubmissionStatus).
abstract final class SubmissionStatuses {
  static const inProgress = 'IN_PROGRESS';
  static const submitted = 'SUBMITTED';
  static const underReview = 'UNDER_REVIEW';
  static const approved = 'APPROVED';
  static const rejected = 'REJECTED';
  static const accountCreationFailed = 'ACCOUNT_CREATION_FAILED';
  static const needsCorrection = 'NEEDS_CORRECTION';
}

/// Mirrors the onboarding service's `SubmissionResponse` (the fields the app
/// uses). Note `status` is the submission lifecycle, unrelated to the response
/// envelope's own boolean `status`.
class OnboardingSubmission {
  const OnboardingSubmission({
    required this.id,
    required this.status,
    this.answers = const {},
    this.reference,
    this.rejectionReason,
    this.returnReason,
  });

  final String id;
  final String status;
  final Map<String, dynamic> answers;

  /// Short reference the applicant can quote to support.
  final String? reference;

  /// Why required-field validation failed (REJECTED) or account setup failed.
  final String? rejectionReason;

  /// What the applicant must fix while NEEDS_CORRECTION.
  final String? returnReason;

  factory OnboardingSubmission.fromJson(Map<String, dynamic> json) {
    final rawAnswers = json['answers'];
    return OnboardingSubmission(
      id: json['id']?.toString() ?? '',
      status: json['status']?.toString() ?? '',
      answers: rawAnswers is Map
          ? Map<String, dynamic>.from(rawAnswers)
          : const {},
      reference: json['reference']?.toString(),
      rejectionReason: json['rejectionReason']?.toString(),
      returnReason: json['returnReason']?.toString(),
    );
  }
}

/// What the applicant typed in the registration wizard, as the
/// MATRIMONY_MEMBER form's answers. Field keys are matrimonial-api's
/// `CreateProfileRequest` property names, plus the account fields.
class ApplicantAnswers {
  const ApplicantAnswers({
    required this.mobile,
    required this.email,
    required this.profile,
    this.referralCode,
  });

  /// 10-digit Indian mobile number as typed.
  final String mobile;
  final String email;
  final String? referralCode;
  final ProfileInput profile;

  /// The onboarding PHONE field only accepts international form
  /// (`^\+[1-9]\d{6,14}$`), so the 10 digits are sent as `+91XXXXXXXXXX`.
  static String internationalMobile(String tenDigits) => '+91$tenDigits';

  /// Null/blank optional values are left out: an absent answer is simply
  /// "not answered", while the profile JSON used for PUT sends explicit nulls.
  Map<String, dynamic> toAnswers() {
    final json = profile.toJson()
      ..removeWhere((_, value) => value == null || value == '');
    // Rider_OnboardingService's form fields are plain values (its NUMBER
    // rule), so the income goes as the bare amount; matrimonial-api still
    // reads that legacy number when the approved answers become a profile.
    final income = profile.annualIncome;
    if (income != null) json['annualIncome'] = income.value;
    return {
      ...json,
      'mobile': internationalMobile(mobile),
      'email': email.trim(),
      if (referralCode != null && referralCode!.trim().isNotEmpty)
        'referralCode': referralCode!.trim().toUpperCase(),
      'acceptTerms': true,
    };
  }
}

/// Key of the required DOCUMENT field that holds the live selfie.
const String kSelfieFieldKey = 'selfie';
