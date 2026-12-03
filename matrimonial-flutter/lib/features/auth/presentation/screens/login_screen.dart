import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/validators.dart';
import '../../../../core/widgets/app_pin_input.dart';
import '../../../../core/widgets/app_wordmark.dart';
import '../../../../core/widgets/primary_button.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../domain/auth_models.dart';
import '../../providers/login_controller.dart';

/// Step one of sign-in: the mobile number. A one-time code is sent to it and
/// the member finishes on the OTP screen. There is no password.
class LoginScreen extends ConsumerStatefulWidget {
  const LoginScreen({super.key});

  @override
  ConsumerState<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends ConsumerState<LoginScreen> {
  final _formKey = GlobalKey<FormState>();
  final _mobileController = TextEditingController();
  final _googleTotpController = TextEditingController();

  @override
  void dispose() {
    _mobileController.dispose();
    _googleTotpController.dispose();
    super.dispose();
  }

  Future<void> _sendOtp() async {
    if (!(_formKey.currentState?.validate() ?? false)) return;
    final phone = _mobileController.text.trim();
    final sent = await ref
        .read(loginControllerProvider.notifier)
        .sendOtp(SignInChannel.phone, phone);
    if (!mounted || !sent) return;
    context.go('/otp', extra: OtpTarget(SignInChannel.phone, phone));
  }

  Future<void> _submitGoogleTotp() async {
    final code = _googleTotpController.text.trim();
    if (code.length != 6) return;
    await ref.read(loginControllerProvider.notifier).submitGoogleTotp(code);
  }

  String _googleFailureText(AppLocalizations l10n, GoogleSignInFailure f) {
    return switch (f) {
      GoogleSignInFailure.cancelled => l10n.googleSignInCancelled,
      GoogleSignInFailure.network => l10n.googleSignInNetwork,
      GoogleSignInFailure.notConfigured => l10n.googleSignInNotConfigured,
      GoogleSignInFailure.noAccess => l10n.googleSignInNoAccess,
      GoogleSignInFailure.failed => l10n.googleSignInFailed,
    };
  }

  void _showGoogleFailure(AppLocalizations l10n, GoogleSignInFailure failure) {
    final messenger = ScaffoldMessenger.of(context);
    final router = GoRouter.of(context);
    messenger.showSnackBar(
      SnackBar(
        content: Text(_googleFailureText(l10n, failure)),
        // An actionable snackbar never auto-dismisses unless told not to.
        persist: false,
        showCloseIcon: true,
        // No PASUPU_KUMKUMA_MATRIMONY_APP access (including "never registered"): offer registration.
        action: failure == GoogleSignInFailure.noAccess
            ? SnackBarAction(
                label: l10n.loginRegister,
                onPressed: () => router.go('/register'),
              )
            : null,
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final formState = ref.watch(loginControllerProvider);
    final busy = formState.loading || formState.googleLoading;

    ref.listen(loginControllerProvider, (previous, next) {
      final failure = next.googleFailure;
      if (failure != null && failure != previous?.googleFailure) {
        _showGoogleFailure(l10n, failure);
      }
    });

    return Scaffold(
      backgroundColor: AppColors.kumkumDark,
      body: Container(
        width: double.infinity,
        height: double.infinity,
        decoration: const BoxDecoration(
          gradient: LinearGradient(
            colors: [
              AppColors.kumkumDark,
              AppColors.kumkum,
              AppColors.pasupuDark,
            ],
            stops: [0, 0.6, 1],
            begin: Alignment.topLeft,
            end: Alignment.bottomRight,
          ),
        ),
        child: SafeArea(
          child: Column(
            children: [
              const SizedBox(height: 20),
              const AppWordmark(
                logoSize: 58,
                onSurfaceColor: Colors.white,
                showTagline: true,
              ),
              const SizedBox(height: 24),
              Expanded(
                child: ClipRRect(
                  borderRadius: const BorderRadius.vertical(
                    top: Radius.circular(32),
                  ),
                  child: Container(
                    width: double.infinity,
                    color: palette.background,
                    child: SingleChildScrollView(
                      padding: const EdgeInsets.fromLTRB(24, 32, 24, 24),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          Text(
                            l10n.loginMobileTitle,
                            textAlign: TextAlign.center,
                            style: Theme.of(context).textTheme.headlineSmall,
                          ),
                          const SizedBox(height: 6),
                          Text(
                            l10n.loginMobileSubtitle,
                            textAlign: TextAlign.center,
                            style: Theme.of(context).textTheme.bodyMedium
                                ?.copyWith(color: palette.textSecondary),
                          ),
                          const SizedBox(height: 28),
                          Form(
                            key: _formKey,
                            child: TextFormField(
                              controller: _mobileController,
                              keyboardType: TextInputType.number,
                              maxLength: 10,
                              autofillHints: const [
                                AutofillHints.telephoneNumberNational,
                              ],
                              inputFormatters: [
                                FilteringTextInputFormatter.digitsOnly,
                              ],
                              textInputAction: TextInputAction.done,
                              onFieldSubmitted: (_) => _sendOtp(),
                              decoration: InputDecoration(
                                labelText: l10n.loginMobileLabel,
                                prefixText: '+91 ',
                                counterText: '',
                                prefixIcon: const Icon(
                                  PhosphorIconsBold.deviceMobile,
                                ),
                              ),
                              validator: (v) => Validators.mobile(v, l10n),
                            ),
                          ),
                          if (formState.errorMessage != null) ...[
                            const SizedBox(height: 12),
                            Text(
                              formState.errorMessage!,
                              textAlign: TextAlign.center,
                              style: TextStyle(color: palette.error),
                            ),
                          ],
                          if (formState.googleMfaPending) ...[
                            const SizedBox(height: 20),
                            Text(
                              l10n.loginEnter2faSubtitle,
                              textAlign: TextAlign.center,
                              style: TextStyle(color: palette.textSecondary),
                            ),
                            const SizedBox(height: 12),
                            Center(
                              child: AppPinInput(
                                controller: _googleTotpController,
                                length: 6,
                                autofocus: true,
                                onCompleted: (_) => _submitGoogleTotp(),
                              ),
                            ),
                            const SizedBox(height: 12),
                            PrimaryButton(
                              label: l10n.loginVerify,
                              loading: formState.googleLoading,
                              onPressed: _submitGoogleTotp,
                            ),
                          ],
                          const SizedBox(height: 24),
                          PrimaryButton(
                            label: l10n.loginGetOtp,
                            loading: formState.loading,
                            onPressed: _sendOtp,
                          ),
                          const SizedBox(height: 20),
                          Row(
                            children: [
                              Expanded(child: Divider(color: palette.border)),
                              Padding(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 12,
                                ),
                                child: Text(
                                  l10n.loginOrDivider,
                                  style: TextStyle(color: palette.textMuted),
                                ),
                              ),
                              Expanded(child: Divider(color: palette.border)),
                            ],
                          ),
                          const SizedBox(height: 20),
                          OutlinedButton.icon(
                            onPressed: busy
                                ? null
                                : () => context.go('/email-login'),
                            icon: const Icon(PhosphorIconsBold.envelopeSimple),
                            label: Text(l10n.loginContinueWithEmail),
                          ),
                          const SizedBox(height: 12),
                          OutlinedButton.icon(
                            onPressed: busy
                                ? null
                                : () => ref
                                      .read(loginControllerProvider.notifier)
                                      .signInWithGoogle(),
                            icon: formState.googleLoading
                                ? const SizedBox(
                                    width: 18,
                                    height: 18,
                                    child: CircularProgressIndicator(
                                      strokeWidth: 2,
                                    ),
                                  )
                                : Image.asset(
                                    'assets/images/google_logo.png',
                                    width: 20,
                                    height: 20,
                                  ),
                            label: Text(l10n.loginContinueWithGoogle),
                          ),
                          const SizedBox(height: 24),
                          Row(
                            mainAxisAlignment: MainAxisAlignment.center,
                            children: [
                              Text(
                                l10n.loginNoAccountPrompt,
                                style: TextStyle(color: palette.textSecondary),
                              ),
                              TextButton(
                                onPressed: () => context.go('/register'),
                                child: Text(l10n.loginRegister),
                              ),
                            ],
                          ),
                        ],
                      ),
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
