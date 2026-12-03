import 'package:firebase_auth/firebase_auth.dart';
import 'package:firebase_core/firebase_core.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_svg/flutter_svg.dart';
import 'package:go_router/go_router.dart';
import 'package:google_sign_in/google_sign_in.dart';

import '../../../../core/config/app_config.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/phone_country_picker.dart';
import '../../../../core/widgets/primary_button.dart';
import '../../providers/auth_provider.dart';

class LoginScreen extends ConsumerStatefulWidget {
  const LoginScreen({super.key});

  @override
  ConsumerState<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends ConsumerState<LoginScreen> {
  final _phone = PhoneFieldController();
  final _formKey = GlobalKey<FormState>();

  @override
  void dispose() {
    _phone.dispose();
    super.dispose();
  }

  Future<void> _sendOtp() async {
    if (!(_formKey.currentState?.validate() ?? false)) return;
    final fullPhone = _phone.e164;
    try {
      await ref.read(authStateProvider.notifier).sendOtp(fullPhone);
      if (!mounted) return;
      context.go('/otp', extra: fullPhone);
    } catch (_) {
      if (!mounted) return;
      final error = ref.read(authStateProvider).error ?? 'Unable to send OTP';
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(error), backgroundColor: AppColors.error),
      );
    }
  }

  Future<void> _signInWithGoogle() async {
    try {
      if (Firebase.apps.isEmpty) {
        throw Exception(
          'Firebase is not initialized. Check the Firebase configuration.',
        );
      }

      UserCredential credential;
      if (kIsWeb) {
        final provider = GoogleAuthProvider()
          ..setCustomParameters(const {'prompt': 'select_account'});
        credential = await FirebaseAuth.instance.signInWithPopup(
          provider,
        );
      } else {
        final googleSignIn = GoogleSignIn(
          serverClientId: AppConfig.googleWebClientId.isEmpty
              ? null
              : AppConfig.googleWebClientId,
        );
        // Clear the cached Google session so the account chooser is shown.
        await googleSignIn.signOut();
        final googleUser = await googleSignIn.signIn();
        if (googleUser == null) return;
        final googleAuth = await googleUser.authentication;
        final oauthCredential = GoogleAuthProvider.credential(
          accessToken: googleAuth.accessToken,
          idToken: googleAuth.idToken,
        );
        credential =
            await FirebaseAuth.instance.signInWithCredential(oauthCredential);
      }

      final firebaseUser = credential.user;
      final firebaseIdToken = await firebaseUser?.getIdToken(true);
      final email = firebaseUser?.email;
      if (firebaseIdToken == null || email == null) {
        throw Exception('Google did not return a verified user session.');
      }

      await ref.read(authStateProvider.notifier).completeGoogleSignIn(
            firebaseIdToken: firebaseIdToken,
            email: email,
          );
      if (mounted) context.go('/home');
    } on FirebaseAuthException catch (e) {
      if (!mounted) return;
      final message = e.code == 'popup-closed-by-user'
          ? 'Google sign-in was cancelled.'
          : (e.message ?? 'Google sign-in failed.');
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(message), backgroundColor: AppColors.error),
      );
    } on PlatformException catch (e) {
      if (!mounted) return;
      final isConfigurationError =
          e.code == 'sign_in_failed' && e.message?.contains('10:') == true;
      final message = isConfigurationError
          ? 'Google sign-in is not configured for this app build. '
              'Add its SHA fingerprint in Firebase and reinstall the app.'
          : (e.message ?? 'Google sign-in failed.');
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(message), backgroundColor: AppColors.error),
      );
    } catch (e) {
      if (!mounted) return;
      final stateError = ref.read(authStateProvider).error;
      final message =
          stateError ?? e.toString().replaceFirst(RegExp(r'^Exception: '), '');
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(message), backgroundColor: AppColors.error),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final isLoading = ref.watch(authStateProvider).isLoading;
    final p = context.palette;
    final screenH = MediaQuery.of(context).size.height;
    final statusBarH = MediaQuery.of(context).padding.top;
    final heroH = screenH * 0.40;

    return Scaffold(
      backgroundColor: p.background,
      // Works around a Flutter-web engine bug where a resize while the
      // on-screen keyboard opens/closes (worse under fractional browser
      // zoom) can momentarily compute a negative viewInset and trip a
      // debug assertion, blanking the page — matches the driver app's fix.
      resizeToAvoidBottomInset: false,
      body: Column(
        children: [
          // ── Hero photo — traveler at the station, matching the driver
          // app's reference layout ──────────────────────────────────────
          SizedBox(
            height: heroH,
            width: double.infinity,
            child: Stack(
              fit: StackFit.expand,
              children: [
                Image.asset(
                  'assets/images/onboarding-railcab-connect.png',
                  fit: BoxFit.cover,
                  alignment: Alignment.topCenter,
                ),
                Container(
                  decoration: BoxDecoration(
                    gradient: LinearGradient(
                      begin: Alignment.topCenter,
                      end: Alignment.bottomCenter,
                      colors: [
                        AppColors.black.withValues(alpha: 0.45),
                        AppColors.transparent,
                      ],
                      stops: const [0, 0.35],
                    ),
                  ),
                ),
                Positioned(
                  top: statusBarH + 12,
                  left: 16,
                  child: _CircleBackButton(
                    onTap: () => context.go('/onboarding'),
                  ),
                ),
              ],
            ),
          ),

          // ── Rounded content sheet — fills the remaining space below the
          // hero photo via Expanded ────────────────────────────────────
          Expanded(
            child: Container(
              decoration: BoxDecoration(
                color: p.background,
                borderRadius:
                    const BorderRadius.vertical(top: Radius.circular(28)),
                boxShadow: [
                  BoxShadow(
                    color: AppColors.black.withValues(alpha: 0.10),
                    blurRadius: 20,
                    offset: const Offset(0, -4),
                  ),
                ],
              ),
              child: ClipRRect(
                borderRadius:
                    const BorderRadius.vertical(top: Radius.circular(28)),
                child: SafeArea(
                  top: false,
                  child: SingleChildScrollView(
                    padding: const EdgeInsets.fromLTRB(24, 28, 24, 32),
                    child: Form(
                      key: _formKey,
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          Center(
                            child: Container(
                              width: 40,
                              height: 4,
                              margin: const EdgeInsets.only(bottom: 20),
                              decoration: BoxDecoration(
                                color: p.border,
                                borderRadius: BorderRadius.circular(2),
                              ),
                            ),
                          ),
                          Text(
                            'Enter Your Mobile Number',
                            textAlign: TextAlign.center,
                            style: TextStyle(
                              color: p.textPrimary,
                              fontSize: 24,
                              fontWeight: FontWeight.w900,
                              height: 1.1,
                            ),
                          ),
                          const SizedBox(height: 10),
                          Text(
                            "We'll send a verification code to securely "
                            'sign you in to your BEST RIDE account.',
                            textAlign: TextAlign.center,
                            style: TextStyle(
                              color: p.textSecondary,
                              fontSize: 14,
                              height: 1.5,
                              fontWeight: FontWeight.w500,
                            ),
                          ),
                          const SizedBox(height: 28),
                          PhoneNumberField(
                            controller: _phone,
                            textInputAction: TextInputAction.done,
                            onFieldSubmitted: (_) => _sendOtp(),
                            style: TextStyle(
                              color: p.textPrimary,
                              fontSize: 15,
                              fontWeight: FontWeight.w600,
                            ),
                            decoration: InputDecoration(
                              hintText: 'Enter Your Mobile Number',
                              hintStyle: TextStyle(
                                color: p.textMuted,
                                fontWeight: FontWeight.w500,
                              ),
                            ),
                          ),
                          const SizedBox(height: 20),
                          PrimaryButton(
                            label: 'Get OTP',
                            isLoading: isLoading,
                            onPressed: isLoading ? null : _sendOtp,
                          ),
                          const SizedBox(height: 28),
                          Row(
                            children: [
                              Expanded(child: Divider(color: p.border)),
                              Padding(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 12,
                                ),
                                child: Text(
                                  'Or sign in using',
                                  style: TextStyle(
                                    color: p.textSecondary,
                                    fontSize: 13,
                                    fontWeight: FontWeight.w500,
                                  ),
                                ),
                              ),
                              Expanded(child: Divider(color: p.border)),
                            ],
                          ),
                          const SizedBox(height: 18),
                          _SignInOptionButton(
                            onPressed: () => context.go('/email-login'),
                            icon: Icon(
                              Icons.mail_outline_rounded,
                              color: p.primary,
                              size: 22,
                            ),
                            label: 'Continue with Email',
                          ),
                          const SizedBox(height: 14),
                          _SignInOptionButton(
                            onPressed: isLoading ? null : _signInWithGoogle,
                            icon: SvgPicture.asset(
                              'assets/icons/google_g_logo.svg',
                              width: 20,
                              height: 20,
                            ),
                            label: 'Continue with Google',
                          ),
                          const SizedBox(height: 28),
                          Row(
                            mainAxisAlignment: MainAxisAlignment.center,
                            children: [
                              Text(
                                'New to rider? ',
                                style: TextStyle(
                                  color: p.textSecondary,
                                  fontSize: 14,
                                ),
                              ),
                              GestureDetector(
                                onTap: isLoading
                                    ? null
                                    : () => context.go('/register'),
                                child: Text(
                                  'Create account',
                                  style: TextStyle(
                                    color: p.primary,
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
              ),
            ),
          ),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Circular back button
// ─────────────────────────────────────────────────────────────────────────────

class _CircleBackButton extends StatelessWidget {
  const _CircleBackButton({required this.onTap});

  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: Container(
        width: 44,
        height: 44,
        decoration: BoxDecoration(
          shape: BoxShape.circle,
          color: AppColors.black.withValues(alpha: 0.28),
          border: Border.all(color: AppColors.white.withValues(alpha: 0.4)),
        ),
        child: const Icon(
          Icons.chevron_left_rounded,
          color: AppColors.white,
          size: 26,
        ),
      ),
    );
  }
}

class _SignInOptionButton extends StatelessWidget {
  const _SignInOptionButton({
    required this.icon,
    required this.label,
    required this.onPressed,
  });

  final Widget icon;
  final String label;
  final VoidCallback? onPressed;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;

    return SizedBox(
      height: 52,
      child: OutlinedButton(
        onPressed: onPressed,
        style: OutlinedButton.styleFrom(
          foregroundColor: palette.textPrimary,
          backgroundColor: palette.card,
          disabledForegroundColor: palette.textMuted,
          side: BorderSide(color: palette.border),
          shape: const RoundedRectangleBorder(
            borderRadius: AppRadius.button,
          ),
          padding: const EdgeInsets.symmetric(horizontal: 16),
          textStyle: Theme.of(context).textTheme.labelLarge?.copyWith(
                fontWeight: FontWeight.w600,
              ),
        ),
        child: Row(
          children: [
            SizedBox(width: 24, height: 24, child: Center(child: icon)),
            Expanded(
              child: Text(
                label,
                textAlign: TextAlign.center,
              ),
            ),
            const SizedBox(width: 24),
          ],
        ),
      ),
    );
  }
}

