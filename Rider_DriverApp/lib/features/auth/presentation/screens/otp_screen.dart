import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:pinput/pinput.dart';

import '../../../../core/theme/app_theme.dart';
import '../../data/auth_repository.dart';
import '../../providers/auth_provider.dart';
import '../auth_constants.dart';

class OtpScreen extends ConsumerStatefulWidget {
  const OtpScreen({super.key, this.phone, this.email});
  final String? phone;
  final String? email;

  @override
  ConsumerState<OtpScreen> createState() => _OtpScreenState();
}

class _OtpScreenState extends ConsumerState<OtpScreen> {
  final _otp = TextEditingController();
  Timer? _timer;
  int _seconds = 30;

  @override
  void initState() {
    super.initState();
    _startTimer();
  }

  @override
  void dispose() {
    _timer?.cancel();
    _otp.dispose();
    super.dispose();
  }

  void _startTimer() {
    _timer?.cancel();
    setState(() => _seconds = 30);
    _timer = Timer.periodic(const Duration(seconds: 1), (t) {
      if (!mounted || _seconds == 0) {
        t.cancel();
        return;
      }
      setState(() => _seconds--);
    });
  }

  /// True from the first verify call until it fails; a success leaves the screen, so a second call never goes out.
  /// The 6th digit (auto-submit), the button and autofill can all fire: only one verify is ever in flight, because
  /// the code is single-use and a second call would answer "Invalid or expired OTP" after the first signed in.
  bool _verifying = false;

