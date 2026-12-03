import 'package:flutter/material.dart';
import 'package:pinput/pinput.dart';

import '../theme/app_theme.dart';

/// Themed [Pinput] shared by every OTP/code-entry screen (sign-in OTP and
/// authenticator code, account phone verification) — the
/// bare `Pinput(length: 6, controller: ...)` these all used to call renders
/// with the package's plain default boxes, which reads as an unstyled form
/// control next to the rest of this app's premium brand treatment.
class AppPinInput extends StatelessWidget {
  const AppPinInput({
    super.key,
    required this.length,
    required this.controller,
    this.autofocus = false,
    this.onCompleted,
  });

  final int length;
  final TextEditingController controller;
  final bool autofocus;
  final void Function(String)? onCompleted;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    const boxSize = 48.0;

    final defaultTheme = PinTheme(
      width: boxSize,
      height: boxSize,
      textStyle: TextStyle(
        fontSize: 20,
        fontWeight: FontWeight.w800,
        color: palette.textPrimary,
      ),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: palette.border),
      ),
    );

    return Pinput(
      length: length,
      controller: controller,
      autofocus: autofocus,
      onCompleted: onCompleted,
      defaultPinTheme: defaultTheme,
      separatorBuilder: (index) => const SizedBox(width: 8),
      focusedPinTheme: defaultTheme.copyWith(
        decoration: BoxDecoration(
          color: palette.card,
          borderRadius: BorderRadius.circular(14),
          border: Border.all(color: palette.kumkum, width: 2),
          boxShadow: [
            BoxShadow(
              color: palette.kumkum.withValues(alpha: 0.22),
              blurRadius: 10,
              offset: const Offset(0, 4),
            ),
          ],
        ),
      ),
      submittedPinTheme: defaultTheme.copyWith(
        textStyle: const TextStyle(
          fontSize: 20,
          fontWeight: FontWeight.w800,
          color: Colors.white,
        ),
        decoration: BoxDecoration(
          gradient: LinearGradient(
            begin: Alignment.topLeft,
            end: Alignment.bottomRight,
            colors: [palette.kumkum, palette.pasupu],
          ),
          borderRadius: BorderRadius.circular(14),
        ),
      ),
      errorPinTheme: defaultTheme.copyWith(
        decoration: BoxDecoration(
          color: palette.error.withValues(alpha: 0.08),
          borderRadius: BorderRadius.circular(14),
          border: Border.all(color: palette.error, width: 1.5),
        ),
      ),
    );
  }
}
