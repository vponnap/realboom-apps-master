import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:pinput/pinput.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/common_buttons.dart';
import '../../../auth/data/auth_repository.dart';

/// Lets an already-signed-in driver verify an email address from their
/// profile, using the same OTP endpoints the app already exercises for
/// email-based login (`sendEmailOtp`/`verifyEmailOtp`). Deliberately calls
/// [authRepositoryProvider] directly rather than [authStateProvider]'s
/// notifier methods — those mutate the driver's session (token/driverId) for
/// the login flow, which would be wrong here since the driver is already
/// logged in and just confirming an email address.
class EmailVerificationScreen extends ConsumerStatefulWidget {
  const EmailVerificationScreen({super.key});

  @override
  ConsumerState<EmailVerificationScreen> createState() => _EmailVerificationScreenState();
}

enum _Stage { enterEmail, enterOtp, verified }

class _EmailVerificationScreenState extends ConsumerState<EmailVerificationScreen> {
  final _email = TextEditingController();
  final _otp = TextEditingController();
  static final _emailRegex = RegExp(r'^[\w\.\+\-]+@[\w\-]+\.[a-zA-Z]{2,}$');

  _Stage _stage = _Stage.enterEmail;
  bool _loading = false;
  String? _error;
  Timer? _resendTimer;
  int _resendSeconds = 0;

  @override
  void dispose() {
    _resendTimer?.cancel();
    _email.dispose();
    _otp.dispose();
    super.dispose();
  }

  void _startResendTimer() {
    _resendTimer?.cancel();
    setState(() => _resendSeconds = 30);
    _resendTimer = Timer.periodic(const Duration(seconds: 1), (t) {
      if (!mounted || _resendSeconds <= 1) {
        t.cancel();
        if (mounted) setState(() => _resendSeconds = 0);
        return;
      }
      setState(() => _resendSeconds--);
    });
  }

