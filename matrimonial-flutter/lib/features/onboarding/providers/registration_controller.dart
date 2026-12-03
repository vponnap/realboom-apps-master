import 'dart:typed_data';

import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../../../core/network/api_exception.dart';
import '../../../core/storage/secure_storage.dart';
import '../data/email_verification_repository.dart';
import '../data/onboarding_repository.dart';
import '../data/signup_organization_repository.dart';
import '../domain/onboarding_models.dart';
import '../domain/signup_organization.dart';

part 'registration_controller.g.dart';

/// Error code the onboarding service answers a submit with while the email is not verified.
const String kEmailNotVerifiedErrorCode = 'EMAIL_NOT_VERIFIED';

class RegistrationState {
  const RegistrationState({
    this.errorMessage,
    this.errorCode,
    this.organizationRequired = false,
  });

  final String? errorMessage;

  /// The server's error code for the failure (for example `EMAIL_NOT_VERIFIED`).
  final String? errorCode;

  /// The server refused to submit because the email was not proved yet.
  bool get emailNotVerified => errorCode == kEmailNotVerifiedErrorCode;

  /// The server refused to start a submission because several organizations
  /// are open and no code was sent (400 "organizationCode is required").
  final bool organizationRequired;
}

/// Drives applicant registration against the onboarding service. The
/// submission id is the applicant's only handle (there is no account until
/// approval), so it is kept in secure storage and resumed across restarts.
///
/// Every method reports failure by returning null with [errorMessage] set,
/// never by throwing, so screens just branch on the result.
@riverpod
class RegistrationController extends _$RegistrationController {
  @override
  RegistrationState build() => const RegistrationState();

  void _fail(ApiException e) {
    if (!ref.mounted) return;
    state = RegistrationState(
      errorMessage: e.message,
      errorCode: e.errorCode,
      organizationRequired:
          e.status == 400 &&
          e.message.startsWith(SignupOrganizationApi.codeRequiredMessagePrefix),
    );
  }

  /// True when an earlier submission is stored, so the applicant resumes it
  /// (already stamped with its organization) instead of choosing again.
  Future<bool> hasPendingSubmission() async =>
      await ref.read(secureStorageProvider).getPendingSubmissionId() != null;

  /// Organizations open for self-signup. Throws [ApiException] on failure.
  Future<List<SignupOrganization>> loadOrganizations() =>
      ref.read(signupOrganizationRepositoryProvider).list();

  /// Resumes the stored submission, or starts a new one. A stored id the
  /// server no longer knows (404) is discarded; any other failure (offline)
  /// keeps it and returns null so the screen can offer a retry.
  ///
  /// [organizationCode] is sent only when a new submission is created.
  Future<OnboardingSubmission?> resumeOrStart({
    String? organizationCode,
  }) async {
    final storage = ref.read(secureStorageProvider);
    final repository = ref.read(onboardingRepositoryProvider);
    try {
      final storedId = await storage.getPendingSubmissionId();
      if (storedId != null) {
        try {
          return await repository.getSubmission(storedId);
        } on ApiException catch (e) {
          if (e.status != 404) rethrow;
          await storage.clearPendingSubmission();
        }
      }
      final created = await repository.createSubmission(
        organizationCode: organizationCode,
      );
      await storage.savePendingSubmissionId(created.id);
      return created;
    } on ApiException catch (e) {
      _fail(e);
      return null;
    }
  }

  /// Saves the answers and selfie, then submits. The returned status says
  /// whether the account was created (APPROVED), is awaiting review, failed
  /// validation (REJECTED, `rejectionReason` says why) or failed to provision.
  Future<OnboardingSubmission?> submit({
    required String submissionId,
    required ApplicantAnswers answers,
    required Uint8List selfie,
  }) async {
    try {
      return await ref
          .read(onboardingRepositoryProvider)
          .submitApplication(
            submissionId: submissionId,
            answers: answers,
            selfie: selfie,
          );
    } on ApiException catch (e) {
      _fail(e);
      return null;
    }
  }

  /// Submits again once the email is verified: the token goes in as an answer,
  /// then the (already complete) submission is submitted. Used after a submit was
  /// refused with `EMAIL_NOT_VERIFIED`, so the answers and the selfie are not sent twice.
  Future<OnboardingSubmission?> submitWithEmailToken({
    required String submissionId,
    required String verificationToken,
  }) async {
    final repository = ref.read(onboardingRepositoryProvider);
    try {
      await repository.patchAnswers(submissionId, {
        EmailVerificationRepository.tokenAnswerKey: verificationToken,
      });
      return await repository.submit(submissionId);
    } on ApiException catch (e) {
      _fail(e);
      return null;
    }
  }

  Future<OnboardingSubmission?> refreshStatus(String submissionId) async {
    try {
      return await ref
          .read(onboardingRepositoryProvider)
          .getSubmission(submissionId);
    } on ApiException catch (e) {
      _fail(e);
      return null;
    }
  }

  /// Re-submits an already complete submission: the server only re-attempts
  /// creating the account when it is submitted again.
  Future<OnboardingSubmission?> resubmit(String submissionId) async {
    try {
      return await ref.read(onboardingRepositoryProvider).submit(submissionId);
    } on ApiException catch (e) {
      _fail(e);
      return null;
    }
  }

  /// Forgets the stored submission once it is approved: from then on the
  /// applicant signs in instead.
  Future<void> clearPending() =>
      ref.read(secureStorageProvider).clearPendingSubmission();
}
