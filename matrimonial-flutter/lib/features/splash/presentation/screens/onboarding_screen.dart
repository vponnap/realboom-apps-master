import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../providers/onboarding_provider.dart';

class OnboardingScreen extends ConsumerStatefulWidget {
  const OnboardingScreen({super.key});

  @override
  ConsumerState<OnboardingScreen> createState() => _OnboardingScreenState();
}

class _OnboardingScreenState extends ConsumerState<OnboardingScreen> {
  final PageController _controller = PageController(viewportFraction: 0.86);
  int _currentPage = 0;

  static const _pageCount = 4;

  List<_OnboardPage> _pages(AppLocalizations l10n) => [
    _OnboardPage(
      icon: PhosphorIconsBold.sealCheck,
      title: l10n.onboardingPage1Title,
      description: l10n.onboardingPage1Description,
    ),
    _OnboardPage(
      icon: PhosphorIconsBold.heart,
      title: l10n.onboardingPage2Title,
      description: l10n.onboardingPage2Description,
    ),
    _OnboardPage(
      icon: PhosphorIconsBold.lock,
      title: l10n.onboardingPage3Title,
      description: l10n.onboardingPage3Description,
    ),
    _OnboardPage(
      icon: PhosphorIconsBold.shieldStar,
      title: l10n.onboardingPage4Title,
      description: l10n.onboardingPage4Description,
    ),
  ];

  Future<void> _finish() async {
    await ref.read(onboardingSeenProvider.notifier).markSeen();
    if (mounted) context.go('/login');
  }

  void _next() {
    if (_currentPage == _pageCount - 1) {
      _finish();
      return;
    }
    _controller.nextPage(
      duration: const Duration(milliseconds: 360),
      curve: Curves.easeInOutCubic,
    );
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final pages = _pages(l10n);
    return PopScope(
      canPop: _currentPage == 0,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop && _currentPage > 0) {
          _controller.previousPage(
            duration: const Duration(milliseconds: 360),
            curve: Curves.easeInOutCubic,
          );
        }
      },
      child: Scaffold(
        backgroundColor: palette.background,
        body: SafeArea(
          child: Column(
            children: [
              Padding(
                padding: const EdgeInsets.fromLTRB(24, 18, 24, 10),
                child: Row(
                  children: [
                    Text(
                      'Pasupu Kumkuma',
                      style: Theme.of(context).textTheme.titleMedium,
                    ),
                    const Spacer(),
                    SizedBox(
                      width: 64,
                      child: TextButton(
                        onPressed: _currentPage < pages.length - 1
                            ? _finish
                            : null,
                        child: Text(
                          _currentPage < pages.length - 1
                              ? l10n.onboardingSkip
                              : '',
                          softWrap: false,
                        ),
                      ),
                    ),
                  ],
                ),
              ),
              Expanded(
                child: PageView.builder(
                  controller: _controller,
                  padEnds: true,
                  physics: const BouncingScrollPhysics(),
                  onPageChanged: (page) => setState(() => _currentPage = page),
                  itemCount: pages.length,
                  itemBuilder: (context, index) {
                    return AnimatedBuilder(
                      animation: _controller,
                      builder: (context, child) {
                        final page = _controller.hasClients
                            ? (_controller.page ?? _currentPage.toDouble())
                            : _currentPage.toDouble();
                        final distance = (page - index).abs().clamp(0.0, 1.0);
                        final scale = 1 - (distance * 0.08);
                        return Transform.scale(scale: scale, child: child);
                      },
                      child: _OnboardingCard(page: pages[index]),
                    );
                  },
                ),
              ),
              _PageIndicator(
                currentPage: _currentPage,
                pageCount: pages.length,
              ),
              const SizedBox(height: 20),
              Padding(
                padding: const EdgeInsets.fromLTRB(24, 0, 24, 20),
                child: Row(
                  children: [
                    if (_currentPage > 0)
                      TextButton.icon(
                        onPressed: () => _controller.previousPage(
                          duration: const Duration(milliseconds: 360),
                          curve: Curves.easeInOutCubic,
                        ),
                        icon: const Icon(PhosphorIconsBold.arrowLeft, size: 18),
                        label: Text(l10n.onboardingBack),
                      )
                    else
                      const SizedBox(width: 82),
                    const Spacer(),
                    FilledButton(
                      onPressed: _next,
                      style: FilledButton.styleFrom(
                        minimumSize: const Size(74, 58),
                        shape: const StadiumBorder(),
                      ),
                      child: _currentPage == pages.length - 1
                          ? Padding(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 18,
                              ),
                              child: Text(l10n.onboardingGetStarted),
                            )
                          : const Icon(PhosphorIconsBold.arrowRight),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _OnboardingCard extends StatelessWidget {
  const _OnboardingCard({required this.page});

  final _OnboardPage page;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 12),
      child: Column(
        children: [
          Expanded(
            flex: 6,
            child: Center(
              child: Container(
                width: 200,
                height: 200,
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  gradient: const RadialGradient(
                    center: Alignment(-0.3, -0.3),
                    colors: [AppColors.pasupu, AppColors.kumkum],
                    stops: [0, 1],
                  ),
                  boxShadow: [
                    BoxShadow(
                      color: AppColors.kumkumDark.withValues(alpha: 0.28),
                      blurRadius: 32,
                      offset: const Offset(0, 16),
                    ),
                  ],
                ),
                child: Icon(page.icon, size: 84, color: Colors.white),
              ),
            ),
          ),
          const SizedBox(height: 28),
          Text(
            page.title,
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.headlineSmall
                ?.copyWith(fontWeight: FontWeight.w700, height: 1.18),
          ),
          const SizedBox(height: 12),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 12),
            child: Text(
              page.description,
              textAlign: TextAlign.center,
              style: AppTypography.relaxed(
                Theme.of(context).textTheme.bodyMedium
                    ?.copyWith(color: palette.textSecondary),
              ),
            ),
          ),
          const Spacer(),
        ],
      ),
    );
  }
}

class _PageIndicator extends StatelessWidget {
  const _PageIndicator({required this.currentPage, required this.pageCount});

  final int currentPage;
  final int pageCount;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Row(
      mainAxisAlignment: MainAxisAlignment.center,
      children: List.generate(pageCount, (index) {
        final selected = index == currentPage;
        return AnimatedContainer(
          duration: const Duration(milliseconds: 250),
          width: selected ? 28 : 7,
          height: 7,
          margin: const EdgeInsets.symmetric(horizontal: 4),
          decoration: BoxDecoration(
            color: selected ? palette.kumkum : palette.border,
            borderRadius: BorderRadius.circular(7),
          ),
        );
      }),
    );
  }
}

class _OnboardPage {
  const _OnboardPage({
    required this.icon,
    required this.title,
    required this.description,
  });

  final IconData icon;
  final String title;
  final String description;
}