  Future<void> _sendOtp() async {
    final email = _email.text.trim();
    if (!_emailRegex.hasMatch(email)) {
      setState(() => _error = 'Enter a valid email address');
      return;
    }
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      await ref.read(authRepositoryProvider).sendEmailOtp(email);
      if (!mounted) return;
      _startResendTimer();
      setState(() {
        _stage = _Stage.enterOtp;
        _loading = false;
      });
    } catch (error) {
      if (!mounted) return;
      setState(() {
        _loading = false;
        _error = error.toString().replaceFirst('Exception: ', '');
      });
    }
  }

  Future<void> _verifyOtp() async {
    if (_otp.text.trim().length != 6) {
      setState(() => _error = 'Enter the 6 digit code');
      return;
    }
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      await ref.read(authRepositoryProvider).verifyEmailOtp(_email.text.trim(), _otp.text.trim());
      if (!mounted) return;
      setState(() {
        _stage = _Stage.verified;
        _loading = false;
      });
    } catch (error) {
      if (!mounted) return;
      setState(() {
        _loading = false;
        _error = error.toString().replaceFirst('Exception: ', '');
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      // See login_screen.dart's resizeToAvoidBottomInset comment — avoids
      // a Flutter-web engine assertion on keyboard-driven resize.
      resizeToAvoidBottomInset: false,
      backgroundColor: palette.background,
      appBar: AppBar(
        title: const Text('Verify Email'),
        backgroundColor: palette.background,
        foregroundColor: palette.textPrimary,
        elevation: 0,
      ),
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(20, 24, 20, 24),
          child: AnimatedSwitcher(
            duration: const Duration(milliseconds: 280),
            transitionBuilder: (child, animation) => FadeTransition(
              opacity: animation,
              child: SlideTransition(
                position: Tween<Offset>(begin: const Offset(0, 0.04), end: Offset.zero).animate(animation),
                child: child,
              ),
            ),
            child: switch (_stage) {
              _Stage.enterEmail => _EmailForm(
                  key: const ValueKey('email'),
                  controller: _email,
                  loading: _loading,
                  error: _error,
                  onContinue: _sendOtp,
                ),
              _Stage.enterOtp => _OtpForm(
                  key: const ValueKey('otp'),
                  controller: _otp,
                  loading: _loading,
                  error: _error,
                  email: _email.text.trim(),
                  resendSeconds: _resendSeconds,
                  onVerify: _verifyOtp,
                  onResend: _sendOtp,
                ),
              _Stage.verified => _VerifiedState(key: const ValueKey('done'), email: _email.text.trim()),
            },
          ),
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Shared pieces
// ─────────────────────────────────────────────────────────────────────────────

class _StepIconBadge extends StatelessWidget {
  const _StepIconBadge({required this.icon, required this.color});

  final IconData icon;
  final Color color;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: 84,
      height: 84,
      decoration: BoxDecoration(
        shape: BoxShape.circle,
        gradient: LinearGradient(
          colors: [color.withValues(alpha: 0.16), color.withValues(alpha: 0.06)],
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
      ),
      child: Icon(icon, color: color, size: 36),
    );
  }
}

InputDecoration _fieldDecoration(AppPalette palette, {required String hint, required IconData icon}) {
  return InputDecoration(
    hintText: hint,
    hintStyle: TextStyle(color: palette.textMuted, fontWeight: FontWeight.w500),
    prefixIcon: Icon(icon, color: palette.textSecondary, size: 20),
    prefixIconConstraints: const BoxConstraints(minWidth: 50),
  );
}

// ─────────────────────────────────────────────────────────────────────────────
// Stage 1 — enter email
// ─────────────────────────────────────────────────────────────────────────────

class _EmailForm extends StatelessWidget {
  const _EmailForm({
    super.key,
    required this.controller,
    required this.loading,
    required this.error,
    required this.onContinue,
  });

  final TextEditingController controller;
  final bool loading;
  final String? error;
  final VoidCallback onContinue;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return ListView(
      children: [
        const SizedBox(height: 8),
        Center(child: _StepIconBadge(icon: Icons.mail_lock_outlined, color: palette.primary)),
        const SizedBox(height: 20),
        Text(
          'Verify your email',
          textAlign: TextAlign.center,
          style: TextStyle(color: palette.textPrimary, fontSize: 20, fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 6),
        Text(
          "We'll send a one-time code to confirm this address\nbelongs to you.",
          textAlign: TextAlign.center,
          style: TextStyle(color: palette.textSecondary, fontSize: 13, height: 1.5),
        ),
        const SizedBox(height: 28),
        TextField(
          controller: controller,
          keyboardType: TextInputType.emailAddress,
          textInputAction: TextInputAction.done,
          onSubmitted: (_) => onContinue(),
          decoration: _fieldDecoration(palette, hint: 'you@example.com', icon: Icons.alternate_email_rounded),
        ),
        if (error != null) ...[
          const SizedBox(height: 10),
          Text(error!, style: TextStyle(color: palette.error, fontSize: 12, fontWeight: FontWeight.w600)),
        ],
        const SizedBox(height: 20),
        CommonPrimaryButton(label: 'Send OTP', onPressed: onContinue, isLoading: loading),
      ],
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Stage 2 — enter OTP
// ─────────────────────────────────────────────────────────────────────────────

class _OtpForm extends StatelessWidget {
  const _OtpForm({
    super.key,
    required this.controller,
    required this.loading,
    required this.error,
    required this.email,
    required this.resendSeconds,
    required this.onVerify,
    required this.onResend,
  });

  final TextEditingController controller;
  final bool loading;
  final String? error;
  final String email;
  final int resendSeconds;
  final VoidCallback onVerify;
  final VoidCallback onResend;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final pinTheme = PinTheme(
      width: 46,
      height: 54,
      textStyle: TextStyle(fontSize: 20, fontWeight: FontWeight.w800, color: palette.textPrimary),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: palette.border),
      ),
    );

    return ListView(
      children: [
        const SizedBox(height: 8),
        Center(child: _StepIconBadge(icon: Icons.mark_email_read_outlined, color: palette.primary)),
        const SizedBox(height: 20),
        Text(
          'Enter verification code',
          textAlign: TextAlign.center,
          style: TextStyle(color: palette.textPrimary, fontSize: 20, fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 6),
        Text(
          "We've sent a 6-digit code to\n$email",
          textAlign: TextAlign.center,
          style: TextStyle(color: palette.textSecondary, fontSize: 13, height: 1.5),
        ),
        const SizedBox(height: 28),
        Center(
          child: Pinput(
            controller: controller,
            length: 6,
            keyboardType: TextInputType.number,
            defaultPinTheme: pinTheme,
            focusedPinTheme: pinTheme.copyWith(
              decoration: pinTheme.decoration!.copyWith(border: Border.all(color: palette.primary, width: 2)),
            ),
            onCompleted: (_) => onVerify(),
          ),
        ),
        if (error != null) ...[
          const SizedBox(height: 12),
          Center(
            child: Text(error!, style: TextStyle(color: palette.error, fontSize: 12, fontWeight: FontWeight.w600)),
          ),
        ],
        const SizedBox(height: 16),
        Center(
          child: resendSeconds > 0
              ? Text('Resend in ${resendSeconds}s', style: TextStyle(color: palette.textMuted, fontSize: 13))
              : TextButton(onPressed: onResend, child: const Text('Resend OTP')),
        ),
        const SizedBox(height: 20),
        CommonPrimaryButton(label: 'Verify', onPressed: onVerify, isLoading: loading),
      ],
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Stage 3 — verified
// ─────────────────────────────────────────────────────────────────────────────

class _VerifiedState extends StatelessWidget {
  const _VerifiedState({super.key, required this.email});

  final String email;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return ListView(
      children: [
        const SizedBox(height: 24),
        Center(
          child: TweenAnimationBuilder<double>(
            tween: Tween(begin: 0, end: 1),
            duration: const Duration(milliseconds: 600),
            curve: Curves.elasticOut,
            builder: (context, value, child) => Transform.scale(scale: value, child: child),
            child: Container(
              width: 84,
              height: 84,
              decoration: BoxDecoration(color: palette.success.withValues(alpha: 0.12), shape: BoxShape.circle),
              child: Icon(Icons.check_circle_rounded, color: palette.success, size: 48),
            ),
          ),
        ),
        const SizedBox(height: 20),
        Text(
          'Email verified',
          textAlign: TextAlign.center,
          style: TextStyle(color: palette.textPrimary, fontSize: 20, fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 6),
        Text(
          email,
          textAlign: TextAlign.center,
          style: TextStyle(color: palette.textSecondary, fontSize: 13),
        ),
        const SizedBox(height: 28),
        CommonPrimaryButton(label: 'Done', onPressed: () => context.pop()),
      ],
    );
  }
}
