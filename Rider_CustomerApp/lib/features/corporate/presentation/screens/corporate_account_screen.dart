import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../../core/widgets/app_loading.dart';
import '../../../../core/widgets/app_confirmation_dialog.dart';
import '../../data/corporate_repository.dart';

class CorporateAccountScreen extends ConsumerStatefulWidget {
  const CorporateAccountScreen({super.key});

  @override
  ConsumerState<CorporateAccountScreen> createState() =>
      _CorporateAccountScreenState();
}

class _CorporateAccountScreenState
    extends ConsumerState<CorporateAccountScreen> {
  bool _isLoading = true;
  Map<String, dynamic>? _enrollment;
  bool _isSaving = false;

  final TextEditingController _accountIdController = TextEditingController();
  final TextEditingController _costCenterController = TextEditingController();
  final TextEditingController _employeeCodeController = TextEditingController();

  String _userId = '';

  @override
  void initState() {
    super.initState();
    _init();
  }

  Future<void> _init() async {
    final storage = ref.read(secureStorageProvider);
    final uid = await storage.getUserId();
    _userId = uid ?? '';
    await _loadEnrollment();
  }

  Future<void> _loadEnrollment() async {
    if (_userId.isEmpty) {
      setState(() => _isLoading = false);
      return;
    }
    setState(() => _isLoading = true);
    try {
      final result = await ref
          .read(corporateRepositoryProvider)
          .getCorporateForCustomer(_userId);
      setState(() {
        _enrollment = result;
        _isLoading = false;
      });
    } catch (_) {
      setState(() => _isLoading = false);
    }
  }

  Future<void> _enroll() async {
    final accountId = _accountIdController.text.trim();
    final costCenter = _costCenterController.text.trim();
    final employeeCode = _employeeCodeController.text.trim();

    if (accountId.isEmpty) {
      _showError('Please enter a Corporate Account ID.');
      return;
    }
    if (costCenter.isEmpty) {
      _showError('Please enter a Cost Center.');
      return;
    }
    if (employeeCode.isEmpty) {
      _showError('Please enter your Employee Code.');
      return;
    }

    setState(() => _isSaving = true);
    try {
      await ref.read(corporateRepositoryProvider).enrollEmployee(
            customerId: _userId,
            corporateAccountId: accountId,
            costCenter: costCenter,
            employeeCode: employeeCode,
          );
      _accountIdController.clear();
      _costCenterController.clear();
      _employeeCodeController.clear();
      await _loadEnrollment();
    } catch (_) {
      setState(() => _isSaving = false);
      _showError('Failed to link account. Please verify the details and try again.');
    }
  }

  Future<void> _deactivate() async {
    final confirmed = await showAppConfirmationDialog(
      context: context,
      title: 'Remove corporate link?',
      message: 'Future rides will no longer be billed to your company. '
          'You can link the account again later.',
      confirmLabel: 'Remove',
      icon: Icons.business_center_outlined,
      confirmIcon: Icons.link_off_rounded,
      tone: AppConfirmationTone.danger,
    );
    if (!confirmed) return;

    setState(() => _isSaving = true);
    try {
      await ref
          .read(corporateRepositoryProvider)
          .deactivateEnrollment(_userId);
      await _loadEnrollment();
    } catch (_) {
      setState(() => _isSaving = false);
      _showError('Failed to remove corporate link. Please try again.');
    }
  }

  void _showError(String message) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(message),
        backgroundColor: AppColors.uiFFE53935,
      ),
    );
  }

  @override
  void dispose() {
    _accountIdController.dispose();
    _costCenterController.dispose();
    _employeeCodeController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      body: Column(
        children: [
          const AppScreenHeader(
            title: 'Corporate Account',
            subtitle: 'Manage your organization travel account',
          ),
          Expanded(child: _buildBody()),
        ],
      ),
    );
  }

  Widget _buildBody() {
    if (_isLoading) {
      return const AppLoadingState(
        label: 'Loading corporate account...',
      );
    }
    if (_enrollment != null) {
      return _buildEnrolledView();
    }
    return _buildEnrollForm();
  }

  // ── Enrolled view ──────────────────────────────────────────────────────────

  Widget _buildEnrolledView() {
    // Backend shape is {account: {...}, employee: {...}} (CorporateEnrollmentResponse) —
    // was previously read as flat top-level fields here, which never matched either the
    // monolith's or this service's actual nested response (always fell through to '—').
    final account = _enrollment!['account'] as Map<String, dynamic>? ?? const {};
    final employee = _enrollment!['employee'] as Map<String, dynamic>? ?? const {};
    final accountName = account['name']?.toString() ?? employee['corporateAccountId']?.toString() ?? '—';
    final costCenter = employee['costCenter']?.toString() ?? '—';
    final employeeCode = employee['employeeCode']?.toString() ?? '—';

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Container(
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            color: AppColors.primarySoft,
            borderRadius: BorderRadius.circular(12),
            border: Border.all(
              color: AppColors.primary.withValues(alpha: 0.3),
            ),
          ),
          child: Row(
            children: [
              Container(
                padding: const EdgeInsets.all(10),
                decoration: BoxDecoration(
                  color: AppColors.primary.withValues(alpha: 0.12),
                  shape: BoxShape.circle,
                ),
                child: Icon(
                  Icons.business_outlined,
                  color: AppColors.primary,
                  size: 26,
                ),
              ),
              const SizedBox(width: 14),
              Expanded(
                child: Text(
                  'Corporate Account Linked',
                  style: TextStyle(
                    fontWeight: FontWeight.w800,
                    fontSize: 15,
                    color: AppColors.primary,
                  ),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 16),
        _buildInfoCard(accountName, costCenter, employeeCode),
        const SizedBox(height: 16),
        Text(
          'Corporate rides are billed to your company account.',
          style: TextStyle(
            fontSize: 13,
            color: AppColors.textSecondary,
            fontWeight: FontWeight.w500,
          ),
          textAlign: TextAlign.center,
        ),
        const SizedBox(height: 24),
        OutlinedButton.icon(
          onPressed: _isSaving ? null : _deactivate,
          icon: _isSaving
              ? const SizedBox(
                  height: 18,
                  width: 18,
                  child: CircularProgressIndicator(
                    color: AppColors.uiFFE53935,
                    strokeWidth: 2,
                  ),
                )
              : Icon(Icons.link_off, color: AppColors.uiFFE53935),
          label: Text('Remove Corporate Link'),
          style: OutlinedButton.styleFrom(
            foregroundColor: AppColors.uiFFE53935,
            side: BorderSide(color: AppColors.uiFFE53935),
            minimumSize: const Size.fromHeight(50),
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(12),
            ),
          ),
        ),
      ],
    );
  }

  Widget _buildInfoCard(
    String accountName,
    String costCenter,
    String employeeCode,
  ) {
    return Container(
      decoration: BoxDecoration(
        color: AppColors.card,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: AppColors.border),
      ),
      child: Column(
        children: [
          _buildInfoRow(Icons.corporate_fare_outlined, 'Account', accountName),
          Divider(height: 1, color: AppColors.border),
          _buildInfoRow(Icons.folder_outlined, 'Cost Center', costCenter),
          Divider(height: 1, color: AppColors.border),
          _buildInfoRow(Icons.badge_outlined, 'Employee Code', employeeCode),
        ],
      ),
    );
  }

  Widget _buildInfoRow(IconData icon, String label, String value) {
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
      child: Row(
        children: [
          Icon(icon, size: 20, color: AppColors.textSecondary),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  label,
                  style: TextStyle(
                    fontSize: 11,
                    color: AppColors.textMuted,
                    fontWeight: FontWeight.w600,
                  ),
                ),
                const SizedBox(height: 2),
                Text(
                  value,
                  style: TextStyle(
                    fontSize: 14,
                    fontWeight: FontWeight.w700,
                    color: AppColors.textPrimary,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  // ── Enroll form ────────────────────────────────────────────────────────────

  Widget _buildEnrollForm() {
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Text(
          'Link Corporate Account',
          style: TextStyle(
            fontSize: 20,
            fontWeight: FontWeight.w900,
            color: AppColors.textPrimary,
          ),
        ),
        const SizedBox(height: 4),
        Text(
          'Enter the details provided by your HR or admin team.',
          style: TextStyle(
            fontSize: 13,
            color: AppColors.textSecondary,
            fontWeight: FontWeight.w500,
          ),
        ),
        const SizedBox(height: 20),
        Container(
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            color: AppColors.card,
            borderRadius: BorderRadius.circular(12),
            border: Border.all(color: AppColors.border),
          ),
          child: Column(
            children: [
              TextFormField(
                controller: _accountIdController,
                decoration: const InputDecoration(
                  labelText: 'Corporate Account ID',
                  hintText: 'Get this from your HR/admin',
                  prefixIcon: Icon(Icons.corporate_fare_outlined),
                ),
              ),
              const SizedBox(height: 14),
              TextFormField(
                controller: _costCenterController,
                textCapitalization: TextCapitalization.words,
                decoration: const InputDecoration(
                  labelText: 'Cost Center',
                  prefixIcon: Icon(Icons.folder_outlined),
                ),
              ),
              const SizedBox(height: 14),
              TextFormField(
                controller: _employeeCodeController,
                decoration: const InputDecoration(
                  labelText: 'Employee Code',
                  prefixIcon: Icon(Icons.badge_outlined),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 24),
        FilledButton(
          onPressed: _isSaving ? null : _enroll,
          style: FilledButton.styleFrom(
            backgroundColor: AppColors.primary,
            minimumSize: const Size.fromHeight(54),
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(12),
            ),
          ),
          child: _isSaving
              ? const SizedBox(
                  height: 22,
                  width: 22,
                  child: CircularProgressIndicator(
                    color: AppColors.white,
                    strokeWidth: 2.5,
                  ),
                )
              : Text(
                  'Link Account',
                  style: TextStyle(
                    fontSize: 16,
                    fontWeight: FontWeight.w800,
                    color: AppColors.white,
                  ),
                ),
        ),
      ],
    );
  }
}
