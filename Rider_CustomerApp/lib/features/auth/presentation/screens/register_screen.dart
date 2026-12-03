import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../../core/widgets/primary_button.dart';
import '../../../onboarding/data/onboarding_models.dart';
import '../../../onboarding/data/onboarding_repository.dart';
import '../../../onboarding/presentation/screens/onboarding_form_screen.dart';

/// Onboarding type code customer registration creates a submission for — must match an
/// AdminOnboardingTypeController-created + published type on the backend.
const _kOnboardingType = 'CUSTOMER';

/// Registration no longer calls Rider_UAM directly: the account is created by
/// Rider_OnboardingService itself, only once this submission is approved (see
/// AccountProvisioningService on the backend). Until then there is no account and no login —
/// this screen's only job is to create/resume the submission and render the admin-configured
/// OnboardingFormScreen, which collects every field (including name/mobile/email/city) via the
/// published CUSTOMER schema. The submissionId is the applicant's only handle on their own
/// progress across app restarts, so it's persisted locally (SecureStorageService) until approved.
class RegisterScreen extends ConsumerStatefulWidget {
  const RegisterScreen({super.key});

  @override
  ConsumerState<RegisterScreen> createState() => _RegisterScreenState();
}

enum _Phase { loading, intro, form, pendingReview, approved, accountCreationFailed }

class _RegisterScreenState extends ConsumerState<RegisterScreen> {
  _Phase _phase = _Phase.loading;
  String? _submissionId;
  OnboardingSubmission? _result;
  /// Latest answers saved on the submission, used to pre-fill the form when editing again.
  Map<String, dynamic> _prefill = {};
  String? _error;

  @override
  void initState() {
    super.initState();
    _resumeIfPending();
  }

  Future<void> _resumeIfPending() async {
    final storage = ref.read(secureStorageProvider);
    final type = await storage.getPendingOnboardingType();
    final id = await storage.getPendingOnboardingSubmissionId();
    if (type != _kOnboardingType || id == null) {
      if (!mounted) return;
      // Straight into the steps -- the intro screen only appears if starting fails.
      await _start();
      return;
    }
    try {
      final submission = await ref.read(onboardingRepositoryProvider).getSubmission(
            type: _kOnboardingType,
            submissionId: id,
          );
      if (!mounted) return;
      _submissionId = id;
      _applyResult(submission);
    } catch (_) {
      // The stored submission no longer resolves (deleted, or a stale id from a previous
      // install) — start over rather than get stuck.
      await storage.clearPendingOnboarding();
      if (!mounted) return;
      setState(() => _phase = _Phase.intro);
    }
  }

  Future<void> _start() async {
    setState(() {
      _phase = _Phase.loading;
      _error = null;
    });
    try {
      final submission = await ref.read(onboardingRepositoryProvider).createSubmission(
            type: _kOnboardingType,
          );
      await ref.read(secureStorageProvider).savePendingOnboarding(_kOnboardingType, submission.id);
      if (!mounted) return;
      setState(() {
        _submissionId = submission.id;
        _phase = _Phase.form;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _error = 'Unable to start registration. Please try again.';
        _phase = _Phase.intro;
      });
    }
  }

  void _applyResult(OnboardingSubmission result) {
    setState(() {
      _result = result;
      _prefill = result.answers;
      switch (result.status) {
        case 'APPROVED':
          ref.read(secureStorageProvider).clearPendingOnboarding();
          _phase = _Phase.approved;
        case 'UNDER_REVIEW':
        case 'SUBMITTED':
          _phase = _Phase.pendingReview;
        case 'ACCOUNT_CREATION_FAILED':
          _phase = _Phase.accountCreationFailed;
        case 'REJECTED':
          // Validation failed at submit() (not a human rejection on this auto-approved type) —
          // let the applicant keep editing the same submission rather than dead-end them.
          _error = result.rejectionReason ?? 'Please check your answers and try again.';
          _phase = _Phase.form;
        default:
          _phase = _Phase.form;
      }
    });
  }

  /// "Try again" on the account-creation-failed screen. Re-fetching the status (the old behaviour)
  /// can never fix it -- the server only re-attempts creating the account when the submission is
  /// submitted again -- so this re-submits, then shows whatever the server now says.
  Future<void> _retryAccountCreation() async {
    final id = _submissionId;
    if (id == null) return;
    setState(() => _phase = _Phase.loading);
    try {
      final submission = await ref.read(onboardingRepositoryProvider).submit(
            type: _kOnboardingType,
            submissionId: id,
          );
      if (!mounted) return;
      _applyResult(submission);
    } catch (_) {
      if (!mounted) return;
      setState(() => _phase = _Phase.accountCreationFailed);
    }
  }

