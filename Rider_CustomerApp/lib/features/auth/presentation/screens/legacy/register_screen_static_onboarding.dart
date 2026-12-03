// ignore_for_file: unused_element
//
// LEGACY / REFERENCE ONLY — not wired into app_router.dart, not imported anywhere.
//
// This is the pre-onboarding-service version of the registration screen: it collected
// "Ride setup" (default payment, emergency contact) and "Saved pickup places" (home/work
// address) as static, hardcoded fields directly in the registration wizard. That collection
// has been replaced by the admin-configurable onboarding flow — see
// features/auth/presentation/screens/register_screen.dart (the active screen, now just the
// core identity fields) and features/onboarding/presentation/screens/onboarding_form_screen.dart
// (the dynamic form rendering whatever schema is published for the "CUSTOMER" onboarding type,
// e.g. emergency contact + preferred language today).
//
// Kept here verbatim for reference in case any of this UI/copy needs to be resurrected.

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../../core/theme/app_theme.dart';
import '../../../../../core/widgets/app_dropdown.dart';
import '../../../../../core/widgets/app_screen_header.dart';
import '../../../../../core/widgets/phone_country_picker.dart';
import '../../../../../core/widgets/primary_button.dart';
import '../../../data/auth_repository.dart';

class LegacyRegisterScreenWithStaticOnboarding extends ConsumerStatefulWidget {
  const LegacyRegisterScreenWithStaticOnboarding({super.key});

  @override
  ConsumerState<LegacyRegisterScreenWithStaticOnboarding> createState() =>
      _LegacyRegisterScreenWithStaticOnboardingState();
}

