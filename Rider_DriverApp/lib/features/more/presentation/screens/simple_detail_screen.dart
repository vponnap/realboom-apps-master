import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart';

import '../../../../core/storage/bank_details_store.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_card.dart';
import '../../../../core/widgets/app_scroll_view.dart';
import '../../../../core/widgets/app_skeleton.dart';
import '../../../../core/widgets/app_ui.dart';
import '../widgets/driver_detail_scaffold.dart';
import '../../../auth/data/auth_repository.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../../profile/data/payout_account_repository.dart';
import '../../../profile/presentation/widgets/upi_id_card.dart';

class SimpleDetailScreen extends StatelessWidget {
  const SimpleDetailScreen({super.key, required this.kind});

  final String kind;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return DriverDetailScaffold(
      title: _title(),
      subtitle: _subtitle(),
      icon: _icon(),
      accent: _accent(palette),
      child: _body(context),
    );
  }

  String _title() {
    return switch (kind) {
      'bank' => 'Bank Details',
      'documents' => 'Documents',
      'upload-documents' => 'Upload Documents',
      'security-deposit' => 'Security Deposit',
      'terms' => 'Terms & Conditions',
      'privacy' => 'Privacy and Security',
      'legal' => 'Legal Compliance',
      _ => kind.split('-').map((p) => p.isEmpty ? p : '${p[0].toUpperCase()}${p.substring(1)}').join(' '),
    };
  }

  String _subtitle() {
    return switch (kind) {
      'bank' => 'Payout account and verification status',
      'documents' => 'Required driver and vehicle documents',
      'upload-documents' => 'Submit documents for verification',
      'security-deposit' => 'Deposit status and refund rules',
      'terms' => 'Driver platform agreement',
      'privacy' => 'Data, login and account controls',
      'legal' => 'Regulatory and compliance details',
      _ => 'BEST RIDE driver options',
    };
  }

  IconData _icon() {
    return switch (kind) {
      'bank' => Icons.account_balance_outlined,
      'documents' || 'upload-documents' => Icons.badge_outlined,
      'security-deposit' => Icons.security_outlined,
      'terms' => Icons.article_outlined,
      'privacy' => Icons.privacy_tip_outlined,
      'legal' => Icons.gavel_outlined,
      _ => Icons.info_outline,
    };
  }

  Color _accent(AppPalette palette) {
    return switch (kind) {
      'privacy' => palette.success,
      'security-deposit' => palette.warning,
      'legal' => palette.primaryDark,
      _ => palette.primary,
    };
  }

  Widget _body(BuildContext context) {
    return switch (kind) {
      'bank' => _BankScreen(),
      'documents' || 'upload-documents' => _DocumentsScreen(canUpload: kind == 'upload-documents'),
      'security-deposit' => _SecurityDepositScreen(),
      'terms' => _StaticTextScreen(
          icon: Icons.article_outlined,
          sections: _termsContent,
        ),
      'privacy' => _StaticTextScreen(
          icon: Icons.privacy_tip_outlined,
          sections: _privacyContent,
        ),
      'legal' => _StaticTextScreen(
          icon: Icons.gavel_outlined,
          sections: _legalContent,
        ),
      _ => _FallbackScreen(kind: kind),
    };
  }
}

// ── Bank Details ─────────────────────────────────────────────────────────────

/// Masks all but the last 4 digits, e.g. "1234567890" -> "•••• •••• 7890".
String _maskAccountNumber(String number) {
  // Already masked by the server ("XXXXXX1234").
  if (number.length <= 4 || number.contains('X')) return number;
  final last4 = number.substring(number.length - 4);
  return '•••• •••• $last4';
}

class _BankScreen extends ConsumerWidget {
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final driverId = ref.watch(authStateProvider).driverId;
    if (driverId == null) {
      return const Center(child: Text('Not authenticated'));
    }