  Future<void> _verify() async {
    if (_otp.text.length != 6 || _verifying) return;
    setState(() => _verifying = true);
    var succeeded = false;
    try {
      final notifier = ref.read(authStateProvider.notifier);
      if (widget.email != null) {
        await notifier.verifyEmailOtp(widget.email!, _otp.text);
      } else {
        final phone = widget.phone ?? ref.read(authStateProvider).phone;
        if (phone == null) return;
        await notifier.verifyOtp(phone, _otp.text);
      }
      succeeded = true;
      if (!mounted) return;
      context.go('/dashboard');
    } catch (_) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(ref.read(authStateProvider).error ?? 'Invalid OTP'),
          backgroundColor: AppColors.error,
        ),
      );
    } finally {
      if (!succeeded && mounted) setState(() => _verifying = false);
    }
  }

  Future<void> _resend() async {
    final notifier = ref.read(authStateProvider.notifier);
    if (widget.email != null) {
      await notifier.sendEmailOtp(widget.email!);
    } else {
      final phone = widget.phone ?? ref.read(authStateProvider).phone;
      if (phone == null) return;
      await notifier.sendOtp(phone);
    }
    _otp.clear();
    _startTimer();
  }

  @override
  Widget build(BuildContext context) {
    final authState = ref.watch(authStateProvider);
    final loading = authState.isLoading;
    final maskedEmail = authState.maskedEmail;
    final palette = context.palette;
    final size = MediaQuery.of(context).size;

    final pinTheme = PinTheme(
      width: 50,
      height: 56,
      textStyle: TextStyle(
        fontSize: 22,
        fontWeight: FontWeight.w700,
        color: palette.textPrimary,
      ),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: palette.border),
      ),
    );

    return Scaffold(
      // See login_screen.dart's resizeToAvoidBottomInset comment — avoids
      // a Flutter-web engine assertion on keyboard-driven resize.
      resizeToAvoidBottomInset: false,
      backgroundColor: palette.primaryDark,
      body: Column(
        children: [
          // ── Gradient header ─────────────────────────────────────────
          SizedBox(
            height: size.height * 0.38,
            child: Stack(
              children: [
                Container(
                  decoration: BoxDecoration(
                    gradient: LinearGradient(
                      colors: [palette.primaryDark, palette.primary],
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                    ),
                  ),
                ),
                Positioned(top: -50, right: -50, child: _Circle(200, 0.06)),
                Positioned(bottom: 20, left: -30, child: _Circle(120, 0.04)),
                SafeArea(
                  bottom: false,
                  child: Padding(
                    padding: const EdgeInsets.fromLTRB(24, 16, 24, 0),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Container(
                          width: 38,
                          height: 38,
                          decoration: BoxDecoration(
                            color: Colors.white.withValues(alpha: 0.15),
                            shape: BoxShape.circle,
                          ),
                          child: IconButton(
                            padding: EdgeInsets.zero,
                            icon: const Icon(Icons.arrow_back_rounded,
                                color: Colors.white, size: 18),
                            onPressed: () => context.go('/login'),
                          ),
                        ),
                        const Spacer(),
                        Container(
                          width: 56,
                          height: 56,
                          decoration: BoxDecoration(
                            gradient: LinearGradient(
                              colors: [palette.primary, palette.primaryDark],
                            ),
                            borderRadius: BorderRadius.circular(16),
                          ),
                          child: const Icon(Icons.lock_rounded,
                              color: Colors.white, size: 28),
                        ),
                        const SizedBox(height: 14),
                        const Text(
                          'OTP Verification',
                          style: TextStyle(
                            color: Colors.white,
                            fontSize: 26,
                            fontWeight: FontWeight.w900,
                          ),
                        ),
                        const SizedBox(height: 6),
                        Text(
                          widget.email != null
                              ? 'Enter the 6-digit code sent to ${widget.email}'
                              : maskedEmail != null
                                  ? 'Enter the 6-digit code sent to $maskedEmail'
                                  : 'Enter the 6-digit code sent to your registered phone',
                          style: TextStyle(
                            color: Colors.white.withValues(alpha: 0.70),
                            fontSize: 13,
                            height: 1.5,
                          ),
                        ),
                        const SizedBox(height: 22),
                      ],
                    ),
                  ),
                ),
              ],
            ),
          ),

          // ── Card body ────────────────────────────────────────────────
          Expanded(
            child: Container(
              decoration: BoxDecoration(
                color: context.palette.backgroundSoft,
                borderRadius:
                    const BorderRadius.vertical(top: Radius.circular(28)),
              ),
              child: SingleChildScrollView(
                padding: const EdgeInsets.fromLTRB(24, 32, 24, 24),
                child: Column(
                  children: [
                    if (kMockAuth) ...[
                      Container(
                        padding: const EdgeInsets.symmetric(
                            horizontal: 14, vertical: 10),
                        decoration: BoxDecoration(
                          color: AppColors.warning.withValues(alpha: 0.12),
                          borderRadius: BorderRadius.circular(10),
                          border: Border.all(
                              color: AppColors.warning.withValues(alpha: 0.35)),
                        ),
                        child:  Row(
                          children: [
                            Icon(Icons.info_outline,
                                size: 16, color: AppColors.warning),
                            SizedBox(width: 8),
                            Expanded(
                              child: Text(
                                'Mock mode — enter any 6 digits to continue',
                                style: TextStyle(
                                    color: AppColors.warning,
                                    fontSize: 12,
                                    fontWeight: FontWeight.w600),
                              ),
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(height: 20),
                    ],

                    Pinput(
                      controller: _otp,
                      length: 6,
                      keyboardType: TextInputType.number,
                      autofillHints: const [AutofillHints.oneTimeCode],
                      defaultPinTheme: pinTheme,
                      focusedPinTheme: pinTheme.copyWith(
                        decoration: pinTheme.decoration!.copyWith(
                          border:
                              Border.all(color: palette.primary, width: 2),
                        ),
                      ),
                      submittedPinTheme: pinTheme.copyWith(
                        decoration: pinTheme.decoration!.copyWith(
                          color: palette.primary.withValues(alpha: 0.08),
                          border: Border.all(color: palette.primary),
                        ),
                      ),
                      onCompleted: (_) => _verify(),
                    ),

                    const SizedBox(height: 32),

                    SizedBox(
                      width: double.infinity,
                      child: FilledButton(
                        key: const ValueKey(OtpScreenKeys.verifyButton),
                        onPressed: loading || _verifying ? null : _verify,
                        style: FilledButton.styleFrom(
                          backgroundColor: palette.primary,
                          minimumSize: const Size.fromHeight(52),
                          shape: RoundedRectangleBorder(
                            borderRadius: BorderRadius.circular(14),
                          ),
                        ),
                        child: loading || _verifying
                            ? const SizedBox(
                                width: 22,
                                height: 22,
                                child: CircularProgressIndicator(
                                    strokeWidth: 2.5, color: Colors.white),
                              )
                            : const Text(
                                'Verify & Continue',
                                style: TextStyle(
                                  fontSize: 16,
                                  fontWeight: FontWeight.w800,
                                  color: Colors.white,
                                ),
                              ),
                      ),
                    ),

                    const SizedBox(height: 20),

                    Row(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: [
                        Text(
                          _seconds > 0
                              ? 'Resend OTP in '
                              : "Didn't receive the code? ",
                          style: TextStyle(
                            color: palette.textSecondary,
                            fontSize: 14,
                          ),
                        ),
                        if (_seconds > 0)
                          Text(
                            '${_seconds}s',
                            style: TextStyle(
                              color: palette.primary,
                              fontSize: 14,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                        if (_seconds == 0)
                          GestureDetector(
                            onTap: loading ? null : _resend,
                            child: Text(
                              'Resend OTP',
                              style: TextStyle(
                                color: palette.primary,
                                fontSize: 14,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ),
                      ],
                    ),
                  ],
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _Circle extends StatelessWidget {
  const _Circle(this.size, this.opacity);
  final double size;
  final double opacity;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: size,
      height: size,
      decoration: BoxDecoration(
        shape: BoxShape.circle,
        color: Colors.white.withValues(alpha: opacity),
      ),
    );
  }
}
