import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/storage/bank_details_store.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_skeleton.dart';
import '../../../../core/widgets/app_ui.dart';
import '../../../../core/widgets/common_buttons.dart';
import '../../../../core/widgets/railcab_app_logo.dart';
import '../../data/auth_repository.dart';
import '../../domain/auth_state.dart';
import '../../providers/auth_provider.dart';

/// Required KYC documents — keys must match the `documentType` values used by
/// the upload-documents screen (SimpleDetailScreen kind: 'upload-documents')
/// and the backend's /driver/{id}/documents endpoint.
const _requiredDocs = [
  (Icons.credit_card_outlined, 'aadhaar', 'Aadhaar Card'),
  (Icons.drive_eta_outlined, 'licence', "Driver's Licence"),
  (Icons.directions_car_outlined, 'rc', 'Vehicle RC'),
  (Icons.verified_user_outlined, 'insurance', 'Vehicle Insurance'),
  (Icons.health_and_safety_outlined, 'puc', 'Pollution Certificate'),
  (Icons.badge_outlined, 'permit', 'Permit / Badge'),
  (Icons.person_outline, 'profile_pic', 'Profile Photo'),
];

/// Backend onboarding pipeline stages in order, used to derive a real
/// progress checklist instead of a hardcoded percentage.
const _pipelineOrder = [
  DriverOnboardingStatus.registered,
  DriverOnboardingStatus.docsUploaded,
  DriverOnboardingStatus.underReview,
  DriverOnboardingStatus.docsVerified,
  DriverOnboardingStatus.bgvInProgress,
  DriverOnboardingStatus.active,
];

int _pipelineRank(String? status) {
  final index = _pipelineOrder.indexOf((status ?? '').toUpperCase());
  return index < 0 ? 0 : index;
}

class PendingApprovalScreen extends ConsumerStatefulWidget {
  const PendingApprovalScreen({super.key});

  @override
  ConsumerState<PendingApprovalScreen> createState() =>
      _PendingApprovalScreenState();
}

class _PendingApprovalScreenState extends ConsumerState<PendingApprovalScreen> {
  bool _loadingDocs = true;
  bool _refreshing = false;
  Set<String> _uploadedTypes = {};

  @override
  void initState() {
    super.initState();
    Future.microtask(_loadDocuments);
  }