    return FutureBuilder<BankDetails>(
      future: loadDisplayBankDetails(
        repository: ref.read(payoutAccountRepositoryProvider),
        store: ref.read(bankDetailsStoreProvider),
        driverId: driverId,
      ),
      builder: (context, snapshot) {
        final palette = context.palette;
        final loading =
            snapshot.connectionState != ConnectionState.done && snapshot.data == null;

        final bank = snapshot.data ?? const BankDetails();
        final holderName = bank.accountHolderName;
        final accountNumber = bank.accountNumber;
        final ifscCode = bank.ifscCode;
        final bankName = bank.bankName;
        final isLinked = bank.isComplete;

        if (loading) {
          return const AppScrollView(
            padding: EdgeInsets.zero,
            children: [
              SkeletonCard(height: 76, showLeading: true),
              SizedBox(height: 16),
              SkeletonCard(height: 220),
            ],
          );
        }

        return AppScrollView(
          padding: DriverDetailScaffold.listPadding(context),
          children: [
            AppCard(
              color: palette.primarySoft,
              child: Row(
                children: [
                  CircleAvatar(
                    radius: 22,
                    backgroundColor: palette.primary,
                    child: const Icon(Icons.account_balance, color: Colors.white),
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'Bank Account',
                          style: TextStyle(
                            color: palette.primaryDark,
                            fontWeight: FontWeight.w800,
                            fontSize: 15,
                          ),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          'Linked for earnings withdrawal',
                          style: TextStyle(color: palette.textSecondary, fontSize: 12),
                        ),
                      ],
                    ),
                  ),
                  StatusPill(
                    isLinked ? AppStatus.verified : AppStatus.pending,
                    label: isLinked ? 'Linked' : 'Not Set',
                  ),
                ],
              ),
            ),
            const SizedBox(height: 16),
            AppCard(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'Account Details',
                    style: TextStyle(
                      color: palette.textPrimary,
                      fontWeight: FontWeight.w800,
                      fontSize: 15,
                    ),
                  ),
                  const SizedBox(height: 16),
                  _BankField(
                    label: 'Account Holder Name',
                    hint: 'As per bank records',
                    value: holderName,
                  ),
                  const SizedBox(height: 14),
                  _BankField(
                    label: 'Account Number',
                    hint: 'Not linked',
                    value: _maskAccountNumber(accountNumber),
                  ),
                  const SizedBox(height: 14),
                  _BankField(
                    label: 'IFSC Code',
                    hint: 'Not on file',
                    value: ifscCode,
                  ),
                  const SizedBox(height: 14),
                  _BankField(
                    label: 'Bank Name',
                    hint: 'Not on file',
                    value: bankName,
                  ),
                ],
              ),
            ),
            const SizedBox(height: 14),
            UpiIdCard(driverId: driverId),
            const SizedBox(height: 14),
            AppCard(
              color: palette.warning.withValues(alpha: 0.07),
              child: Row(
                children: [
                  Icon(Icons.info_outline, color: palette.warning),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Text(
                      'These are the bank details on your driver profile, given at registration. Update them when you request a payout from your wallet.',
                      style: TextStyle(
                        color: palette.textSecondary,
                        fontSize: 13,
                        height: 1.4,
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ],
        );
      },
    );
  }
}

class _BankField extends StatelessWidget {
  const _BankField({required this.label, required this.hint, this.value});

  final String label;
  final String hint;
  final String? value;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final hasValue = value != null && value!.isNotEmpty;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          label,
          style: TextStyle(
            color: palette.textMuted,
            fontSize: 11,
            fontWeight: FontWeight.w600,
          ),
        ),
        const SizedBox(height: 6),
        Container(
          width: double.infinity,
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
          decoration: BoxDecoration(
            color: palette.background,
            borderRadius: BorderRadius.circular(8),
            border: Border.all(color: palette.border),
          ),
          child: Text(
            hasValue ? value! : hint,
            style: TextStyle(
              color: hasValue ? palette.textPrimary : palette.textMuted,
            ),
          ),
        ),
      ],
    );
  }
}

// ── Documents ─────────────────────────────────────────────────────────────────

class _DocumentsScreen extends ConsumerStatefulWidget {
  const _DocumentsScreen({required this.canUpload});

  final bool canUpload;

  static const _docs = [
    (Icons.credit_card_outlined, 'aadhaar', 'Aadhaar Card', 'Identity proof'),
    (Icons.drive_eta_outlined, 'licence', "Driver's Licence", 'Valid DL required'),
    (Icons.directions_car_outlined, 'rc', 'Vehicle RC', 'Registration certificate'),
    (Icons.verified_user_outlined, 'insurance', 'Vehicle Insurance', 'Valid policy'),
    (Icons.health_and_safety_outlined, 'puc', 'Pollution Certificate', 'PUC certificate'),
    (Icons.badge_outlined, 'permit', 'Permit / Badge', 'State taxi permit'),
    (Icons.person_outline, 'profile_pic', 'Profile Photo', 'Clear face photo'),
  ];

  @override
  ConsumerState<_DocumentsScreen> createState() => _DocumentsScreenState();
}

