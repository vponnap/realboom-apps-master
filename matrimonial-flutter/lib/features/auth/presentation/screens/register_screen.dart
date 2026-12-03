import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/primary_button.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../../core/network/api_exception.dart';
import '../../../onboarding/domain/onboarding_models.dart';
import '../../../onboarding/domain/signup_organization.dart';
import '../../../onboarding/presentation/widgets/organization_picker.dart';
import '../../../onboarding/providers/registration_controller.dart';
import '../../../profile/presentation/screens/create_profile_wizard_screen.dart';

enum _Phase {
  loading,
  organizationsFailed,
  chooseOrganization,
  startFailed,
  form,
  pendingReview,
  approved,
  accountCreationFailed,
}

/// Registration. A new member has no account yet: this screen creates (or
/// resumes) an onboarding submission and shows the registration wizard that
/// collects the answers, then shows what the server decided. On approval the
/// backend creates the account and profile, and the member signs in with a
/// mobile OTP — there is no password to set.
class RegisterScreen extends ConsumerStatefulWidget {
  const RegisterScreen({super.key});

  @override
  ConsumerState<RegisterScreen> createState() => _RegisterScreenState();
}

class _RegisterScreenState extends ConsumerState<RegisterScreen> {
  _Phase _phase = _Phase.loading;
  String? _submissionId;
  OnboardingSubmission? _result;
  String? _error;
  List<SignupOrganization> _organizations = const [];
  String? _organizationsError;

  @override
  void initState() {
    super.initState();
    _start();
  }

  RegistrationController get _controller =>
      ref.read(registrationControllerProvider.notifier);

  /// A stored submission is resumed as is. Otherwise the open organizations
  /// are loaded first: none or one needs no choice (one is still sent), more
  /// than one asks the applicant to pick.
  Future<void> _start() async {
    setState(() => _phase = _Phase.loading);
    if (await _controller.hasPendingSubmission()) {
      return _begin(null);
    }
    if (!mounted) return;
    await _loadOrganizations();
  }

  Future<void> _loadOrganizations({String? note}) async {
    setState(() => _phase = _Phase.loading);
    final List<SignupOrganization> organizations;
    try {
      organizations = await _controller.loadOrganizations();
    } on ApiException {
      if (!mounted) return;
      setState(() => _phase = _Phase.organizationsFailed);
      return;
    }
    if (!mounted) return;
    if (organizations.length > 1) {
      setState(() {
        _organizations = organizations;
        _organizationsError = note;
        _phase = _Phase.chooseOrganization;
      });
      return;
    }
    await _begin(organizations.isEmpty ? null : organizations.first.code);
  }

  /// Resumes or creates the submission; if the server still says a choice is
  /// required (the list changed meanwhile), shows the picker.
  Future<void> _begin(String? organizationCode) async {
    setState(() => _phase = _Phase.loading);
    final submission = await _controller.resumeOrStart(
      organizationCode: organizationCode,
    );
    if (!mounted) return;
    if (submission == null) {
      final state = ref.read(registrationControllerProvider);
      if (state.organizationRequired) {
        await _loadOrganizations(note: state.errorMessage);
        return;
      }
      setState(() => _phase = _Phase.startFailed);
      return;
    }
    _submissionId = submission.id;
    _apply(submission);
  }

  /// Maps the server's submission status to the screen to show.
  void _apply(OnboardingSubmission result) {
    setState(() {
      _result = result;
      switch (result.status) {
        case SubmissionStatuses.approved:
          _controller.clearPending();
          _phase = _Phase.approved;
        case SubmissionStatuses.submitted:
        case SubmissionStatuses.underReview:
          _phase = _Phase.pendingReview;
        case SubmissionStatuses.accountCreationFailed:
          _phase = _Phase.accountCreationFailed;
        case SubmissionStatuses.rejected:
          // Required-field validation failed at submit (the form is
          // auto-approved, so this is not a human rejection): let the
          // applicant correct the same submission.
          _error = result.rejectionReason;
          _phase = _Phase.form;
        default:
          _phase = _Phase.form;
      }
    });
  }

  Future<void> _check(Future<OnboardingSubmission?> Function() call) async {
    final previous = _phase;
    setState(() => _phase = _Phase.loading);
    final result = await call();
    if (!mounted) return;
    if (result == null) {
      setState(() => _phase = previous);
      return;
    }
    _apply(result);
  }

