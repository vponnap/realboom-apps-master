import 'package:confetti/confetti.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_card.dart';
import '../../../../core/widgets/common_buttons.dart';
import '../../../onboarding/data/drive_location_models.dart';
import '../../../onboarding/data/onboarding_constants.dart';
import '../../../onboarding/data/onboarding_models.dart';
import '../../../onboarding/data/onboarding_repository.dart';
import '../../../onboarding/presentation/screens/onboarding_form_screen.dart';
import '../../../onboarding/presentation/widgets/drive_location_step.dart';

/// Onboarding type code driver registration creates a submission for — must match an
/// AdminOnboardingTypeController-created + published type on the backend.
const _kOnboardingType = kDriverOnboardingType;

/// Registration no longer calls Rider_UAM/Rider_DispatchService directly: the account is
/// created by Rider_OnboardingService itself, only once this submission is approved by a human
/// reviewer (see AccountProvisioningService on the backend). Until then there is no account and
/// no login -- this screen's only job is to create/resume
/// the submission and hand off to the admin-configured OnboardingFormScreen, which now collects
/// every field (name/mobile/email/city, vehicle details, KYC documents) via the published
/// DRIVER schema. The submissionId is the applicant's only handle on their own progress across
/// app restarts, so it's persisted locally (SecureStorageService) until approved.
///
/// Vehicle/license/KYC-document collection was already migrated to the dynamic schema before
/// this change; this rewrite moves identity (name/mobile/email/city) onto the same schema and
/// removes the old Personal Details + Review wizard steps entirely. There is deliberately no
/// consent screen of its own any more: everything the applicant sees comes from the published
/// DRIVER schema, so a terms/consent declaration, if wanted, is just a CHECKBOX field there
/// (Onboarding Forms in the admin app).
class RegistrationScreen extends ConsumerStatefulWidget {
  const RegistrationScreen({super.key});

  @override
  ConsumerState<RegistrationScreen> createState() => _RegistrationScreenState();
}

enum _Phase { loading, driveLocation, startFailed, form, pendingReview, approved, accountCreationFailed }

class _RegistrationScreenState extends ConsumerState<RegistrationScreen> {
  _Phase _phase = _Phase.loading;
  String? _submissionId;

