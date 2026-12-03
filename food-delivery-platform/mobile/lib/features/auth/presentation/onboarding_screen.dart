import 'package:flutter/material.dart';

import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_spacing.dart';

class OnboardingScreen extends StatefulWidget {
  const OnboardingScreen({required this.onComplete, super.key});
  final Future<void> Function() onComplete;

  @override
  State<OnboardingScreen> createState() => _OnboardingScreenState();
}

class _OnboardingScreenState extends State<OnboardingScreen> {
  final controller = PageController();
  int page = 0;
  static const content = [
    (
      Icons.restaurant_menu,
      'Discover food\nyou love',
      'Explore nearby restaurants and thousands of delicious dishes.',
    ),
    (
      Icons.delivery_dining,
      'Fast delivery\nto your doorstep',
      'Order your favorites and track your food in real time.',
    ),
    (
      Icons.phonelink_lock,
      'Simple and secure\npayments',
      'Choose your preferred payment method and check out in seconds.',
    ),
  ];

  @override
  void dispose() {
    controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    body: SafeArea(
      child: Column(
        children: [
          Expanded(
            child: PageView.builder(
              controller: controller,
              onPageChanged: (value) => setState(() => page = value),
              itemCount: content.length,
              itemBuilder:
                  (_, index) => Padding(
                    padding: const EdgeInsets.all(AppSpacing.xxxl),
                    child: Column(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: [
                        CircleAvatar(
                          radius: 90,
                          backgroundColor: AppColors.accentSurface,
                          child: Icon(
                            content[index].$1,
                            size: 100,
                            color: AppColors.accent,
                          ),
                        ),
                        const SizedBox(height: AppSpacing.xxxl),
                        Text(
                          content[index].$2,
                          textAlign: TextAlign.center,
                          style: Theme.of(context).textTheme.headlineSmall,
                        ),
                        const SizedBox(height: AppSpacing.md),
                        Text(
                          content[index].$3,
                          textAlign: TextAlign.center,
                          style: Theme.of(context).textTheme.bodyLarge
                              ?.copyWith(color: AppColors.textSecondary),
                        ),
                      ],
                    ),
                  ),
            ),
          ),
          Row(
            mainAxisAlignment: MainAxisAlignment.center,
            children: List.generate(
              3,
              (i) => AnimatedContainer(
                duration: const Duration(milliseconds: 200),
                margin: const EdgeInsets.all(AppSpacing.xs),
                width: i == page ? 18 : 6,
                height: 6,
                decoration: BoxDecoration(
                  color: i == page ? AppColors.primary : AppColors.border,
                  borderRadius: BorderRadius.circular(10),
                ),
              ),
            ),
          ),
          Padding(
            padding: const EdgeInsets.all(AppSpacing.xxl),
            child: Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                TextButton(
                  onPressed: widget.onComplete,
                  child: const Text('Skip'),
                ),
                FilledButton(
                  style: FilledButton.styleFrom(
                    backgroundColor: AppColors.accent,
                  ),
                  onPressed: () async {
                    if (page < content.length - 1) {
                      await controller.nextPage(
                        duration: const Duration(milliseconds: 250),
                        curve: Curves.easeOut,
                      );
                    } else {
                      await widget.onComplete();
                    }
                  },
                  child: Text(
                    page == content.length - 1 ? 'Get started' : 'Next',
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    ),
  );
}