  Future<void> _loadDocuments() async {
    final driverId = ref.read(authStateProvider).driverId;
    if (driverId == null) {
      setState(() => _loadingDocs = false);
      return;
    }
    try {
      final docs =
          await ref.read(authRepositoryProvider).fetchDocuments(driverId);
      if (!mounted) return;
      setState(() {
        _uploadedTypes = docs
            .map((d) => d['documentType']?.toString())
            .whereType<String>()
            .toSet();
        _loadingDocs = false;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() => _loadingDocs = false);
    }
  }

  Future<void> _refresh() async {
    setState(() => _refreshing = true);
    await ref.read(authStateProvider.notifier).refreshOnboardingStatus();
    await _loadDocuments();
    if (!mounted) return;
    setState(() => _refreshing = false);

    final status = ref.read(authStateProvider).onboardingStatus;
    if (status != DriverOnboardingStatus.active) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            DriverOnboardingStatus.isPending(status)
                ? 'Still under review — check back soon.'
                : 'Status updated.',
          ),
        ),
      );
    }
    // If now active, the build() below switches to the Approved celebration
    // view — the driver taps "Start Driving" to continue, rather than being
    // silently redirected away.
  }

  @override
  Widget build(BuildContext context) {
    final auth = ref.watch(authStateProvider);

    if (auth.onboardingStatus == DriverOnboardingStatus.active) {
      return _ApprovedView(name: auth.user?.name);
    }
    if (auth.isOnboardingRejected) {
      return _ActionRequiredView(
        reason: auth.user?.rejectionReason,
        refreshing: _refreshing,
        onRefresh: _refresh,
        onReupload: () => context.push('/detail/upload-documents'),
      );
    }
    return _PendingTrackerView(
      rank: _pipelineRank(auth.onboardingStatus),
      loadingDocs: _loadingDocs,
      uploadedTypes: _uploadedTypes,
      refreshing: _refreshing,
      onRefresh: _refresh,
      onUpload: () => context.push('/detail/upload-documents'),
      onLogout: () async {
        await ref.read(authStateProvider.notifier).logout();
        if (context.mounted) context.go('/login');
      },
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Pending — real pipeline progress tracker + document checklist
// ─────────────────────────────────────────────────────────────────────────────

class _PendingTrackerView extends StatelessWidget {
  const _PendingTrackerView({
    required this.rank,
    required this.loadingDocs,
    required this.uploadedTypes,
    required this.refreshing,
    required this.onRefresh,
    required this.onUpload,
    required this.onLogout,
  });

  final int rank;
  final bool loadingDocs;
  final Set<String> uploadedTypes;
  final bool refreshing;
  final VoidCallback onRefresh;
  final VoidCallback onUpload;
  final VoidCallback onLogout;

  static const _stages = [
    'Mobile Verification',
    'Documents Submitted',
    'Document Verification',
    'Background Verification',
    'Final Approval',
  ];

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final missingCount = _requiredDocs.length - uploadedTypes.length;
    // Stage thresholds along the 6-point pipeline rank (0=registered .. 5=active).
    const thresholds = [0, 1, 3, 4, 5];

    return Scaffold(
      backgroundColor: palette.background,
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.fromLTRB(20, 24, 20, 28),
          children: [
            Center(child: riderAppLogo(size: 64)),
            const SizedBox(height: 20),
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
                    width: 54,
                    height: 54,
                    decoration: BoxDecoration(
                      color: Colors.white.withValues(alpha: 0.16),
                      borderRadius: BorderRadius.circular(16),
                    ),
                    child: const Icon(Icons.hourglass_top_rounded, color: Colors.white, size: 30),
                  ),
                  const SizedBox(height: 16),
                  const Text(
                    'Application Under Review',
                    style: TextStyle(color: Colors.white, fontSize: 22, fontWeight: FontWeight.w900),
                  ),
                  const SizedBox(height: 6),
                  Text(
                    "We're verifying your details. This usually takes 24-48 hours — we'll notify you the moment you're approved.",
                    style: TextStyle(
                      color: Colors.white.withValues(alpha: 0.9),
                      fontSize: 13.5,
                      fontWeight: FontWeight.w600,
                      height: 1.4,
                    ),
                  ),
                  const SizedBox(height: 16),
                  Row(
                    children: [
                      Expanded(
                        child: ClipRRect(
                          borderRadius: BorderRadius.circular(8),
                          child: TweenAnimationBuilder<double>(
                            tween: Tween(begin: 0, end: rank / 5),
                            duration: const Duration(milliseconds: 500),
                            curve: Curves.easeOutCubic,
                            builder: (context, value, _) => LinearProgressIndicator(
                              value: value,
                              minHeight: 6,
                              backgroundColor: Colors.white.withValues(alpha: 0.25),
                              valueColor: const AlwaysStoppedAnimation(Colors.white),
                            ),
                          ),
                        ),
                      ),
                      const SizedBox(width: 10),
                      Text(
                        '${((rank / 5) * 100).round()}%',
                        style: const TextStyle(color: Colors.white, fontSize: 13, fontWeight: FontWeight.w900),
                      ),
                    ],
                  ),
                ],
              ),
            ),
            const SizedBox(height: 18),
            Container(
              padding: const EdgeInsets.all(16),
              decoration: BoxDecoration(
                color: palette.card,
                borderRadius: BorderRadius.circular(18),
                border: Border.all(color: palette.border),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  for (var i = 0; i < _stages.length; i++) ...[
                    _StageRow(
                      label: _stages[i],
                      state: rank >= thresholds[i]
                          ? _StageState.done
                          : (i > 0 && rank >= thresholds[i - 1])
                              ? _StageState.inProgress
                              : _StageState.pending,
                    ),
                    if (i != _stages.length - 1) const SizedBox(height: 14),
                  ],
                ],
              ),
            ),
            const SizedBox(height: 18),
            Container(
              padding: const EdgeInsets.all(16),
              decoration: BoxDecoration(
                color: palette.card,
                borderRadius: BorderRadius.circular(18),
                border: Border.all(color: palette.border),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      Text(
                        'Document checklist',
                        style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w900, fontSize: 16),
                      ),
                      const Spacer(),
                      if (!loadingDocs)
                        StatusPill(
                          missingCount == 0 ? AppStatus.verified : AppStatus.pending,
                          label: missingCount == 0 ? 'All submitted' : '$missingCount pending',
                        ),
                    ],
                  ),
                  const SizedBox(height: 12),
                  if (loadingDocs)
                    Column(
                      children: List.generate(
                        4,
                        (i) => const Padding(
                          padding: EdgeInsets.symmetric(vertical: 6),
                          child: SkeletonLine(),
                        ),
                      ),
                    )
                  else
                    for (final doc in _requiredDocs)
                      Padding(
                        padding: const EdgeInsets.symmetric(vertical: 6),
                        child: Row(
                          children: [
                            Icon(
                              uploadedTypes.contains(doc.$2)
                                  ? Icons.check_circle_rounded
                                  : Icons.radio_button_unchecked_rounded,
                              size: 18,
                              color: uploadedTypes.contains(doc.$2) ? palette.success : palette.textMuted,
                            ),
                            const SizedBox(width: 10),
                            Icon(doc.$1, size: 16, color: palette.textSecondary),
                            const SizedBox(width: 8),
                            Expanded(
                              child: Text(
                                doc.$3,
                                style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w600, fontSize: 13.5),
                              ),
                            ),
                            StatusPill(
                              uploadedTypes.contains(doc.$2) ? AppStatus.verified : AppStatus.pending,
                            ),
                          ],
                        ),
                      ),
                ],
              ),
            ),
            const SizedBox(height: 18),
            FilledButton.icon(
              onPressed: onUpload,
              icon: const Icon(Icons.upload_file_rounded),
              label: Text(missingCount == 0 ? 'Review documents' : 'Upload documents'),
            ),
            const SizedBox(height: 10),
            OutlinedButton.icon(
              onPressed: refreshing ? null : onRefresh,
              icon: refreshing
                  ? const SizedBox(width: 16, height: 16, child: CircularProgressIndicator(strokeWidth: 2))
                  : const Icon(Icons.refresh_rounded),
              label: const Text('Refresh Status'),
            ),
            const SizedBox(height: 10),
            TextButton(onPressed: onLogout, child: const Text('Log out')),
          ],
        ),
      ),
    );
  }
}

