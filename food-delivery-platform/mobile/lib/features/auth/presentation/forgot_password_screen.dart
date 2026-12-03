import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/providers.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/widgets/app_button.dart';
import '../data/auth_repository.dart';

class ForgotPasswordScreen extends ConsumerStatefulWidget {
  const ForgotPasswordScreen({super.key});

  @override
  ConsumerState<ForgotPasswordScreen> createState() =>
      _ForgotPasswordScreenState();
}

class _ForgotPasswordScreenState extends ConsumerState<ForgotPasswordScreen> {
  final destination = TextEditingController();
  final otp = TextEditingController();
  final password = TextEditingController();
  int step = 0;
  bool loading = false;
  String? verificationToken;

  AuthRepository get repository => AuthRepository(
    ref.read(apiClientProvider),
    ref.read(tokenStorageProvider),
  );

  Future<void> next() async {
    setState(() => loading = true);
    try {
      if (step == 0) {
        await repository.requestPasswordOtp(destination.text.trim());
      } else if (step == 1) {
        verificationToken = await repository.verifyPasswordOtp(
          destination.text.trim(),
          otp.text.trim(),
        );
      } else {
        await repository.resetPassword(
          destination.text.trim(),
          verificationToken!,
          password.text,
        );
        if (mounted) Navigator.pop(context);
        return;
      }
      if (mounted) setState(() => step++);
    } catch (error) {
      if (mounted)
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text('$error')));
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  @override
  void dispose() {
    destination.dispose();
    otp.dispose();
    password.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Recover account')),
    body: ListView(
      padding: const EdgeInsets.all(AppSpacing.xxl),
      children: [
        Text(switch (step) {
          0 => 'Enter your registered email or mobile number.',
          1 => 'Enter the one-time code sent to you.',
          _ => 'Choose a new password.',
        }, style: Theme.of(context).textTheme.titleMedium),
        const SizedBox(height: AppSpacing.sm),
        Text(
          'Step ${step + 1} of 3',
          style: Theme.of(
            context,
          ).textTheme.bodyMedium?.copyWith(color: AppColors.textSecondary),
        ),
        const SizedBox(height: AppSpacing.xl),
        if (step == 0)
          TextField(
            controller: destination,
            decoration: const InputDecoration(labelText: 'Email or mobile'),
          ),
        if (step == 1)
          TextField(
            controller: otp,
            keyboardType: TextInputType.number,
            decoration: const InputDecoration(labelText: 'OTP'),
          ),
        if (step == 2)
          TextField(
            controller: password,
            obscureText: true,
            decoration: const InputDecoration(labelText: 'New password'),
          ),
        const SizedBox(height: AppSpacing.xl),
        AppButton(
          label: step == 2 ? 'Reset password' : 'Continue',
          loading: loading,
          onPressed: next,
        ),
      ],
    ),
  );
}