  Future<void> _refreshPendingStatus() async {
    final id = _submissionId;
    if (id == null) return;
    setState(() => _phase = _Phase.loading);
    try {
      final submission = await ref.read(onboardingRepositoryProvider).getSubmission(
            type: _kOnboardingType,
            submissionId: id,
          );
      if (!mounted) return;
      _applyResult(submission);
    } catch (_) {
      if (!mounted) return;
      setState(() => _phase = _Phase.pendingReview);
    }
  }

  @override
  Widget build(BuildContext context) {
    switch (_phase) {
      case _Phase.loading:
        return Scaffold(
          backgroundColor: context.palette.background,
          body: const Center(child: CircularProgressIndicator()),
        );
      case _Phase.form:
        return OnboardingFormScreen(
          onboardingType: _kOnboardingType,
          submissionId: _submissionId!,
          initialAnswers: _prefill,
          // A reviewer sent the application back: tell the applicant what to fix.
          correctionNote: _result?.status == 'NEEDS_CORRECTION' ? _result?.returnReason : null,
          onFinished: _applyResult,
        );
      case _Phase.pendingReview:
        return _PendingReviewView(onRefresh: _refreshPendingStatus, onLogin: () => context.go('/login'), reference: _result?.reference);
      case _Phase.accountCreationFailed:
        return _AccountCreationFailedView(
          onRetry: _retryAccountCreation,
          onEdit: () => setState(() => _phase = _Phase.form),
          reason: _result?.rejectionReason,
        );
      case _Phase.approved:
        return _ApprovedView(
          userId: _result?.subjectId,
          onLogin: () => context.go('/login'),
        );
      case _Phase.intro:
        return _IntroView(error: _error, onStart: _start);
    }
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Intro — the only screen left here with no form fields of its own; everything is collected by
// the dynamic OnboardingFormScreen that follows.
// ─────────────────────────────────────────────────────────────────────────────

class _IntroView extends StatelessWidget {
  const _IntroView({required this.error, required this.onStart});

  final String? error;
  final VoidCallback onStart;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          const AppScreenHeader(title: 'Create Account', subtitle: 'Register to start booking rides'),
          Expanded(
            child: ListView(
              padding: const EdgeInsets.fromLTRB(20, 14, 20, 28),
              children: [
                Container(
                  padding: const EdgeInsets.all(18),
                  decoration: BoxDecoration(
                    gradient: LinearGradient(
                      colors: [palette.primary, palette.primaryDark],
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                    ),
                    borderRadius: BorderRadius.circular(24),
                  ),
                  child: Row(
                    children: [
                      Container(
                        width: 54,
                        height: 54,
                        decoration: BoxDecoration(
                          color: AppColors.white.withValues(alpha: 0.14),
                          borderRadius: BorderRadius.circular(16),
                        ),
                        child: const Icon(Icons.local_taxi_rounded, color: AppColors.white),
                      ),
                      const SizedBox(width: 14),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text('Create your rider account',
                                style: TextStyle(color: AppColors.white, fontSize: 18, fontWeight: FontWeight.w900)),
                            const SizedBox(height: 4),
                            Text(
                              'A few quick questions and your account is ready.',
                              style: TextStyle(color: AppColors.white.withValues(alpha: 0.82), fontWeight: FontWeight.w600),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ),
                if (error != null) ...[
                  const SizedBox(height: 14),
                  Text(error!, style: TextStyle(color: palette.error, fontWeight: FontWeight.w600)),
                ],
                const SizedBox(height: 18),
                PrimaryButton(label: 'Get started', icon: Icons.arrow_forward_rounded, onPressed: onStart),
                const SizedBox(height: 12),
                TextButton(
                  onPressed: () => context.go('/login'),
                  child: const Text('Already have an account? Log in'),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Pending human review (UNDER_REVIEW/SUBMITTED) — no account exists yet, so there's nothing to
// log into; the applicant can only check back later.
// ─────────────────────────────────────────────────────────────────────────────

class _PendingReviewView extends StatelessWidget {
  const _PendingReviewView({required this.onRefresh, required this.onLogin, this.reference});

  final VoidCallback onRefresh;
  final VoidCallback onLogin;

  /// The short reference the applicant can quote to support.
  final String? reference;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      body: Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(Icons.hourglass_top_rounded, color: palette.primary, size: 48),
              const SizedBox(height: 16),
              Text(
                'Your application is under review',
                textAlign: TextAlign.center,
                style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w900, fontSize: 18),
              ),
              const SizedBox(height: 8),
              Text(
                'We\'ll let you know once it\'s approved. You can check back here any time.',
                textAlign: TextAlign.center,
                style: TextStyle(color: palette.textSecondary, fontWeight: FontWeight.w600),
              ),
              if (reference != null && reference!.isNotEmpty) ...[
                const SizedBox(height: 16),
                SelectableText(
                  'Your reference: $reference',
                  textAlign: TextAlign.center,
                  style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w800, letterSpacing: 0.4),
                ),
              ],
              const SizedBox(height: 24),
              PrimaryButton(label: 'Check status', icon: Icons.refresh_rounded, onPressed: onRefresh),
              const SizedBox(height: 12),
              TextButton(onPressed: onLogin, child: const Text('Already approved? Log in')),
            ],
          ),
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// UAM/profile-service account creation failed after approval — an infra issue, not the
// applicant's fault; worth distinguishing from a content rejection.
// ─────────────────────────────────────────────────────────────────────────────

class _AccountCreationFailedView extends StatelessWidget {
  const _AccountCreationFailedView({required this.onRetry, required this.onEdit, this.reason});

  final VoidCallback onRetry;

  /// Back to the form with the saved answers, to correct whatever the server rejected.
  final VoidCallback onEdit;

  /// Server's explanation (SubmissionResponse.rejectionReason), shown when present.
  final String? reason;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      body: Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(Icons.error_outline_rounded, color: palette.error, size: 48),
              const SizedBox(height: 16),
              Text(
                'We hit a snag creating your account',
                textAlign: TextAlign.center,
                style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w900, fontSize: 18),
              ),
              const SizedBox(height: 8),
              Text(
                'Your application was approved, but we couldn\'t finish setting up your account. Please try again shortly.',
                textAlign: TextAlign.center,
                style: TextStyle(color: palette.textSecondary, fontWeight: FontWeight.w600),
              ),
              if (reason != null && reason!.trim().isNotEmpty) ...[
                const SizedBox(height: 12),
                Text(
                  reason!,
                  textAlign: TextAlign.center,
                  style: TextStyle(color: palette.error, fontWeight: FontWeight.w600),
                ),
              ],
              const SizedBox(height: 24),
              PrimaryButton(label: 'Try again', icon: Icons.refresh_rounded, onPressed: onRetry),
              const SizedBox(height: 12),
              OutlinedButton.icon(
                onPressed: onEdit,
                icon: const Icon(Icons.edit_rounded),
                label: const Text('Edit my details'),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Approved — a real Rider_UAM account now exists; login is by OTP, same as before.
// ─────────────────────────────────────────────────────────────────────────────

class _ApprovedView extends StatelessWidget {
  const _ApprovedView({required this.userId, required this.onLogin});

  final String? userId;
  final VoidCallback onLogin;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          Container(
            decoration: BoxDecoration(
              gradient: LinearGradient(
                colors: [AppColors.primaryDark, AppColors.primary],
                begin: Alignment.topLeft,
                end: Alignment.bottomRight,
              ),
            ),
            child: SafeArea(
              bottom: false,
              child: Padding(
                padding: const EdgeInsets.fromLTRB(16, 12, 16, 20),
                child: Row(
                  children: [
                    Container(
                      width: 38,
                      height: 38,
                      decoration: BoxDecoration(
                        color: AppColors.white.withValues(alpha: 0.18),
                        borderRadius: BorderRadius.circular(10),
                      ),
                      child: const Icon(Icons.check_circle_rounded, color: AppColors.white, size: 20),
                    ),
                    const SizedBox(width: 10),
                    const Text('Account Ready',
                        style: TextStyle(color: AppColors.white, fontSize: 16, fontWeight: FontWeight.w800)),
                  ],
                ),
              ),
            ),
          ),
          Expanded(
            child: ListView(
              padding: const EdgeInsets.fromLTRB(20, 14, 20, 28),
              children: [
                Container(
                  padding: const EdgeInsets.all(20),
                  decoration: BoxDecoration(
                    gradient: LinearGradient(
                      colors: [palette.primaryDark, palette.primary],
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                    ),
                    borderRadius: BorderRadius.circular(24),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Container(
                        width: 58,
                        height: 58,
                        decoration: BoxDecoration(
                          color: AppColors.white.withValues(alpha: 0.16),
                          borderRadius: BorderRadius.circular(18),
                        ),
                        child: const Icon(Icons.verified_rounded, color: AppColors.white, size: 34),
                      ),
                      const SizedBox(height: 18),
                      const Text(
                        'Your rider account is ready',
                        style: TextStyle(color: AppColors.white, fontSize: 24, fontWeight: FontWeight.w900),
                      ),
                      const SizedBox(height: 6),
                      Text(
                        'Login with OTP, confirm pickup, choose payment, and book your first ride.',
                        style: TextStyle(color: AppColors.white.withValues(alpha: 0.86), fontWeight: FontWeight.w700, height: 1.35),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 18),
                FilledButton.icon(
                  onPressed: onLogin,
                  icon: const Icon(Icons.login_rounded),
                  label: const Text('Login with OTP'),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