class _LegacyRegisterScreenWithStaticOnboardingState
    extends ConsumerState<LegacyRegisterScreenWithStaticOnboarding> {
  final _formKey = GlobalKey<FormState>();
  final _name = TextEditingController();
  final _email = TextEditingController();
  final _city = TextEditingController();
  final _emergencyName = TextEditingController();
  final _home = TextEditingController();
  final _work = TextEditingController();
  final _mobilePhone = PhoneFieldController();
  final _emergencyPhoneField = PhoneFieldController();
  String _preferredPayment = 'Cash';
  bool _notificationsEnabled = true;
  bool _loading = false;
  Map<String, dynamic>? _summary;

  @override
  void dispose() {
    _name.dispose();
    _mobilePhone.dispose();
    _email.dispose();
    _city.dispose();
    _emergencyName.dispose();
    _emergencyPhoneField.dispose();
    _home.dispose();
    _work.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (!(_formKey.currentState?.validate() ?? false)) return;
    setState(() => _loading = true);
    final payload = {
      'name': _name.text.trim(),
      'mobile': _mobilePhone.e164,
      'email': _email.text.trim(),
      'city': _city.text.trim(),
      'preferredPaymentMethod': _preferredPayment,
      'emergencyContactName': _emergencyName.text.trim(),
      'emergencyContactPhone': _emergencyPhoneField.e164,
      'homeAddress': _home.text.trim(),
      'workAddress': _work.text.trim(),
      'notificationsEnabled': _notificationsEnabled,
    };

    try {
      final response = await ref.read(authRepositoryProvider).registerUser(
            name: payload['name']! as String,
            mobile: payload['mobile']! as String,
            email: payload['email']! as String,
            city: payload['city']! as String,
            preferredPaymentMethod: _preferredPayment,
            emergencyContactName: payload['emergencyContactName']! as String,
            emergencyContactPhone: payload['emergencyContactPhone']! as String,
            homeAddress: payload['homeAddress']! as String,
            workAddress: payload['workAddress']! as String,
            notificationsEnabled: _notificationsEnabled,
          );
      if (!mounted) return;
      setState(() {
        _summary = {...payload, ...response};
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      final msg = e.toString().contains('already exists')
          ? 'An account with this mobile number already exists.'
          : 'Registration failed. Please try again.';
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(msg), backgroundColor: context.palette.error),
      );
      setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final summary = _summary;
    if (summary != null) {
      return _CustomerOnboardingSuccess(
        summary: summary,
        onLogin: () => context.go('/login'),
        onEdit: () => setState(() => _summary = null),
      );
    }

    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          const AppScreenHeader(
            title: 'Create Account',
            subtitle: 'Register to start booking rides',
          ),
          Expanded(
            child: Form(
              key: _formKey,
              child: ListView(
                padding: const EdgeInsets.fromLTRB(20, 14, 20, 28),
                children: [
                  _HeroPanel(),
                  const SizedBox(height: 18),
                  _Section(
                    title: 'Profile',
                    children: [
                      _field(_name, 'Full name',
                          icon: Icons.person_outline_rounded),
                      _mobileField(),
                      _field(
                        _email,
                        'Email address',
                        icon: Icons.email_outlined,
                        keyboardType: TextInputType.emailAddress,
                        validator: _emailValidator,
                      ),
                      _field(_city, 'City',
                          icon: Icons.location_city_outlined),
                    ],
                  ),
                  const SizedBox(height: 16),
                  _Section(
                    title: 'Ride setup',
                    children: [
                      AppDropdown<String>(
                        value: _preferredPayment,
                        labelText: 'Default payment',
                        prefixIcon: Icons.payments_outlined,
                        items: const ['Cash', 'UPI', 'Card', 'Wallet'],
                        itemLabel: (item) => item,
                        onChanged: (value) {
                          if (value != null) {
                            setState(() => _preferredPayment = value);
                          }
                        },
                      ),
                      const SizedBox(height: 12),
                      _field(
                        _emergencyName,
                        'Emergency contact name',
                        icon: Icons.contact_emergency_outlined,
                        required: false,
                      ),
                      Padding(
                        padding: const EdgeInsets.only(bottom: 12),
                        child: PhoneNumberField(
                          controller: _emergencyPhoneField,
                          required: false,
                          decoration: const InputDecoration(
                            labelText: 'Emergency contact mobile',
                          ),
                        ),
                      ),
                      SwitchListTile(
                        contentPadding: EdgeInsets.zero,
                        title: Text(
                          'Ride notifications',
                          style: TextStyle(
                            color: palette.textPrimary,
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                        subtitle: Text(
                          'Booking, offers, driver and safety alerts',
                          style: TextStyle(color: palette.textSecondary),
                        ),
                        value: _notificationsEnabled,
                        onChanged: (value) =>
                            setState(() => _notificationsEnabled = value),
                      ),
                    ],
                  ),
                  const SizedBox(height: 16),
                  _Section(
                    title: 'Saved pickup places',
                    children: [
                      _field(
                        _home,
                        'Home address',
                        icon: Icons.home_outlined,
                        required: false,
                      ),
                      _field(
                        _work,
                        'Work address',
                        icon: Icons.work_outline_rounded,
                        required: false,
                      ),
                    ],
                  ),
                  const SizedBox(height: 18),
                  PrimaryButton(
                    label: 'Complete setup',
                    icon: Icons.check_circle_outline_rounded,
                    onPressed: _loading ? null : _submit,
                    isLoading: _loading,
                  ),
                  const SizedBox(height: 12),
                  TextButton(
                    onPressed: _loading ? null : () => context.go('/login'),
                    child: Text('Already have an account? Log in'),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _field(
    TextEditingController controller,
    String label, {
    required IconData icon,
    TextInputType? keyboardType,
    String? Function(String?)? validator,
    bool required = true,
  }) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 12),
      child: TextFormField(
        controller: controller,
        keyboardType: keyboardType,
        textInputAction: TextInputAction.next,
        decoration: InputDecoration(labelText: label, prefixIcon: Icon(icon)),
        validator: validator ??
            (value) {
              if (!required) return null;
              return value == null || value.trim().isEmpty ? 'Required' : null;
            },
      ),
    );
  }

  Widget _mobileField() {
    return Padding(
      padding: const EdgeInsets.only(bottom: 12),
      child: PhoneNumberField(
        controller: _mobilePhone,
        decoration: const InputDecoration(labelText: 'Mobile number'),
      ),
    );
  }

  String? _emailValidator(String? value) {
    final text = value?.trim() ?? '';
    if (text.isEmpty) return 'Required';
    final emailRegex = RegExp(r'^[\w.+\-]+@[\w\-]+\.[a-zA-Z]{2,}$');
    if (!emailRegex.hasMatch(text)) return 'Enter a valid email address';
    return null;
  }
}

class _CustomerOnboardingSuccess extends StatelessWidget {
  const _CustomerOnboardingSuccess({
    required this.summary,
    required this.onLogin,
    required this.onEdit,
  });

  final Map<String, dynamic> summary;
  final VoidCallback onLogin;
  final VoidCallback onEdit;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final status = (summary['onboardingStatus'] ?? 'READY_TO_RIDE')
        .toString()
        .replaceAll('_', ' ');
    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          _SuccessHeader(status: status),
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
                        child: Icon(Icons.verified_rounded,
                            color: AppColors.white, size: 34),
                      ),
                      const SizedBox(height: 18),
                      Text(
                        'Your rider account is ready',
                        style: TextStyle(
                          color: AppColors.white,
                          fontSize: 24,
                          fontWeight: FontWeight.w900,
                        ),
                      ),
                      const SizedBox(height: 6),
                      Text(
                        'Login with OTP, confirm pickup, choose payment, and book your first ride.',
                        style: TextStyle(
                          color: AppColors.white.withValues(alpha: 0.86),
                          fontWeight: FontWeight.w700,
                          height: 1.35,
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 18),
                _SuccessSection(
                  title: 'Profile summary',
                  children: [
                    _SummaryRow(label: 'User ID', value: _value('userId')),
                    _SummaryRow(label: 'Status', value: status),
                    _SummaryRow(label: 'Name', value: _value('name')),
                    _SummaryRow(label: 'Mobile', value: _value('mobile')),
                    _SummaryRow(label: 'Email', value: _value('email')),
                    _SummaryRow(label: 'City', value: _value('city')),
                  ],
                ),
                const SizedBox(height: 14),
                _SuccessSection(
                  title: 'Ride preferences',
                  children: [
                    _SummaryRow(
                        label: 'Payment',
                        value: _value('preferredPaymentMethod')),
                    _SummaryRow(
                        label: 'Emergency contact',
                        value: _value('emergencyContactPhone')),
                    _SummaryRow(
                        label: 'Saved places',
                        value:
                            '${summary['savedPlacesCount'] ?? _savedPlacesCount()} added'),
                    _SummaryRow(
                        label: 'Notifications',
                        value: summary['notificationsEnabled'] == false
                            ? 'Off'
                            : 'On'),
                  ],
                ),
                const SizedBox(height: 14),
                _NextStepsCard(),
                const SizedBox(height: 18),
                FilledButton.icon(
                  onPressed: onLogin,
                  icon: Icon(Icons.login_rounded),
                  label: Text('Login with OTP'),
                ),
                const SizedBox(height: 10),
                OutlinedButton.icon(
                  onPressed: onEdit,
                  icon: Icon(Icons.edit_outlined),
                  label: Text('Edit setup details'),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  String _value(String key) {
    final value = summary[key]?.toString().trim();
    return value == null || value.isEmpty ? '-' : value;
  }

  int _savedPlacesCount() {
    return ['homeAddress', 'workAddress', 'stationAddress']
        .where((key) =>
            (summary[key]?.toString().trim().isNotEmpty ?? false))
        .length;
  }
}

class _SuccessHeader extends StatelessWidget {
  const _SuccessHeader({required this.status});

  final String status;

  @override
  Widget build(BuildContext context) {
    return Container(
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
                child: Icon(Icons.check_circle_rounded,
                    color: AppColors.white, size: 20),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Text(
                      'Account Ready',
                      style: TextStyle(
                        color: AppColors.white,
                        fontSize: 16,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    Text(
                      status,
                      style: TextStyle(
                        color: AppColors.white.withValues(alpha: 0.75),
                        fontSize: 11,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _HeroPanel extends StatelessWidget {
  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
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
            child: Icon(Icons.local_taxi_rounded, color: AppColors.white),
          ),
          const SizedBox(width: 14),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Set up your ride profile',
                  style: TextStyle(
                    color: AppColors.white,
                    fontSize: 18,
                    fontWeight: FontWeight.w900,
                  ),
                ),
                const SizedBox(height: 4),
                Text(
                  'Save payment, emergency contact and common pickup points before your first trip.',
                  style: TextStyle(
                    color: AppColors.white.withValues(alpha: 0.82),
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _Section extends StatelessWidget {
  const _Section({required this.title, required this.children});

  final String title;
  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            title,
            style: TextStyle(
              color: palette.textPrimary,
              fontWeight: FontWeight.w900,
              fontSize: 16,
            ),
          ),
          const SizedBox(height: 12),
          ...children,
        ],
      ),
    );
  }
}

class _SuccessSection extends StatelessWidget {
  const _SuccessSection({required this.title, required this.children});

  final String title;
  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            title,
            style: TextStyle(
              color: palette.textPrimary,
              fontWeight: FontWeight.w900,
              fontSize: 16,
            ),
          ),
          const SizedBox(height: 12),
          for (var i = 0; i < children.length; i++) ...[
            children[i],
            if (i != children.length - 1)
              Divider(height: 18, color: palette.border),
          ],
        ],
      ),
    );
  }
}

class _SummaryRow extends StatelessWidget {
  const _SummaryRow({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Row(
      children: [
        Expanded(
          child: Text(
            label,
            style: TextStyle(
              color: palette.textSecondary,
              fontWeight: FontWeight.w700,
            ),
          ),
        ),
        const SizedBox(width: 12),
        Flexible(
          child: Text(
            value,
            textAlign: TextAlign.right,
            maxLines: 2,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(
              color: palette.textPrimary,
              fontWeight: FontWeight.w900,
            ),
          ),
        ),
      ],
    );
  }
}

class _NextStepsCard extends StatelessWidget {
  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: palette.primarySoft,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: palette.primary.withValues(alpha: 0.20)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'Next steps',
            style: TextStyle(
              color: palette.primaryDark,
              fontWeight: FontWeight.w900,
              fontSize: 16,
            ),
          ),
          const SizedBox(height: 12),
          const _StepLine(
            icon: Icons.password_rounded,
            title: 'Login securely',
            subtitle:
                'Use OTP verification with your registered mobile and email.',
          ),
          const SizedBox(height: 10),
          const _StepLine(
            icon: Icons.location_on_rounded,
            title: 'Confirm pickup',
            subtitle:
                'Use saved places or your current location on the booking flow.',
          ),
          const SizedBox(height: 10),
          const _StepLine(
            icon: Icons.local_taxi_rounded,
            title: 'Book your first ride',
            subtitle:
                'Choose vehicle type, review fare, and track driver live.',
          ),
        ],
      ),
    );
  }
}

class _StepLine extends StatelessWidget {
  const _StepLine({
    required this.icon,
    required this.title,
    required this.subtitle,
  });

  final IconData icon;
  final String title;
  final String subtitle;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Icon(icon, color: palette.primary, size: 22),
        const SizedBox(width: 10),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                title,
                style: TextStyle(
                  color: palette.textPrimary,
                  fontWeight: FontWeight.w900,
                ),
              ),
              const SizedBox(height: 2),
              Text(
                subtitle,
                style: TextStyle(
                  color: palette.textSecondary,
                  fontSize: 12,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}