  /// The answer to "Where will you drive?", sent when the submission is created (and again on a retry).
  DriveLocationChoice _driveLocation = const DriveLocationChoice();
  OnboardingSubmission? _result;
  /// Latest answers saved on the submission, used to pre-fill the form when editing again.
  Map<String, dynamic> _prefill = {};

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
      _askDriveLocation();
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
      _askDriveLocation();
    }
  }

  /// A new application starts with "Where will you drive?" (organization, then city and franchise).
  void _askDriveLocation() => setState(() => _phase = _Phase.driveLocation);

  void _onDriveLocationChosen(DriveLocationChoice choice) {
    _driveLocation = choice;
    _startOnboarding();
  }

  Future<void> _startOnboarding() async {
    setState(() => _phase = _Phase.loading);
    try {
      final submission = await ref.read(onboardingRepositoryProvider).createSubmission(
            type: _kOnboardingType,
            organizationCode: _driveLocation.organizationCode,
            franchiseId: _driveLocation.franchiseId,
          );
      await ref.read(secureStorageProvider).savePendingOnboarding(_kOnboardingType, submission.id);
      if (!mounted) return;
      setState(() {
        _submissionId = submission.id;
        _phase = _Phase.form;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() => _phase = _Phase.startFailed);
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
          // Required-field validation failed at submit() -- let the applicant keep editing the
          // same submission rather than dead-end them.
          _phase = _Phase.form;
          WidgetsBinding.instance.addPostFrameCallback((_) {
            if (!mounted) return;
            ScaffoldMessenger.of(context).showSnackBar(
              SnackBar(content: Text(result.rejectionReason ?? 'Please check your answers and try again.')),
            );
          });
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

  Future<void> _refreshStatus() async {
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
      case _Phase.driveLocation:
        return DriveLocationStep(
          onboardingType: _kOnboardingType,
          onConfirmed: _onDriveLocationChosen,
          onBack: () => context.go('/login'),
        );
      case _Phase.startFailed:
        return _StartFailedView(onRetry: _startOnboarding, onBack: () => context.go('/login'));
      case _Phase.form:
        return OnboardingFormScreen(
          onboardingType: _kOnboardingType,
          submissionId: _submissionId!,
          // Fills config-driven options (vehicle types) for where the driver drives; null when resumed.
          organizationCode: _driveLocation.organizationCode,
          city: _driveLocation.cityName,
          initialAnswers: _prefill,
          // A reviewer sent the application back: tell the applicant what to fix.
          correctionNote: _result?.status == 'NEEDS_CORRECTION' ? _result?.returnReason : null,
          onFinished: _applyResult,
        );
      case _Phase.pendingReview:
        return _PendingReviewView(onRefresh: _refreshStatus, reference: _result?.reference);
      case _Phase.accountCreationFailed:
        return _AccountCreationFailedView(
          onRetry: _retryAccountCreation,
          onEdit: () => setState(() => _phase = _Phase.form),
          reason: _result?.rejectionReason,
        );
      case _Phase.approved:
        return _SubmittedView(driverId: _result?.subjectId);
    }
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Shown only if creating the submission fails (offline, server down) -- registration otherwise
// goes straight into the form with no screen of its own in front of it.
// ─────────────────────────────────────────────────────────────────────────────

class _StartFailedView extends StatelessWidget {
  const _StartFailedView({required this.onRetry, required this.onBack});

  final VoidCallback onRetry;
  final VoidCallback onBack;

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
                'We couldn\'t start your application',
                textAlign: TextAlign.center,
                style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w900, fontSize: 18),
              ),
              const SizedBox(height: 8),
              Text(
                'Please check your connection and try again.',
                textAlign: TextAlign.center,
                style: TextStyle(color: palette.textSecondary, fontWeight: FontWeight.w600),
              ),
              const SizedBox(height: 24),
              CommonPrimaryButton(label: 'Try again', onPressed: onRetry, icon: Icons.refresh_rounded),
              const SizedBox(height: 12),
              TextButton(onPressed: onBack, child: const Text('Back to login')),
            ],
          ),
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Pending human review (UNDER_REVIEW/SUBMITTED) — no account exists yet, so there's nothing to
// log into; the applicant can only check back later.
// ─────────────────────────────────────────────────────────────────────────────

class _PendingReviewView extends StatelessWidget {
  const _PendingReviewView({required this.onRefresh, this.reference});

  final VoidCallback onRefresh;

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
                'Our team is verifying your details and documents. This usually takes 24-48 hours — you can check back here any time.',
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
              CommonPrimaryButton(label: 'Check status', onPressed: onRefresh, icon: Icons.refresh_rounded),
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
              CommonPrimaryButton(label: 'Try again', onPressed: onRetry, icon: Icons.refresh_rounded),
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
// Approved — a real Rider_UAM account + driver profile now exist; login is by mobile/email,
// same as before.
// ─────────────────────────────────────────────────────────────────────────────

/// The approved driver's id. The label sits above the value (a long UUID next to a label in one
/// row squeezes the label to one letter per line and overflows), the value wraps freely, and a copy
/// button hands the full id to support or the admin team.
class _DriverIdCard extends StatelessWidget {
  const _DriverIdCard({required this.driverId});

  final String driverId;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return AppCard(
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.center,
        children: [
          Container(
            width: 40,
            height: 40,
            decoration: BoxDecoration(color: palette.primary.withValues(alpha: 0.10), shape: BoxShape.circle),
            child: Icon(Icons.badge_outlined, color: palette.primary, size: 22),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'YOUR DRIVER ID',
                  style: TextStyle(
                    color: palette.textMuted,
                    fontSize: 11,
                    fontWeight: FontWeight.w700,
                    letterSpacing: 0.8,
                  ),
                ),
                const SizedBox(height: 2),
                Text(
                  driverId,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                    color: palette.textPrimary,
                    fontSize: 13,
                    fontWeight: FontWeight.w700,
                    fontFeatures: const [FontFeature.tabularFigures()],
                  ),
                ),
              ],
            ),
          ),
          IconButton(
            tooltip: 'Copy ID',
            visualDensity: VisualDensity.compact,
            icon: Icon(Icons.copy_rounded, color: palette.textSecondary, size: 20),
            onPressed: () async {
              await Clipboard.setData(ClipboardData(text: driverId));
              if (!context.mounted) return;
              ScaffoldMessenger.of(context)
                ..hideCurrentSnackBar()
                ..showSnackBar(const SnackBar(content: Text('Driver ID copied')));
            },
          ),
        ],
      ),
    );
  }
}