  @override
  Widget build(BuildContext context) {
    // Watched so the controller is not disposed while a request is in flight.
    ref.watch(registrationControllerProvider);
    final l10n = AppLocalizations.of(context);
    final id = _submissionId;

    switch (_phase) {
      case _Phase.loading:
        return Scaffold(
          backgroundColor: context.palette.background,
          body: const Center(child: CircularProgressIndicator()),
        );
      case _Phase.organizationsFailed:
        return _StatusView(
          icon: PhosphorIconsBold.wifiSlash,
          title: l10n.registerOrgLoadFailedTitle,
          message: l10n.registerOrgLoadFailedMessage,
          primaryLabel: l10n.registerTryAgain,
          onPrimary: _start,
          secondaryLabel: l10n.registerGoToSignIn,
          onSecondary: () => context.go('/login'),
        );
      case _Phase.chooseOrganization:
        return OrganizationPicker(
          organizations: _organizations,
          errorMessage: _organizationsError,
          onContinue: (org) => _begin(org.code),
        );
      case _Phase.startFailed:
        return _StatusView(
          icon: PhosphorIconsBold.wifiSlash,
          title: l10n.registerStartFailedTitle,
          message:
              ref.read(registrationControllerProvider).errorMessage ??
              l10n.registerStartFailedMessage,
          primaryLabel: l10n.registerTryAgain,
          onPrimary: _start,
          secondaryLabel: l10n.registerGoToSignIn,
          onSecondary: () => context.go('/login'),
        );
      case _Phase.form:
        return CreateProfileWizardScreen(
          submissionId: id!,
          correctionNote: _result?.status == SubmissionStatuses.needsCorrection
              ? _result?.returnReason
              : _error,
          onFinished: _apply,
        );
      case _Phase.pendingReview:
        return _StatusView(
          icon: PhosphorIconsBold.hourglassMedium,
          title: l10n.registerPendingTitle,
          message: l10n.registerPendingMessage,
          detail: _result?.reference == null
              ? null
              : l10n.registerPendingReference(_result!.reference!),
          primaryLabel: l10n.registerCheckStatus,
          onPrimary: () => _check(() => _controller.refreshStatus(id!)),
          secondaryLabel: l10n.registerGoToSignIn,
          onSecondary: () => context.go('/login'),
        );
      case _Phase.accountCreationFailed:
        return _StatusView(
          icon: PhosphorIconsBold.warningCircle,
          title: l10n.registerFailedTitle,
          message: l10n.registerFailedMessage,
          primaryLabel: l10n.registerTryAgain,
          onPrimary: () => _check(() => _controller.resubmit(id!)),
          secondaryLabel: l10n.registerEditDetails,
          onSecondary: () => setState(() => _phase = _Phase.form),
        );
      case _Phase.approved:
        return _StatusView(
          icon: PhosphorIconsBold.checkCircle,
          title: l10n.registerApprovedTitle,
          message: l10n.registerApprovedMessage,
          primaryLabel: l10n.registerGoToSignIn,
          onPrimary: () => context.go('/login'),
        );
    }
  }
}

class _StatusView extends StatelessWidget {
  const _StatusView({
    required this.icon,
    required this.title,
    required this.message,
    required this.primaryLabel,
    required this.onPrimary,
    this.detail,
    this.secondaryLabel,
    this.onSecondary,
  });

  final IconData icon;
  final String title;
  final String message;
  final String? detail;
  final String primaryLabel;
  final VoidCallback onPrimary;
  final String? secondaryLabel;
  final VoidCallback? onSecondary;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      body: SafeArea(
        child: Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(28),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Icon(icon, size: 64, color: palette.kumkum),
                const SizedBox(height: 20),
                Text(
                  title,
                  textAlign: TextAlign.center,
                  style: Theme.of(context).textTheme.headlineSmall,
                ),
                const SizedBox(height: 10),
                Text(
                  message,
                  textAlign: TextAlign.center,
                  style: Theme.of(context).textTheme.bodyMedium
                      ?.copyWith(color: palette.textSecondary),
                ),
                if (detail != null) ...[
                  const SizedBox(height: 10),
                  Text(
                    detail!,
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      color: palette.textMuted,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ],
                const SizedBox(height: 28),
                PrimaryButton(label: primaryLabel, onPressed: onPrimary),
                if (secondaryLabel != null) ...[
                  const SizedBox(height: 8),
                  TextButton(
                    onPressed: onSecondary,
                    child: Text(secondaryLabel!),
                  ),
                ],
              ],
            ),
          ),
        ),
      ),
    );
  }
}
