import 'package:firebase_auth/firebase_auth.dart';
import 'package:firebase_core/firebase_core.dart';
import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_svg/flutter_svg.dart';
import 'package:go_router/go_router.dart';
import 'package:google_sign_in/google_sign_in.dart';

import '../../../../core/config/app_config.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/animated_focus_glow.dart';
import '../../../../core/phone/phone_constants.dart';
import '../../../../core/widgets/phone_country_picker.dart';
import '../../providers/auth_provider.dart';
import '../auth_constants.dart';

class LoginScreen extends ConsumerStatefulWidget {
  const LoginScreen({super.key});

  @override
  ConsumerState<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends ConsumerState<LoginScreen> {
  final _formKey = GlobalKey<FormState>();
  final _mobile = TextEditingController();
  final _email = TextEditingController();
  final _mobileFocus = FocusNode();
  final _emailFocus = FocusNode();
  bool _useEmail = false;
  PhoneCountry _country = PhoneNumbers.defaultCountry;

  @override
  void dispose() {
    _mobile.dispose();
    _email.dispose();
    _mobileFocus.dispose();
    _emailFocus.dispose();
    super.dispose();
  }

  void _switchToEmail() => _switchMode(useEmail: true);

  void _switchToPhone() => _switchMode(useEmail: false);

  /// Swaps the phone and email fields. Each field has its own key, so it is a new text field with its own keyboard
  /// type (not the old one reused); the open keyboard is closed and the new field focused after the frame, so the
  /// system keyboard reopens as numeric for the phone and as an email keyboard for the email.
  void _switchMode({required bool useEmail}) {
    _formKey.currentState?.reset();
    FocusManager.instance.primaryFocus?.unfocus();
    setState(() => _useEmail = useEmail);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      (useEmail ? _emailFocus : _mobileFocus).requestFocus();
    });
  }

  Future<void> _sendOtp() async {
    if (!(_formKey.currentState?.validate() ?? false)) return;
    final mobile = PhoneNumbers.nationalToE164(_country, _mobile.text);
    if (mobile == null) return;
    try {
      await ref.read(authStateProvider.notifier).sendOtp(mobile);
      if (mounted) context.push('/otp', extra: mobile);
    } catch (_) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(ref.read(authStateProvider).error ?? 'Login failed'),
          backgroundColor: AppColors.error,
        ),
      );
    }
  }

  Future<void> _sendEmailOtp() async {
    if (!(_formKey.currentState?.validate() ?? false)) return;
    try {
      await ref.read(authStateProvider.notifier).sendEmailOtp(_email.text.trim());
      if (mounted) context.push('/otp', extra: {'email': _email.text.trim()});
    } catch (_) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(ref.read(authStateProvider).error ?? 'Failed to send OTP'),
          backgroundColor: AppColors.error,
        ),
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
        credential = await FirebaseAuth.instance.signInWithPopup(provider);
      } else {
        final googleSignIn = GoogleSignIn(
          serverClientId: AppConfig.googleWebClientId.isEmpty
              ? null
              : AppConfig.googleWebClientId,
        );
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
        throw Exception('Google did not return a verified driver session.');
      }

      await ref.read(authStateProvider.notifier).completeGoogleSignIn(
            firebaseIdToken: firebaseIdToken,
            email: email,
          );
      if (mounted) context.go('/dashboard');
    } on FirebaseAuthException catch (error) {
      if (!mounted) return;
      final message = error.code == 'popup-closed-by-user'
          ? 'Google sign-in was cancelled.'
          : (error.message ?? 'Google sign-in failed.');
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(message), backgroundColor: AppColors.error),
      );
    } on PlatformException catch (error) {
      if (!mounted) return;
      final isConfigurationError = error.code == 'sign_in_failed' &&
          error.message?.contains('10:') == true;
      final message = isConfigurationError
          ? 'Google sign-in is not configured for this driver app build. '
              'Add its SHA fingerprint in Firebase and reinstall the app.'
          : (error.message ?? 'Google sign-in failed.');
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(message), backgroundColor: AppColors.error),
      );
    } catch (error) {
      if (!mounted) return;
      final message = ref.read(authStateProvider).error ??
          error.toString().replaceFirst(RegExp(r'^Exception: '), '');
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(message), backgroundColor: AppColors.error),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final loading = ref.watch(authStateProvider).isLoading;
    final p = context.palette;
    final screenH = MediaQuery.of(context).size.height;
    final statusBarH = MediaQuery.of(context).padding.top;
    final heroH = screenH * 0.40;

    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: SystemUiOverlayStyle.light,
      child: Scaffold(
        backgroundColor: p.background,
        // Works around a Flutter-web engine bug where a resize while the
        // on-screen keyboard opens/closes (worse under fractional browser
        // zoom) can momentarily compute a negative viewInset and trip a
        // debug assertion, blanking the page. The fixed-height hero image
        // and the form's own SingleChildScrollView already handle keyboard
        // avoidance, so the Scaffold doesn't need to resize for it too —
        // matches the same flag already set on DriverShell's root Scaffold.
        resizeToAvoidBottomInset: false,
        body: Column(
          children: [
            // ── Hero photo — driver in-cab, matching the reference layout ──
            SizedBox(
              height: heroH,
              width: double.infinity,
              child: Stack(
                fit: StackFit.expand,
                children: [
                  Image.asset(
                    'assets/images/onboarding/onboarding-3.jpg',
                    fit: BoxFit.cover,
                    alignment: Alignment.topCenter,
                  ),
                  // Scrim so the status bar and back button stay legible
                  // over whatever part of the photo sits behind them.
                  Container(
                    decoration: BoxDecoration(
                      gradient: LinearGradient(
                        begin: Alignment.topCenter,
                        end: Alignment.bottomCenter,
                        colors: [Colors.black.withValues(alpha: 0.45), Colors.transparent],
                        stops: const [0, 0.35],
                      ),
                    ),
                  ),
                  Positioned(
                    top: statusBarH + 12,
                    left: 16,
                    child: _CircleBackButton(
                      onTap: () {
                        if (context.canPop()) {
                          context.pop();
                        } else {
                          context.go('/onboarding');
                        }
                      },
                    ),
                  ),
                ],
              ),
            ),

            // ── Rounded content sheet — fills the remaining space below the
            // hero photo via Expanded, which is a reliable bounded-height
            // constraint regardless of viewport/zoom quirks (unlike the
            // Positioned.fill + MediaQuery-arithmetic overlap this replaced,
            // which was rendering as an empty panel under some browser zoom
            // levels even once the earlier resize crash was fixed).
            Expanded(
              child: Container(
                decoration: BoxDecoration(
                  color: p.background,
                  borderRadius: const BorderRadius.vertical(top: Radius.circular(28)),
                  boxShadow: [
                    BoxShadow(color: Colors.black.withValues(alpha: 0.10), blurRadius: 20, offset: const Offset(0, -4)),
                  ],
                ),
                child: ClipRRect(
                  borderRadius: const BorderRadius.vertical(top: Radius.circular(28)),
                  child: SafeArea(
                    top: false,
                    child: SingleChildScrollView(
                      padding: const EdgeInsets.fromLTRB(24, 28, 24, 32),
                      child: Form(
                        key: _formKey,
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            // ── Drag-handle accent ─────────────────────────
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

                            // ── Heading ─────────────────────────────────────
                            Text(
                              _useEmail ? 'Enter Your Email' : 'Enter Your Mobile Number',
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
                              _useEmail
                                  ? "We'll send a verification code to securely sign you in to your BEST RIDE Driver account."
                                  : "We'll send a verification code to securely sign you in to your BEST RIDE Driver account.",
                              textAlign: TextAlign.center,
                              style: TextStyle(
                                color: p.textSecondary,
                                fontSize: 14,
                                height: 1.5,
                                fontWeight: FontWeight.w500,
                              ),
                            ),
                            const SizedBox(height: 28),

                            // ── Phone OTP form ──────────────────────────────
                            if (!_useEmail) ...[
                              AnimatedFocusGlow(
                                focusNode: _mobileFocus,
                                borderRadius: 28,
                                child: TextFormField(
                                  key: const ValueKey(LoginFieldKeys.mobile),
                                  controller: _mobile,
                                  focusNode: _mobileFocus,
                                  keyboardType: TextInputType.number,
                                  maxLength: kPhoneMaxInputDigits,
                                  inputFormatters: [FilteringTextInputFormatter.digitsOnly],
                                  textInputAction: TextInputAction.done,
                                  onChanged: (v) {
                                    final r = PhoneNumbers.resolveCountry(_country, v);
                                    if (r != _country) setState(() => _country = r);
                                  },
                                  onFieldSubmitted: (_) => _sendOtp(),
                                  style: TextStyle(color: p.textPrimary, fontSize: 15, fontWeight: FontWeight.w600),
                                  decoration: InputDecoration(
                                    hintText: 'Enter Your Mobile Number',
                                    hintStyle: TextStyle(color: p.textMuted, fontWeight: FontWeight.w500),
                                    counterText: '',
                                    filled: true,
                                    fillColor: p.card,
                                    contentPadding: const EdgeInsets.symmetric(horizontal: 18, vertical: 18),
                                    border: OutlineInputBorder(
                                      borderRadius: BorderRadius.circular(28),
                                      borderSide: BorderSide(color: p.border),
                                    ),
                                    enabledBorder: OutlineInputBorder(
                                      borderRadius: BorderRadius.circular(28),
                                      borderSide: BorderSide(color: p.border),
                                    ),
                                    focusedBorder: OutlineInputBorder(
                                      borderRadius: BorderRadius.circular(28),
                                      borderSide: BorderSide(color: p.primary, width: 2),
                                    ),
                                    errorBorder: OutlineInputBorder(
                                      borderRadius: BorderRadius.circular(28),
                                      borderSide: BorderSide(color: p.error),
                                    ),
                                    focusedErrorBorder: OutlineInputBorder(
                                      borderRadius: BorderRadius.circular(28),
                                      borderSide: BorderSide(color: p.error, width: 2),
                                    ),
                                    prefixIconConstraints: const BoxConstraints(minWidth: 100),
                                    prefixIcon: PhoneCountryPrefix(
                                      country: _country,
                                      onChanged: (c) => setState(() => _country = c),
                                    ),
                                  ),
                                  validator: (value) {
                                    if (value == null || value.trim().isEmpty) {
                                      return kPhoneRequiredMessage;
                                    }
                                    if (!PhoneNumbers.isValidNational(_country, value)) {
                                      return kPhoneInvalidMessage;
                                    }
                                    return null;
                                  },
                                ),
                              ),
                              const SizedBox(height: 20),
                              _PrimaryButton(loading: loading, label: 'Get OTP', onPressed: _sendOtp),
                              const SizedBox(height: 28),

                              // ── Or sign in using ──────────────────────────
                              Row(
                                children: [
                                  Expanded(child: Divider(color: p.border)),
                                  Padding(
                                    padding: const EdgeInsets.symmetric(horizontal: 12),
                                    child: Text(
                                      'Or sign in using',
                                      style: TextStyle(color: p.textSecondary, fontSize: 13, fontWeight: FontWeight.w500),
                                    ),
                                  ),
                                  Expanded(child: Divider(color: p.border)),
                                ],
                              ),
                              const SizedBox(height: 18),

                              _SignInOptionButton(
                                onPressed: loading ? null : _switchToEmail,
                                icon: Icon(Icons.mail_outline_rounded, color: p.primary, size: 22),
                                label: 'Continue with Email',
                              ),
                              const SizedBox(height: 14),
                              _SignInOptionButton(
                                onPressed: loading ? null : _signInWithGoogle,
                                icon: SvgPicture.asset('assets/icons/google_g_logo.svg', width: 20, height: 20),
                                label: 'Continue with Google',
                              ),
                            ],

                            // ── Email OTP form ───────────────────────────────
                            if (_useEmail) ...[
                              AnimatedFocusGlow(
                                focusNode: _emailFocus,
                                borderRadius: 28,
                                child: TextFormField(
                                  key: const ValueKey(LoginFieldKeys.email),
                                  controller: _email,
                                  focusNode: _emailFocus,
                                  keyboardType: TextInputType.emailAddress,
                                  textInputAction: TextInputAction.done,
                                  onFieldSubmitted: (_) => _sendEmailOtp(),
                                  style: TextStyle(color: p.textPrimary, fontSize: 15, fontWeight: FontWeight.w600),
                                  decoration: _fieldDecoration(
                                    p,
                                    hint: 'Enter email address',
                                    prefixIcon: Icon(Icons.email_outlined, color: p.textSecondary, size: 20),
                                  ),
                                  validator: (value) {
                                    if (value == null || value.trim().isEmpty) {
                                      return 'Enter your email address';
                                    }
                                    final emailRegex = RegExp(r'^[\w\.\+\-]+@[\w\-]+\.[a-zA-Z]{2,}$');
                                    if (!emailRegex.hasMatch(value.trim())) {
                                      return 'Enter a valid email address';
                                    }
                                    return null;
                                  },
                                ),
                              ),
                              const SizedBox(height: 20),
                              _PrimaryButton(loading: loading, label: 'Get OTP', onPressed: _sendEmailOtp),
                              const SizedBox(height: 20),
                              GestureDetector(
                                onTap: loading ? null : _switchToPhone,
                                child: Row(
                                  mainAxisAlignment: MainAxisAlignment.center,
                                  children: [
                                    Icon(Icons.arrow_back_rounded, size: 16, color: p.primary),
                                    const SizedBox(width: 6),
                                    Text(
                                      'Back to phone login',
                                      style: TextStyle(color: p.primary, fontSize: 14, fontWeight: FontWeight.w600),
                                    ),
                                  ],
                                ),
                              ),
                            ],

                            const SizedBox(height: 28),

                            // ── Register link ────────────────────────────────
                            Row(
                              mainAxisAlignment: MainAxisAlignment.center,
                              children: [
                                Text('New to rider? ', style: TextStyle(color: p.textSecondary, fontSize: 14)),
                                GestureDetector(
                                  onTap: loading ? null : () => context.push('/register'),
                                  child: Text(
                                    'Create account',
                                    style: TextStyle(color: p.primary, fontSize: 14, fontWeight: FontWeight.w700),
                                  ),
                                ),
                              ],
                            ),
                            const SizedBox(height: 16),

                            // ── Terms ─────────────────────────────────────────
                            Text(
                              'By continuing you agree to BEST RIDE Driver Partner Terms.',
                              textAlign: TextAlign.center,
                              style: TextStyle(color: p.textMuted, fontSize: 11, height: 1.5),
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
      ),
    );
  }

  InputDecoration _fieldDecoration(
    AppPalette p, {
    required String hint,
    required Widget prefixIcon,
    Widget? suffix,
  }) {
    return InputDecoration(
      hintText: hint,
      hintStyle: TextStyle(color: p.textMuted, fontWeight: FontWeight.w500),
      filled: true,
      fillColor: p.card,
      contentPadding:
          const EdgeInsets.symmetric(horizontal: 16, vertical: 18),
      prefixIcon: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 14),
        child: prefixIcon,
      ),
      prefixIconConstraints: const BoxConstraints(minWidth: 50),
      suffixIcon: suffix != null
          ? Padding(
              padding: const EdgeInsets.only(right: 14),
              child: suffix,
            )
          : null,
      suffixIconConstraints: const BoxConstraints(minWidth: 48),
      border: OutlineInputBorder(
        borderRadius: BorderRadius.circular(28),
        borderSide: BorderSide(color: p.border),
      ),
      enabledBorder: OutlineInputBorder(
        borderRadius: BorderRadius.circular(28),
        borderSide: BorderSide(color: p.border),
      ),
      focusedBorder: OutlineInputBorder(
        borderRadius: BorderRadius.circular(28),
        borderSide: BorderSide(color: p.primary, width: 2),
      ),
      errorBorder: OutlineInputBorder(
        borderRadius: BorderRadius.circular(28),
        borderSide: BorderSide(color: p.error),
      ),
      focusedErrorBorder: OutlineInputBorder(
        borderRadius: BorderRadius.circular(28),
        borderSide: BorderSide(color: p.error, width: 2),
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
          color: Colors.black.withValues(alpha: 0.28),
          border: Border.all(color: Colors.white.withValues(alpha: 0.4)),
        ),
        child: const Icon(
          Icons.chevron_left_rounded,
          color: Colors.white,
          size: 26,
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Sign-in option button (Email / Google)
// ─────────────────────────────────────────────────────────────────────────────

class _SignInOptionButton extends StatelessWidget {
  const _SignInOptionButton({
    required this.onPressed,
    required this.icon,
    required this.label,
  });

  final VoidCallback? onPressed;
  final Widget icon;
  final String label;

  @override
  Widget build(BuildContext context) {
    final p = context.palette;
    return SizedBox(
      height: 54,
      child: OutlinedButton(
        onPressed: onPressed,
        style: OutlinedButton.styleFrom(
          backgroundColor: p.card,
          foregroundColor: p.textPrimary,
          disabledForegroundColor: p.textMuted,
          side: BorderSide(color: p.border),
          shape: const RoundedRectangleBorder(
            borderRadius: AppRadius.button,
          ),
          padding: const EdgeInsets.symmetric(horizontal: 16),
          textStyle: const TextStyle(
            fontSize: 15,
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
                style: TextStyle(
                  color: p.textPrimary,
                  fontSize: 15,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
            const SizedBox(width: 24),
          ],
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Primary action button
// ─────────────────────────────────────────────────────────────────────────────

class _PrimaryButton extends StatelessWidget {
  const _PrimaryButton({
    required this.loading,
    required this.label,
    required this.onPressed,
  });

  final bool loading;
  final String label;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    final p = context.palette;
    return SizedBox(
      height: 58,
      child: FilledButton(
        onPressed: loading ? null : onPressed,
        style: FilledButton.styleFrom(
          backgroundColor: p.primary,
          disabledBackgroundColor: p.primary.withValues(alpha: 0.5),
          foregroundColor: p.textOnPrimary,
          shape: const RoundedRectangleBorder(
            borderRadius: AppRadius.button,
          ),
        ),
        child: loading
            ? const SizedBox(
                width: 22,
                height: 22,
                child: CircularProgressIndicator(
                  strokeWidth: 2.5,
                  color: Colors.white,
                ),
              )
            : Text(
                label,
                style: const TextStyle(
                  fontSize: 16,
                  fontWeight: FontWeight.w800,
                  letterSpacing: 0.3,
                ),
              ),
      ),
    );
  }
}
