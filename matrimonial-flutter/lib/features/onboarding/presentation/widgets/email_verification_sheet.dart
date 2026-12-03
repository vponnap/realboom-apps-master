import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/network/api_exception.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/app_pin_input.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../data/email_verification_repository.dart';

/// Length of the emailed code.
const int kEmailCodeLength = 6;

/// Wait before another code may be asked for when the server does not say.
const int kDefaultResendSeconds = 30;

/// Asks the applicant for the code emailed to [email] and returns the
/// verification token, or null when the sheet is dismissed. The code is sent as
/// soon as the sheet opens.
Future<String?> showEmailVerificationSheet(
  BuildContext context, {
  required String email,
}) {
  return showModalBottomSheet<String>(
    context: context,
    isScrollControlled: true,
    useSafeArea: true,
    builder: (_) => EmailVerificationSheet(email: email),
  );
}

class EmailVerificationSheet extends ConsumerStatefulWidget {
  const EmailVerificationSheet({super.key, required this.email});

  final String email;

  @override
  ConsumerState<EmailVerificationSheet> createState() =>
      _EmailVerificationSheetState();
}

class _EmailVerificationSheetState
    extends ConsumerState<EmailVerificationSheet> {
  final _code = TextEditingController();
  Timer? _ticker;
  int _secondsLeft = 0;
  bool _sending = false;
  bool _verifying = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    unawaited(_send(announce: false));
  }

  @override
  void dispose() {
    _ticker?.cancel();
    _code.dispose();
    super.dispose();
  }

  void _startCountdown(int seconds) {
    _ticker?.cancel();
    setState(() => _secondsLeft = seconds);
    _ticker = Timer.periodic(const Duration(seconds: 1), (timer) {
      if (!mounted) return;
      setState(() => _secondsLeft = _secondsLeft - 1);
      if (_secondsLeft <= 0) timer.cancel();
    });
  }

  Future<void> _send({required bool announce}) async {
    setState(() {
      _sending = true;
      _error = null;
    });
    try {
      final wait = await ref
          .read(emailVerificationRepositoryProvider)
          .sendCode(widget.email);
      if (!mounted) return;
      _startCountdown(wait ?? kDefaultResendSeconds);
      if (announce) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text(AppLocalizations.of(context).otpResent)),
        );
      }
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    } finally {
      if (mounted) setState(() => _sending = false);
    }
  }

  Future<void> _verify() async {
    final l10n = AppLocalizations.of(context);
    if (_code.text.trim().length != kEmailCodeLength) {
      setState(() => _error = l10n.otpEnterCodeError);
      return;
    }
    setState(() {
      _verifying = true;
      _error = null;
    });
    try {
      final token = await ref
          .read(emailVerificationRepositoryProvider)
          .verifyCode(widget.email, _code.text);
      if (mounted) Navigator.of(context).pop(token);
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _verifying = false;
        _error = friendlyErrorMessage(e);
      });
      _code.clear();
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final busy = _sending || _verifying;

    return Padding(
      padding: EdgeInsets.fromLTRB(
        24,
        20,
        24,
        24 + MediaQuery.of(context).viewInsets.bottom,
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            l10n.otpVerifyEmailTitle,
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.titleLarge,
          ),
          const SizedBox(height: 8),
          Text(
            l10n.otpSentTo(widget.email),
            textAlign: TextAlign.center,
            style: TextStyle(color: palette.textMuted),
          ),
          const SizedBox(height: 20),
          Center(
            child: AppPinInput(
              length: kEmailCodeLength,
              controller: _code,
              autofocus: true,
              onCompleted: (_) => _verify(),
            ),
          ),
          if (_error != null) ...[
            const SizedBox(height: 12),
            Text(
              _error!,
              textAlign: TextAlign.center,
              style: TextStyle(color: palette.error),
            ),
          ],
          const SizedBox(height: 20),
          FilledButton(
            onPressed: busy ? null : _verify,
            child: _verifying
                ? const SizedBox(
                    height: 20,
                    width: 20,
                    child: CircularProgressIndicator(strokeWidth: 2),
                  )
                : Text(l10n.otpVerifyButton),
          ),
          const SizedBox(height: 8),
          TextButton(
            onPressed: busy || _secondsLeft > 0
                ? null
                : () => _send(announce: true),
            child: Text(
              _secondsLeft > 0
                  ? l10n.otpResendIn(_secondsLeft)
                  : l10n.otpResend,
            ),
          ),
        ],
      ),
    );
  }
}
