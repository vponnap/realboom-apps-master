import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:pinput/pinput.dart';

import '../../../../core/config/app_config.dart';
import '../../../../core/phone_numbers.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_loading.dart';
import '../../providers/auth_provider.dart';

class OtpScreen extends ConsumerStatefulWidget {
  const OtpScreen({super.key});

  @override
  ConsumerState<OtpScreen> createState() => _OtpScreenState();
}

class _OtpScreenState extends ConsumerState<OtpScreen> {
  final _otpController = TextEditingController();
  Timer? _timer;
  String _phone = '';
  bool _isEmail = false;
  bool _phoneResolved = false;
  int _seconds = 60;

  @override
  void initState() {
    super.initState();
    _startTimer();
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_phoneResolved) return;
    final extra = GoRouterState.of(context).extra;
    if (extra is Map) {
      _isEmail = extra['type'] == 'email';
      _phone = extra['value']?.toString() ?? '';
    } else {
      _phone = extra is String ? extra : '';
    }
    _phoneResolved = true;
  }

  @override
  void dispose() {
    _timer?.cancel();
    _otpController.dispose();
    super.dispose();
  }

  void _startTimer() {
    _timer?.cancel();
    _seconds = 60;
    _timer = Timer.periodic(const Duration(seconds: 1), (timer) {
      if (!mounted || _seconds == 0) {
        timer.cancel();
        return;
      }
      setState(() => _seconds--);
    });
  }

  Future<void> _verify() async {
    final otp = _otpController.text.trim();
    if (otp.length != 6) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Enter the 6-digit OTP')),
      );
      return;
    }

    try {
      if (_isEmail) {
        await ref.read(authStateProvider.notifier).verifyEmailOtp(_phone, otp);
      } else {
        await ref.read(authStateProvider.notifier).verifyOtp(_phone, otp);
      }
      if (!mounted) return;
      context.go('/home');
    } catch (_) {
      if (!mounted) return;
      final message =
          ref.read(authStateProvider).error ?? 'OTP verification failed';
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(message),
          backgroundColor: context.palette.error,
        ),
      );
    }
  }

  Future<void> _resend() async {
    if (_seconds > 0) return;
    try {
      if (_isEmail) {
        await ref.read(authStateProvider.notifier).sendEmailOtp(_phone);
      } else {
        await ref.read(authStateProvider.notifier).sendOtp(_phone);
      }
      if (!mounted) return;
      _otpController.clear();
      setState(_startTimer);
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('OTP resent successfully')),
      );
    } catch (_) {
      if (!mounted) return;
      final message =
          ref.read(authStateProvider).error ?? 'Failed to resend OTP';
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(message),
          backgroundColor: context.palette.error,
        ),
      );
    }
  }

  String get _maskedPhone {
    if (_phone.length <= 4) return _phone;
    if (!_isEmail && _phone.startsWith('+')) {
      // Keep the country code whole, whatever its length (+1, +91, +971).
      final parts = PhoneNumbers.split(_phone);
      if (parts != null && parts.national.length > 3) {
        final n = parts.national;
        return '${parts.country.code} ••••• ${n.substring(n.length - 3)}';
      }
    }
    return '${_phone.substring(0, 3)} ••••• ${_phone.substring(_phone.length - 3)}';
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final authState = ref.watch(authStateProvider);
    final maskedEmail = authState.maskedEmail;
    final pinTheme = PinTheme(
      width: 50,
      height: 56,
      textStyle: Theme.of(context).textTheme.titleLarge?.copyWith(
            color: palette.primaryDark,
          ),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: palette.border),
      ),
    );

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
                  onPressed: () => context.go('/login'),
                  style: IconButton.styleFrom(
                    backgroundColor: palette.card,
                    side: BorderSide(color: palette.border),
                  ),
                  icon: Icon(Icons.arrow_back_rounded),
                ),
              ),
              const SizedBox(height: 26),
              Container(
                width: 76,
                height: 76,
                alignment: Alignment.center,
                decoration: BoxDecoration(
                  color: palette.primarySoft,
                  shape: BoxShape.circle,
                ),
                child: Icon(
                  Icons.mark_email_read_rounded,
                  size: 36,
                  color: palette.primary,
                ),
              ),
              const SizedBox(height: 22),
              Text(
                _isEmail ? 'Verify your email' : 'Verify your mobile',
                textAlign: TextAlign.center,
                style: Theme.of(context).textTheme.headlineSmall,
              ),
              const SizedBox(height: 10),
              Text(
                maskedEmail != null
                    ? 'Enter the 6-digit code sent to $maskedEmail'
                    : 'Enter the 6-digit code sent to $_maskedPhone',
                textAlign: TextAlign.center,
                style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                      color: palette.textSecondary,
                    ),
              ),
              const SizedBox(height: 32),
              Container(
                padding: const EdgeInsets.fromLTRB(20, 24, 20, 22),
                decoration: BoxDecoration(
                  color: palette.card,
                  borderRadius: BorderRadius.circular(22),
                  border: Border.all(color: palette.border),
                  boxShadow: [
                    BoxShadow(
                      color: AppColors.black.withValues(alpha: 0.04),
                      blurRadius: 20,
                      offset: const Offset(0, 8),
                    ),
                  ],
                ),
                child: Column(
                  children: [
                    if (AppConfig.mockAuth) ...[
                      Container(
                        padding: const EdgeInsets.all(12),
                        decoration: BoxDecoration(
                          color: palette.secondarySoft,
                          borderRadius: BorderRadius.circular(14),
                        ),
                        child: Row(
                          children: [
                            Icon(
                              Icons.info_outline_rounded,
                              size: 18,
                              color: palette.secondary,
                            ),
                            const SizedBox(width: 9),
                            Expanded(
                              child: Text(
                                'Demo mode: enter any 6 digits',
                                style: Theme.of(context)
                                    .textTheme
                                    .bodySmall
                                    ?.copyWith(
                                      color: palette.textSecondary,
                                      fontWeight: FontWeight.w600,
                                    ),
                              ),
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(height: 22),
                    ],
                    Pinput(
                      controller: _otpController,
                      length: 6,
                      keyboardType: TextInputType.number,
                      autofillHints: const [AutofillHints.oneTimeCode],
                      defaultPinTheme: pinTheme,
                      focusedPinTheme: pinTheme.copyWith(
                        decoration: pinTheme.decoration!.copyWith(
                          border: Border.all(
                            color: palette.primary,
                            width: 1.8,
                          ),
                        ),
                      ),
                      submittedPinTheme: pinTheme.copyWith(
                        decoration: pinTheme.decoration!.copyWith(
                          color: palette.primarySoft,
                          border: Border.all(color: palette.primary),
                        ),
                      ),
                      onCompleted: (_) => _verify(),
                    ),
                    const SizedBox(height: 28),
                    SizedBox(
                      width: double.infinity,
                      child: FilledButton(
                        onPressed: authState.isLoading ? null : _verify,
                        child: authState.isLoading
                            ? const AnimatedCarLoader(
                                compact: true,
                                onPrimary: true,
                              )
                            : Text('Verify & Continue'),
                      ),
                    ),
                    const SizedBox(height: 18),
                    TextButton(
                      onPressed:
                          _seconds == 0 && !authState.isLoading ? _resend : null,
                      child: Text(
                        _seconds > 0
                            ? 'Resend OTP in ${_seconds}s'
                            : 'Resend OTP',
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 24),
              Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  Icon(
                    Icons.verified_user_outlined,
                    size: 17,
                    color: palette.success,
                  ),
                  const SizedBox(width: 7),
                  Text(
                    'Your verification is encrypted and secure',
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                          color: palette.textSecondary,
                        ),
                  ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}
