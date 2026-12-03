import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_loading.dart';
import '../../../../core/widgets/railcab_app_logo.dart';
import '../../../auth/providers/auth_provider.dart';

class SplashScreen extends ConsumerStatefulWidget {
  const SplashScreen({super.key});

  @override
  ConsumerState<SplashScreen> createState() => _SplashScreenState();
}

class _SplashScreenState extends ConsumerState<SplashScreen>
    with SingleTickerProviderStateMixin {
  late final AnimationController _controller;
  late final Animation<double> _fadeAnimation;
  late final Animation<double> _scaleAnimation;

  @override
  void initState() {
    super.initState();
    _controller = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 1100),
    );
    _fadeAnimation = CurvedAnimation(
      parent: _controller,
      curve: Curves.easeIn,
    );
    _scaleAnimation = Tween<double>(begin: 0.82, end: 1).animate(
      CurvedAnimation(
        parent: _controller,
        curve: Curves.easeOutBack,
      ),
    );
    _controller.forward();
    Future<void>.delayed(
      const Duration(milliseconds: 2800),
      _navigate,
    );
  }

  Future<void> _navigate() async {
    final preferences = await SharedPreferences.getInstance();
    if (!mounted) return;

    final onboardingSeen =
        preferences.getBool('onboarding_seen') ?? false;
    if (!onboardingSeen) {
      context.go('/onboarding');
    } else if (ref.read(authStateProvider).isAuthenticated) {
      context.go('/home');
    } else {
      context.go('/login');
    }
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.card,
      body: SafeArea(
        child: Stack(
          children: <Widget>[
            Center(
              child: FadeTransition(
                opacity: _fadeAnimation,
                child: ScaleTransition(
                  scale: _scaleAnimation,
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      const riderAppLogo(size: 140),
                      const SizedBox(height: 20),
                      Text(
                        'BEST RIDE Customer',
                        style: Theme.of(context)
                            .textTheme
                            .titleLarge
                            ?.copyWith(
                              color: palette.textPrimary,
                              fontWeight: FontWeight.w900,
                              fontSize: 24,
                            ),
                      ),
                      const SizedBox(height: 6),
                      Text(
                        'Ride. Anytime. Anywhere.',
                        style: Theme.of(context)
                            .textTheme
                            .bodySmall
                            ?.copyWith(
                              color: palette.textSecondary,
                              fontWeight: FontWeight.w600,
                              letterSpacing: 1.2,
                            ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
            Positioned(
              left: 0,
              right: 0,
              bottom: 34,
              child: FadeTransition(
                opacity: _fadeAnimation,
                child: const AnimatedCarLoader(
                  label: 'Loading',
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