/// What happens after approval, so a new driver is not left guessing at the end of a long form.
class _NextStepsCard extends StatelessWidget {
  const _NextStepsCard();

  static const _steps = <({IconData icon, String title, String body})>[
    (icon: Icons.login_rounded, title: 'Log in', body: 'Use the mobile number you registered with.'),
    (icon: Icons.power_settings_new_rounded, title: 'Go online', body: 'Switch online from the home screen to receive ride requests.'),
    (icon: Icons.verified_user_outlined, title: 'Keep documents valid', body: 'Expired documents pause your account until they are renewed.'),
  ];

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return AppCard(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'WHAT HAPPENS NEXT',
            style: TextStyle(color: palette.textMuted, fontSize: 11, fontWeight: FontWeight.w700, letterSpacing: 0.8),
          ),
          const SizedBox(height: 12),
          for (var i = 0; i < _steps.length; i++) ...[
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Icon(_steps[i].icon, color: palette.primary, size: 22),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(_steps[i].title,
                          style: TextStyle(color: palette.textPrimary, fontSize: 14, fontWeight: FontWeight.w700)),
                      const SizedBox(height: 2),
                      Text(_steps[i].body, style: TextStyle(color: palette.textSecondary, fontSize: 13, height: 1.3)),
                    ],
                  ),
                ),
              ],
            ),
            if (i != _steps.length - 1) const SizedBox(height: 14),
          ],
        ],
      ),
    );
  }
}

class _SubmittedView extends StatefulWidget {
  const _SubmittedView({required this.driverId});

  final String? driverId;

  @override
  State<_SubmittedView> createState() => _SubmittedViewState();
}

class _SubmittedViewState extends State<_SubmittedView> with SingleTickerProviderStateMixin {
  late final ConfettiController _confetti;
  late final AnimationController _badgeController;
  late final Animation<double> _badgeScale;

  @override
  void initState() {
    super.initState();
    _confetti = ConfettiController(duration: const Duration(seconds: 2));
    _badgeController = AnimationController(vsync: this, duration: const Duration(milliseconds: 700));
    _badgeScale = CurvedAnimation(parent: _badgeController, curve: Curves.elasticOut);
    _badgeController.forward();
    _confetti.play();
  }

  @override
  void dispose() {
    _confetti.dispose();
    _badgeController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      body: Stack(
        alignment: Alignment.topCenter,
        children: [
          SafeArea(
            child: ListView(
              padding: const EdgeInsets.fromLTRB(20, 40, 20, 28),
              children: [
                Center(
                  child: ScaleTransition(
                    scale: _badgeScale,
                    child: Container(
                      width: 84,
                      height: 84,
                      decoration: BoxDecoration(color: palette.success.withValues(alpha: 0.12), shape: BoxShape.circle),
                      child: Icon(Icons.check_circle_rounded, color: palette.success, size: 48),
                    ),
                  ),
                ),
                const SizedBox(height: 20),
                Text(
                  'Application Approved!',
                  textAlign: TextAlign.center,
                  style: TextStyle(color: palette.textPrimary, fontSize: 24, fontWeight: FontWeight.w900),
                ),
                const SizedBox(height: 6),
                Text(
                  'Your driver account is ready. Log in to start accepting rides.',
                  textAlign: TextAlign.center,
                  style: TextStyle(color: palette.textSecondary, fontSize: 14),
                ),
                const SizedBox(height: 24),
                if (widget.driverId != null) ...[
                  _DriverIdCard(driverId: widget.driverId!),
                  const SizedBox(height: 16),
                ],
                const _NextStepsCard(),
                const SizedBox(height: 24),
                CommonPrimaryButton(
                  label: 'Log In',
                  onPressed: () => context.go('/login'),
                  icon: Icons.login_rounded,
                ),
              ],
            ),
          ),
          ConfettiWidget(
            confettiController: _confetti,
            blastDirectionality: BlastDirectionality.explosive,
            numberOfParticles: 24,
            maxBlastForce: 22,
            minBlastForce: 8,
            gravity: 0.25,
            shouldLoop: false,
            colors: [palette.primary, palette.success, palette.accent, palette.ratingGold],
          ),
        ],
      ),
    );
  }
}
