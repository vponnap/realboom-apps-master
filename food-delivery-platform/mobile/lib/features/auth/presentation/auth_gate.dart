import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../shared/widgets/main_shell.dart';
import 'auth_controller.dart';
import 'login_screen.dart';
import 'onboarding_screen.dart';
import '../../../core/network/providers.dart';
import '../../../shared/widgets/brand.dart';

class AuthGate extends ConsumerStatefulWidget {
  const AuthGate({super.key});
  @override
  ConsumerState<AuthGate> createState() => _AuthGateState();
}

class _AuthGateState extends ConsumerState<AuthGate> {
  bool loading = true;
  bool onboarded = false;

  @override
  void initState() {
    super.initState();
    Future<void>.delayed(const Duration(milliseconds: 700), () async {
      onboarded = await ref.read(tokenStorageProvider).onboardingComplete();
      if (mounted) setState(() => loading = false);
    });
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(authControllerProvider, (previous, next) {
      if (next is AsyncData && next.value == null) {
        Navigator.of(context).popUntil((route) => route.isFirst);
      }
    });
    if (loading) {
      return const FoodoraSplash();
    }
    if (!onboarded) {
      return OnboardingScreen(
        onComplete: () async {
          await ref.read(tokenStorageProvider).completeOnboarding();
          if (mounted) setState(() => onboarded = true);
        },
      );
    }
    final auth = ref.watch(authControllerProvider);
    return auth.when(
      data:
          (session) =>
              session == null
                  ? const LoginScreen()
                  : MainShell(name: session.firstName),
      loading: () => const FoodoraSplash(),
      error: (_, __) => const LoginScreen(),
    );
  }
}
