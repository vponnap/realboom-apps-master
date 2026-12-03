import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/validators.dart';
import '../../../../core/widgets/app_wordmark.dart';
import '../../../../core/widgets/primary_button.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../domain/auth_models.dart';
import '../../providers/login_controller.dart';

/// Step one of email sign-in: the address a one-time code is sent to. Like
/// mobile sign-in it needs no password, so it works for accounts created by
/// registration. The member finishes on the OTP screen.
class EmailLoginScreen extends ConsumerStatefulWidget {
  const EmailLoginScreen({super.key});

  @override
  ConsumerState<EmailLoginScreen> createState() => _EmailLoginScreenState();
}

class _EmailLoginScreenState extends ConsumerState<EmailLoginScreen> {
  final _formKey = GlobalKey<FormState>();
  final _emailController = TextEditingController();

  @override
  void dispose() {
    _emailController.dispose();
    super.dispose();
  }

  Future<void> _sendOtp() async {
    if (!(_formKey.currentState?.validate() ?? false)) return;
    final email = _emailController.text.trim().toLowerCase();
    final sent = await ref
        .read(loginControllerProvider.notifier)
        .sendOtp(SignInChannel.email, email);
    if (!mounted || !sent) return;
    context.go('/otp', extra: OtpTarget(SignInChannel.email, email));
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final formState = ref.watch(loginControllerProvider);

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
                            l10n.loginEmailTitle,
                            textAlign: TextAlign.center,
                            style: Theme.of(context).textTheme.headlineSmall,
                          ),
                          const SizedBox(height: 6),
                          Text(
                            l10n.loginEmailSubtitle,
                            textAlign: TextAlign.center,
                            style: Theme.of(context).textTheme.bodyMedium
                                ?.copyWith(color: palette.textSecondary),
                          ),
                          const SizedBox(height: 28),
                          Form(
                            key: _formKey,
                            child: TextFormField(
                              controller: _emailController,
                              keyboardType: TextInputType.emailAddress,
                              autofillHints: const [AutofillHints.email],
                              textInputAction: TextInputAction.done,
                              onFieldSubmitted: (_) => _sendOtp(),
                              decoration: InputDecoration(
                                labelText: l10n.commonEmail,
                                prefixIcon: const Icon(
                                  PhosphorIconsBold.envelopeSimple,
                                ),
                              ),
                              validator: (v) => Validators.email(v, l10n),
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
                          const SizedBox(height: 24),
                          PrimaryButton(
                            label: l10n.loginGetOtp,
                            loading: formState.loading,
                            onPressed: _sendOtp,
                          ),
                          const SizedBox(height: 12),
                          TextButton(
                            onPressed: () {
                              ref
                                  .read(loginControllerProvider.notifier)
                                  .reset();
                              context.go('/login');
                            },
                            child: Text(l10n.loginUseMobileInstead),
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
