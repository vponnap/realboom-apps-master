import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_pin_input.dart';
import '../../../../core/widgets/primary_button.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../domain/auth_models.dart';
import '../../providers/login_controller.dart';

/// Step two of sign-in: the 6-digit code sent by SMS. An account that has an
/// authenticator enrolled gets a second prompt for that code (the same OTP is
/// resubmitted with it). On success the session provider flips and the router
/// redirects into the app.
class OtpScreen extends ConsumerStatefulWidget {
  const OtpScreen({super.key, required this.target});

  /// Where the code was sent: a mobile number or an email address.
  final OtpTarget target;

  @override
  ConsumerState<OtpScreen> createState() => _OtpScreenState();
}

class _OtpScreenState extends ConsumerState<OtpScreen> {
  static const _resendSeconds = 60;

  final _otpController = TextEditingController();
  final _totpController = TextEditingController();
  Timer? _timer;
  int _seconds = _resendSeconds;

  @override
  void initState() {
    super.initState();
    _startTimer();
  }

  @override
  void dispose() {
    _timer?.cancel();
    _otpController.dispose();
    _totpController.dispose();
    super.dispose();
  }

  void _startTimer() {
    _timer?.cancel();
    _seconds = _resendSeconds;
    _timer = Timer.periodic(const Duration(seconds: 1), (timer) {
      if (!mounted || _seconds == 0) {
        timer.cancel();
        return;
      }
      setState(() => _seconds--);
    });
  }

  Future<void> _verify() async {
    final l10n = AppLocalizations.of(context);
    final needsTotp = ref.read(loginControllerProvider).needsTotp;
    final otp = _otpController.text.trim();
    final totp = _totpController.text.trim();
    if (otp.length != 6 || (needsTotp && totp.length != 6)) {
      ScaffoldMessenger.of(context)
          .showSnackBar(SnackBar(content: Text(l10n.otpEnterCodeError)));
      return;
    }
    // On success the router redirects away (session flipped), so there is
    // nothing to navigate to here.
    await ref
        .read(loginControllerProvider.notifier)
        .verifyOtp(
          channel: widget.target.channel,
          destination: widget.target.value,
          otp: otp,
          totpCode: needsTotp ? totp : null,
        );
  }

  Future<void> _resend() async {
    if (_seconds > 0) return;
    final l10n = AppLocalizations.of(context);
    final sent = await ref
        .read(loginControllerProvider.notifier)
        .sendOtp(widget.target.channel, widget.target.value);
    if (!mounted || !sent) return;
    _otpController.clear();
    _totpController.clear();
    setState(_startTimer);
    ScaffoldMessenger.of(context)
        .showSnackBar(SnackBar(content: Text(l10n.otpResent)));
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final formState = ref.watch(loginControllerProvider);

    return Scaffold(
      backgroundColor: palette.background,
      body: SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.fromLTRB(24, 18, 24, 28),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Align(
                alignment: Alignment.centerLeft,
                child: IconButton(
                  onPressed: () {
                    ref.read(loginControllerProvider.notifier).reset();
                    context.go(
                      widget.target.channel == SignInChannel.email
                          ? '/email-login'
                          : '/login',
                    );
                  },
                  icon: const Icon(PhosphorIconsBold.arrowLeft),
                ),
              ),
              const SizedBox(height: 16),
              Icon(
                PhosphorIconsBold.chatCircleDots,
                size: 56,
                color: palette.kumkum,
              ),
              const SizedBox(height: 20),
              Text(
                formState.needsTotp
                    ? l10n.loginEnter2faTitle
                    : widget.target.channel == SignInChannel.email
                    ? l10n.otpVerifyEmailTitle
                    : l10n.otpVerifyTitle,
                textAlign: TextAlign.center,
                style: Theme.of(context).textTheme.headlineSmall,
              ),
              const SizedBox(height: 10),
              Text(
                formState.needsTotp
                    ? l10n.loginEnter2faSubtitle
                    : l10n.otpSentTo(
                        formState.maskedDestination ??
                            (widget.target.channel == SignInChannel.phone
                                ? '+91 ${widget.target.value}'
                                : widget.target.value),
                      ),
                textAlign: TextAlign.center,
                style: Theme.of(context).textTheme.bodyMedium
                    ?.copyWith(color: palette.textSecondary),
              ),
              const SizedBox(height: 28),
              Center(
                child: AppPinInput(
                  controller: _otpController,
                  length: 6,
                  autofocus: !formState.needsTotp,
                  onCompleted: (_) {
                    if (!formState.needsTotp) _verify();
                  },
                ),
              ),
              if (formState.needsTotp) ...[
                const SizedBox(height: 20),
                Center(
                  child: AppPinInput(
                    controller: _totpController,
                    length: 6,
                    autofocus: true,
                    onCompleted: (_) => _verify(),
                  ),
                ),
              ],
              if (formState.errorMessage != null) ...[
                const SizedBox(height: 14),
                Text(
                  formState.errorMessage!,
                  textAlign: TextAlign.center,
                  style: TextStyle(color: palette.error),
                ),
              ],
              const SizedBox(height: 24),
              PrimaryButton(
                label: l10n.otpVerifyButton,
                loading: formState.loading,
                onPressed: _verify,
              ),
              const SizedBox(height: 12),
              TextButton(
                onPressed: _seconds == 0 && !formState.loading ? _resend : null,
                child: Text(
                  _seconds > 0 ? l10n.otpResendIn(_seconds) : l10n.otpResend,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