enum _StageState { done, inProgress, pending }

class _StageRow extends StatelessWidget {
  const _StageRow({required this.label, required this.state});

  final String label;
  final _StageState state;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final (icon, color, badge) = switch (state) {
      _StageState.done => (Icons.check_circle_rounded, palette.success, null),
      _StageState.inProgress => (Icons.autorenew_rounded, palette.warning, 'In Progress'),
      _StageState.pending => (Icons.radio_button_unchecked_rounded, palette.textMuted, 'Pending'),
    };
    return Row(
      children: [
        Icon(icon, size: 20, color: color),
        const SizedBox(width: 12),
        Expanded(
          child: Text(
            label,
            style: TextStyle(
              color: palette.textPrimary,
              fontWeight: state == _StageState.done ? FontWeight.w700 : FontWeight.w500,
            ),
          ),
        ),
        if (badge != null)
          Text(badge, style: TextStyle(color: color, fontSize: 12, fontWeight: FontWeight.w700)),
      ],
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Action Required — a specific document needs attention
// ─────────────────────────────────────────────────────────────────────────────

class _ActionRequiredView extends StatelessWidget {
  const _ActionRequiredView({
    required this.reason,
    required this.refreshing,
    required this.onRefresh,
    required this.onReupload,
  });

  final String? reason;
  final bool refreshing;
  final VoidCallback onRefresh;
  final VoidCallback onReupload;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.fromLTRB(20, 24, 20, 28),
          children: [
            Center(child: riderAppLogo(size: 64)),
            const SizedBox(height: 20),
            Container(
              padding: const EdgeInsets.all(24),
              decoration: BoxDecoration(
                color: palette.warning.withValues(alpha: 0.10),
                borderRadius: BorderRadius.circular(24),
                border: Border.all(color: palette.warning.withValues(alpha: 0.30)),
              ),
              child: Column(
                children: [
                  Container(
                    width: 64,
                    height: 64,
                    decoration: BoxDecoration(color: palette.warning.withValues(alpha: 0.16), shape: BoxShape.circle),
                    child: Icon(Icons.warning_amber_rounded, color: palette.warning, size: 34),
                  ),
                  const SizedBox(height: 16),
                  Text(
                    'Action Required',
                    style: TextStyle(color: palette.textPrimary, fontSize: 22, fontWeight: FontWeight.w900),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    (reason?.isNotEmpty == true)
                        ? reason!
                        : 'We could not verify one of your documents. Please re-upload a clearer copy.',
                    textAlign: TextAlign.center,
                    style: TextStyle(color: palette.textSecondary, fontSize: 13.5, height: 1.4),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 24),
            CommonPrimaryButton(
              label: 'Re-upload Document',
              onPressed: onReupload,
              icon: Icons.upload_file_rounded,
              color: palette.warning,
            ),
            const SizedBox(height: 10),
            CommonSecondaryButton(
              label: 'Contact Support',
              onPressed: () => context.push('/detail/support'),
              icon: const Icon(Icons.support_agent_outlined),
            ),
            const SizedBox(height: 10),
            OutlinedButton.icon(
              onPressed: refreshing ? null : onRefresh,
              icon: refreshing
                  ? const SizedBox(width: 16, height: 16, child: CircularProgressIndicator(strokeWidth: 2))
                  : const Icon(Icons.refresh_rounded),
              label: const Text('Refresh Status'),
            ),
          ],
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Approved — celebratory hand-off into the dashboard
// ─────────────────────────────────────────────────────────────────────────────

class _ApprovedView extends ConsumerStatefulWidget {
  const _ApprovedView({required this.name});

  final String? name;

  @override
  ConsumerState<_ApprovedView> createState() => _ApprovedViewState();
}

class _ApprovedViewState extends ConsumerState<_ApprovedView> {
  bool _loading = true;
  Map<String, dynamic> _profile = const {};
  Set<String> _uploadedDocTypes = {};

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  Future<void> _load() async {
    final driverId = ref.read(authStateProvider).driverId;
    if (driverId == null) {
      setState(() => _loading = false);
      return;
    }
    try {
      // Vehicle/mobile come from Rider_DispatchService; bank details are stored
      // only on this device (BankDetailsStore) since no service keeps them.
      final results = await Future.wait([
        ref.read(authRepositoryProvider).fetchProfile(driverId),
        ref.read(bankDetailsStoreProvider).load(),
        ref.read(authRepositoryProvider).fetchDocuments(driverId),
      ]);
      if (!mounted) return;
      final dispatchProfile = results[0] as Map<String, dynamic>;
      final bank = results[1] as BankDetails;
      setState(() {
        _profile = {
          ...dispatchProfile,
          'bankDetails': bank.isEmpty
              ? null
              : {'bankName': bank.bankName, 'accountNumber': bank.accountNumber},
        };
        _uploadedDocTypes = (results[2] as List<Map<String, dynamic>>)
            .map((d) => d['documentType']?.toString())
            .whereType<String>()
            .toSet();
        _loading = false;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() => _loading = false);
    }
  }

  String? _maskAccount(String? number) {
    if (number == null || number.length <= 4) return number;
    return '•••• ${number.substring(number.length - 4)}';
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final auth = ref.watch(authStateProvider);
    final displayName = (widget.name?.trim().isNotEmpty == true)
        ? widget.name!.trim()
        : (auth.user?.name?.trim().isNotEmpty == true ? auth.user!.name!.trim() : 'Driver');
    final phone = _profile['mobile']?.toString() ?? auth.phone;
    final vehicleNumber = _profile['vehicleNumber']?.toString();
    final vehicleModel = _profile['vehicleModel']?.toString();
    final bank = _profile['bankDetails'];
    final bankMap = bank is Map ? Map<String, dynamic>.from(bank) : null;
    final bankName = bankMap?['bankName']?.toString();
    final maskedAccount = _maskAccount(bankMap?['accountNumber']?.toString());

    final rows = <(IconData, String, String, bool)>[
      if (_uploadedDocTypes.contains('aadhaar'))
        (Icons.badge_outlined, 'Identity Verification', 'Aadhaar Card', true),
      if (_uploadedDocTypes.contains('licence'))
        (Icons.drive_eta_outlined, 'Driving Licence', 'Verified', true),
      if (vehicleNumber?.isNotEmpty == true)
        (
          Icons.directions_car_outlined,
          'Vehicle Verification',
          vehicleModel?.isNotEmpty == true ? '$vehicleNumber ($vehicleModel)' : vehicleNumber!,
          true,
        ),
      if (bankName?.isNotEmpty == true || maskedAccount != null)
        (
          Icons.account_balance_outlined,
          'Bank Account',
          [bankName, maskedAccount].where((s) => s?.isNotEmpty == true).join(' '),
          true,
        ),
      // Reaching this screen at all means the account status is ACTIVE, so
      // background verification is implicitly complete — no separate API
      // exposes a distinct status for it.
      (Icons.shield_outlined, 'Background Verification', 'Completed', true),
    ];

    return Scaffold(
      backgroundColor: palette.background,
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.fromLTRB(20, 32, 20, 28),
          children: [
            Center(
              child: Container(
                width: 88,
                height: 88,
                decoration: BoxDecoration(color: palette.success.withValues(alpha: 0.12), shape: BoxShape.circle),
                child: Icon(Icons.celebration_rounded, color: palette.success, size: 48),
              ),
            ),
            const SizedBox(height: 20),
            Text(
              "You're Approved!",
              textAlign: TextAlign.center,
              style: TextStyle(color: palette.textPrimary, fontSize: 26, fontWeight: FontWeight.w900),
            ),
            const SizedBox(height: 6),
            Text(
              'Your BEST RIDE driver account is now active, $displayName. '
              "You're all set to hit the road and start earning.",
              textAlign: TextAlign.center,
              style: TextStyle(color: palette.textSecondary, fontSize: 14, height: 1.4),
            ),
            const SizedBox(height: 24),
            // ── Profile card ─────────────────────────────────────────────
            Container(
              padding: const EdgeInsets.all(16),
              decoration: BoxDecoration(
                color: palette.card,
                borderRadius: BorderRadius.circular(18),
                border: Border.all(color: palette.border),
              ),
              child: Row(
                children: [
                  CircleAvatar(
                    radius: 26,
                    backgroundColor: palette.primarySoft,
                    backgroundImage: auth.user?.profileImageUrl != null
                        ? NetworkImage(auth.user!.profileImageUrl!)
                        : null,
                    child: auth.user?.profileImageUrl == null
                        ? Icon(Icons.person_rounded, color: palette.primary)
                        : null,
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(displayName, style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w800, fontSize: 15)),
                        if (auth.driverId != null)
                          Text('Driver ID: ${auth.driverId}', style: TextStyle(color: palette.textMuted, fontSize: 11)),
                        const SizedBox(height: 6),
                        const StatusPill(AppStatus.active, label: 'Active Driver'),
                      ],
                    ),
                  ),
                  if (phone?.isNotEmpty == true)
                    Column(
                      crossAxisAlignment: CrossAxisAlignment.end,
                      children: [
                        Icon(Icons.phone_outlined, size: 16, color: palette.textMuted),
                        const SizedBox(height: 4),
                        Text(phone!, style: TextStyle(color: palette.textSecondary, fontSize: 11)),
                      ],
                    ),
                ],
              ),
            ),
            const SizedBox(height: 18),
            // ── Verified details ─────────────────────────────────────────
            Container(
              padding: const EdgeInsets.all(16),
              decoration: BoxDecoration(
                color: palette.card,
                borderRadius: BorderRadius.circular(18),
                border: Border.all(color: palette.border),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text('Verified Details', style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w900, fontSize: 16)),
                  const SizedBox(height: 2),
                  Text(
                    'Your documents and information have been successfully verified.',
                    style: TextStyle(color: palette.textSecondary, fontSize: 12),
                  ),
                  const SizedBox(height: 14),
                  if (_loading)
                    Column(children: List.generate(4, (_) => const Padding(padding: EdgeInsets.symmetric(vertical: 8), child: SkeletonLine())))
                  else
                    for (var i = 0; i < rows.length; i++) ...[
                      Row(
                        children: [
                          Icon(rows[i].$1, size: 20, color: palette.primary),
                          const SizedBox(width: 12),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(rows[i].$2, style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w700, fontSize: 13.5)),
                                Text(rows[i].$3, style: TextStyle(color: palette.textSecondary, fontSize: 12)),
                              ],
                            ),
                          ),
                          const StatusPill(AppStatus.verified),
                        ],
                      ),
                      if (i != rows.length - 1) const SizedBox(height: 14),
                    ],
                ],
              ),
            ),
            const SizedBox(height: 24),
            CommonPrimaryButton(
              label: 'Start Driving',
              onPressed: () => context.go('/dashboard'),
              icon: Icons.local_taxi_rounded,
              color: palette.success,
            ),
            const SizedBox(height: 8),
            Center(
              child: TextButton(
                onPressed: () => context.go('/dashboard'),
                child: Text('Go to Dashboard', style: TextStyle(color: palette.textSecondary)),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
