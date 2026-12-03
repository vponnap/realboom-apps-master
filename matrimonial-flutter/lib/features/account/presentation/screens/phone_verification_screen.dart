import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:pinput/pinput.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../core/widgets/primary_button.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../providers/account_controller.dart';

class PhoneVerificationScreen extends ConsumerStatefulWidget {
  const PhoneVerificationScreen({super.key});

  @override
  ConsumerState<PhoneVerificationScreen> createState() =>
      _PhoneVerificationScreenState();
}

class _PhoneVerificationScreenState
    extends ConsumerState<PhoneVerificationScreen> {
  final _phoneController = TextEditingController();
  final _codeController = TextEditingController();
  bool _otpSent = false;

  @override
  void dispose() {
    _phoneController.dispose();
    _codeController.dispose();
    super.dispose();
  }

  Future<void> _sendOtp() async {
    final l10n = AppLocalizations.of(context);
    final phone = _phoneController.text.trim();
    if (phone.isEmpty) return;
    final ok = await ref
        .read(phoneVerificationControllerProvider.notifier)
        .sendOtp(phone);
    if (!mounted) return;
    if (ok) {
      setState(() => _otpSent = true);
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text(l10n.phoneVerifyCodeSent)));
    } else {
      final error = ref.read(phoneVerificationControllerProvider).error;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            error != null
                ? friendlyErrorMessage(error)
                : l10n.phoneVerifySendFailed,
          ),
        ),
      );
    }
  }

  Future<void> _verifyOtp() async {
    final l10n = AppLocalizations.of(context);
    final code = _codeController.text.trim();
    if (code.isEmpty) return;
    final ok = await ref
        .read(phoneVerificationControllerProvider.notifier)
        .verifyOtp(code);
    if (!mounted) return;
    if (ok) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(l10n.phoneVerifySuccess)),
      );
      Navigator.of(context).maybePop();
    } else {
      final error = ref.read(phoneVerificationControllerProvider).error;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            error != null
                ? friendlyErrorMessage(error)
                : l10n.phoneVerifyInvalidCode,
          ),
        ),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final state = ref.watch(phoneVerificationControllerProvider);

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(
        title: l10n.settingsVerifyPhone,
        showBackButton: true,
      ),
      body: ListView(
        padding: const EdgeInsets.all(20),
        children: [
          Container(
            padding: const EdgeInsets.all(18),
            decoration: BoxDecoration(
              color: palette.card,
              borderRadius: BorderRadius.circular(20),
              border: Border.all(color: palette.border),
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Text(
                  l10n.phoneVerifyExplanation,
                  style: AppTypography.relaxed(
                    TextStyle(color: palette.textSecondary),
                  ),
                ),
                const SizedBox(height: 18),
                TextField(
                  controller: _phoneController,
                  keyboardType: TextInputType.phone,
                  enabled: !_otpSent,
                  decoration: InputDecoration(
                    labelText: l10n.phoneVerifyPhoneNumber,
                    hintText: '+91XXXXXXXXXX',
                  ),
                ),
                const SizedBox(height: 16),
                if (!_otpSent)
                  PrimaryButton(
                    label: l10n.phoneVerifySendCode,
                    icon: PhosphorIconsBold.chatText,
                    loading: state.isLoading,
                    onPressed: _sendOtp,
                  )
                else ...[
                  Center(child: Pinput(length: 6, controller: _codeController)),
                  const SizedBox(height: 16),
                  PrimaryButton(
                    label: l10n.loginVerify,
                    icon: PhosphorIconsBold.checkCircle,
                    loading: state.isLoading,
                    onPressed: _verifyOtp,
                  ),
                  const SizedBox(height: 8),
                  TextButton(
                    onPressed: state.isLoading
                        ? null
                        : () => setState(() => _otpSent = false),
                    child: Text(l10n.phoneVerifyChangeNumber),
                  ),
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }
}