class _DocumentsScreenState extends ConsumerState<_DocumentsScreen> {
  final _picker = ImagePicker();
  bool _loading = true;
  String? _uploadingType;
  Map<String, Map<String, dynamic>> _uploaded = {};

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
      final docs = await ref.read(authRepositoryProvider).fetchDocuments(driverId);
      if (!mounted) return;
      setState(() {
        _uploaded = {
          for (final doc in docs)
            if (doc['documentType'] != null) doc['documentType'].toString(): doc,
        };
        _loading = false;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() => _loading = false);
    }
  }

  Future<void> _upload(String documentType) async {
    final driverId = ref.read(authStateProvider).driverId;
    if (driverId == null) {
      _showMessage('Login again to upload documents');
      return;
    }

    final file = await _picker.pickImage(
      source: ImageSource.gallery,
      imageQuality: 86,
    );
    if (file == null) return;

    setState(() => _uploadingType = documentType);
    try {
      final uploaded = await ref.read(authRepositoryProvider).uploadDocument(
            driverId: driverId,
            documentType: documentType,
            fileName: file.name,
            bytes: await file.readAsBytes(),
          );
      if (!mounted) return;
      setState(() {
        _uploaded[documentType] = uploaded;
        _uploadingType = null;
      });
      _showMessage('Document uploaded');
    } catch (_) {
      if (!mounted) return;
      setState(() => _uploadingType = null);
      _showMessage('Unable to upload document');
    }
  }

  void _showMessage(String message) {
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(message)));
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    if (_loading) {
      return const SkeletonList(itemCount: 7, itemHeight: 76, showLeading: true);
    }
    return AppScrollView(
      padding: DriverDetailScaffold.listPadding(context),
      children: [
        if (widget.canUpload)
          AppCard(
            color: palette.primarySoft,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Icon(Icons.cloud_upload_outlined, color: palette.primary),
                    const SizedBox(width: 10),
                    Text(
                      'Upload Documents',
                      style: TextStyle(
                        color: palette.primaryDark,
                        fontWeight: FontWeight.w800,
                        fontSize: 15,
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                Text(
                  'Submit clear photos of each required document for verification. Accepted formats: JPG or PNG.',
                  style: TextStyle(
                    color: palette.textSecondary,
                    fontSize: 13,
                    height: 1.4,
                  ),
                ),
              ],
            ),
        ),
        if (widget.canUpload) const SizedBox(height: 16),
        Text(
          'Required Documents',
          style: TextStyle(
            color: palette.textPrimary,
            fontSize: 16,
            fontWeight: FontWeight.w900,
          ),
        ),
        const SizedBox(height: 12),
        for (final doc in _DocumentsScreen._docs)
          AppCard(
            margin: const EdgeInsets.only(bottom: 10),
            child: Row(
              children: [
                CircleAvatar(
                  radius: 20,
                  backgroundColor: palette.primarySoft,
                  child: Icon(doc.$1, color: palette.primary, size: 18),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        doc.$3,
                        style: TextStyle(
                          color: palette.textPrimary,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      Text(
                        _uploaded.containsKey(doc.$2) ? 'Uploaded for review' : doc.$4,
                        style: TextStyle(
                          color: _uploaded.containsKey(doc.$2)
                              ? palette.success
                              : palette.textSecondary,
                          fontSize: 12,
                          fontWeight: _uploaded.containsKey(doc.$2)
                              ? FontWeight.w800
                              : FontWeight.w400,
                        ),
                      ),
                    ],
                  ),
                ),
                if (widget.canUpload)
                  OutlinedButton(
                    onPressed: _uploadingType == null ? () => _upload(doc.$2) : null,
                    style: OutlinedButton.styleFrom(
                      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
                      minimumSize: Size.zero,
                      tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                    ),
                    child: _uploadingType == doc.$2
                        ? const SizedBox(
                            width: 14,
                            height: 14,
                            child: CircularProgressIndicator(strokeWidth: 2),
                          )
                        : Text(
                            _uploaded.containsKey(doc.$2) ? 'Replace' : 'Upload',
                            style: const TextStyle(fontSize: 12),
                          ),
                  )
                else
                  StatusPill(
                    _uploaded.containsKey(doc.$2) ? AppStatus.pending : AppStatus.actionRequired,
                    label: _uploaded.containsKey(doc.$2) ? 'Uploaded' : 'Pending',
                  ),
              ],
            ),
          ),
        const SizedBox(height: 4),
        AppCard(
          color: palette.warning.withValues(alpha: 0.07),
          child: Row(
            children: [
              Icon(Icons.info_outline, color: palette.warning, size: 20),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  'Document verification may take 1-2 business days. Contact support for urgent updates.',
                  style: TextStyle(
                    color: palette.textSecondary,
                    fontSize: 12,
                    height: 1.4,
                  ),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}

// ── Security Deposit ─────────────────────────────────────────────────────────

class _SecurityDepositScreen extends StatelessWidget {
  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return AppScrollView(
      padding: DriverDetailScaffold.listPadding(context),
      children: [
        AppCard(
          child: Column(
            children: [
              Row(
                children: [
                  CircleAvatar(
                    radius: 24,
                    backgroundColor: palette.primarySoft,
                    child: Icon(Icons.security, color: palette.primary, size: 24),
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'Security Deposit',
                          style: TextStyle(
                            color: palette.textPrimary,
                            fontWeight: FontWeight.w800,
                            fontSize: 16,
                          ),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          'Refundable upon exit from platform',
                          style: TextStyle(
                            color: palette.textSecondary,
                            fontSize: 12,
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 16),
              const Divider(),
              const SizedBox(height: 12),
              const _DepositRow(label: 'Deposit Amount', value: '₹2,000'),
              const SizedBox(height: 10),
              const _DepositRow(label: 'Status', value: 'Not Paid'),
              const SizedBox(height: 10),
              const _DepositRow(label: 'Payment Mode', value: 'UPI / Bank Transfer'),
            ],
          ),
        ),
        const SizedBox(height: 14),
        AppCard(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Container(
                    width: 34,
                    height: 34,
                    decoration: BoxDecoration(
                      color: palette.primary.withValues(alpha: 0.10),
                      borderRadius: BorderRadius.circular(8),
                    ),
                    child: Icon(Icons.info_outline_rounded,
                        color: palette.primary, size: 17),
                  ),
                  const SizedBox(width: 10),
                  Text(
                    'About Security Deposit',
                    style: TextStyle(
                      color: palette.textPrimary,
                      fontWeight: FontWeight.w800,
                      fontSize: 14,
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 10),
              const _InfoPoint(text: 'A one-time refundable deposit is required to activate your driver account.'),
              const _InfoPoint(text: 'The deposit is held as security against any dues or policy violations.'),
              const _InfoPoint(text: 'It is fully refunded when you exit the platform, subject to settlement of dues.'),
              const _InfoPoint(text: 'To pay or query your deposit status, contact admin support.'),
            ],
          ),
        ),
      ],
    );
  }
}

class _DepositRow extends StatelessWidget {
  const _DepositRow({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Row(
      children: [
        Text(label, style: TextStyle(color: palette.textSecondary)),
        const Spacer(),
        Text(
          value,
          style: TextStyle(
            color: palette.textPrimary,
            fontWeight: FontWeight.w800,
          ),
        ),
      ],
    );
  }
}

class _InfoPoint extends StatelessWidget {
  const _InfoPoint({required this.text});

  final String text;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Padding(
      padding: const EdgeInsets.only(top: 6),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Padding(
            padding: const EdgeInsets.only(top: 1),
            child: Icon(Icons.check_circle_rounded,
                size: 15, color: palette.primary),
          ),
          const SizedBox(width: 8),
          Expanded(
            child: Text(
              text,
              style: TextStyle(
                color: palette.textSecondary,
                fontSize: 13,
                height: 1.4,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

// ── Static Text (Terms / Privacy / Legal) ────────────────────────────────────

class _StaticTextScreen extends StatelessWidget {
  const _StaticTextScreen({required this.icon, required this.sections});

  final IconData icon;
  final List<(String, String)> sections;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return AppScrollView(
      padding: DriverDetailScaffold.listPadding(context),
      children: [
        for (final section in sections)
          AppCard(
            margin: const EdgeInsets.only(bottom: 12),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  section.$1,
                  style: TextStyle(
                    color: palette.textPrimary,
                    fontSize: 14,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 8),
                Divider(height: 1, color: palette.border),
                const SizedBox(height: 10),
                Text(
                  section.$2,
                  style: TextStyle(
                    color: palette.textSecondary,
                    height: 1.6,
                    fontSize: 13,
                  ),
                ),
              ],
            ),
          ),
      ],
    );
  }
}

// ── Fallback ──────────────────────────────────────────────────────────────────

class _FallbackScreen extends StatelessWidget {
  const _FallbackScreen({required this.kind});

  final String kind;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return AppScrollView(
      padding: DriverDetailScaffold.listPadding(context),
      children: [
        AppCard(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Icon(Icons.info_outline, color: palette.primary, size: 34),
              const SizedBox(height: 12),
              Text(
                kind.split('-').map((p) => p.isEmpty ? p : '${p[0].toUpperCase()}${p.substring(1)}').join(' '),
                style: TextStyle(
                  color: palette.textPrimary,
                  fontSize: 22,
                  fontWeight: FontWeight.w900,
                ),
              ),
              const SizedBox(height: 8),
              Text(
                'This section is coming soon. Contact support for assistance.',
                style: TextStyle(color: palette.textSecondary, height: 1.4),
              ),
            ],
          ),
        ),
      ],
    );
  }
}

// ── Static content ────────────────────────────────────────────────────────────

const _termsContent = [
  ('1. Acceptance of Terms', 'By registering as a driver on the rider platform, you agree to comply with these Terms and Conditions. rider reserves the right to update these terms at any time. Continued use of the platform constitutes acceptance of any revised terms.'),
  ('2. Driver Eligibility', 'You must possess a valid driver\'s licence and all required permits for commercial transportation in your region. Your vehicle must be roadworthy, insured, and compliant with all applicable regulations.'),
  ('3. Service Obligations', 'Drivers are expected to maintain professional conduct, follow traffic laws, and provide safe transport to passengers. rider may suspend or terminate accounts for misconduct, fraud, or repeated policy violations.'),
  ('4. Earnings & Payments', 'Driver earnings are calculated per trip based on the platform\'s fare structure. Payments are processed periodically subject to completion of the minimum payout threshold and valid bank details on file.'),
  ('5. Cancellations', 'Repeated ride cancellations may affect your driver rating and eligibility for premium rides. Genuine emergencies may be reported to support for waiver consideration.'),
  ('6. Termination', 'Either party may terminate the service relationship with reasonable notice. Outstanding dues will be settled before any security deposit refund is processed.'),
  ('7. Liability', 'BEST RIDE acts solely as a technology intermediary. Drivers are responsible for their vehicles, actions, and compliance with all laws. BEST RIDE is not liable for incidents arising from driver negligence.'),
];

const _privacyContent = [
  ('Information We Collect', 'We collect personal information including your name, mobile number, email address, location data, and vehicle details. We also collect trip data, earnings history, and device information necessary to operate the platform.'),
  ('How We Use Your Data', 'Your data is used to match you with ride requests, process payments, provide customer support, improve our services, and comply with legal obligations. Location data is used only during active sessions.'),
  ('Data Sharing', 'We share your name, vehicle details, and real-time location with passengers during an active ride. We do not sell your personal data to third parties. Data may be shared with regulatory authorities if required by law.'),
  ('Data Security', 'We implement industry-standard security measures including encryption, secure servers, and access controls to protect your data. However, no system is completely immune to breaches.'),
  ('Data Retention', 'We retain your account data for the duration of your registration and for a period required by law thereafter. Trip history and payment records are retained for tax and legal compliance purposes.'),
  ('Your Rights', 'You may request access to, correction of, or deletion of your personal data by contacting support. Deletion requests will be processed subject to legal retention requirements.'),
  ('Contact', 'For privacy-related queries, contact our Data Protection team at privacy@bestride.in.'),
];

const _legalContent = [
  ('Regulatory Compliance', 'All drivers on the rider platform must comply with the Motor Vehicles Act and relevant state transport regulations. Failure to maintain valid permits and documentation may result in suspension.'),
  ('Commercial Permit', 'A valid All-India Tourist Permit (AITP) or State Contract Carriage permit is mandatory for operating commercially on the platform. Drivers are responsible for renewals and compliance.'),
  ('Insurance Requirements', 'Commercial vehicle insurance with passenger liability coverage is mandatory. Personal vehicle insurance is insufficient for commercial operation and is the driver\'s sole responsibility.'),
  ('Tax Compliance', 'Drivers are responsible for declaring earnings and filing taxes as per applicable income tax laws. rider will provide earnings statements upon request to support tax filings.'),
  ('Background Verification', 'All drivers undergo background and document verification before activation. Misrepresentation of credentials is grounds for immediate termination and potential legal action.'),
  ('Dispute Resolution', 'Disputes between drivers and the platform shall be resolved through arbitration as per the Arbitration and Conciliation Act. The jurisdiction is Hyderabad, Telangana, India.'),
];
