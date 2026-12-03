import 'package:flutter/material.dart';
import '../../core/theme/app_colors.dart';

class FoodoraBrand extends StatelessWidget {
  const FoodoraBrand({this.light = false, super.key});
  final bool light;
  @override
  Widget build(BuildContext context) => Column(
    mainAxisSize: MainAxisSize.min,
    children: [
      Transform.rotate(
        angle: -.45,
        child: Icon(
          Icons.eco_rounded,
          size: 76,
          color: light ? Colors.white : AppColors.accent,
        ),
      ),
      Text(
        'Foodora',
        style: TextStyle(
          fontSize: 38,
          letterSpacing: -1.5,
          fontWeight: FontWeight.w800,
          color: light ? Colors.white : AppColors.primaryDark,
        ),
      ),
      const SizedBox(height: 6),
      Text(
        'Good food, delivered fast.',
        style: TextStyle(
          color: light ? Colors.white70 : AppColors.textSecondary,
        ),
      ),
    ],
  );
}

class FoodoraSplash extends StatelessWidget {
  const FoodoraSplash({super.key});
  @override
  Widget build(BuildContext context) => Scaffold(
    body: Container(
      width: double.infinity,
      decoration: const BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: AppColors.gradientGreen,
        ),
      ),
      child: const Center(child: FoodoraBrand(light: true)),
    ),
  );
}

class FoodoraState extends StatelessWidget {
  const FoodoraState({
    required this.title,
    required this.message,
    this.icon = Icons.shopping_bag_outlined,
    this.action,
    this.actionLabel = 'Explore',
    super.key,
  });
  final String title, message, actionLabel;
  final IconData icon;
  final VoidCallback? action;
  @override
  Widget build(BuildContext context) => Center(
    child: Padding(
      padding: const EdgeInsets.all(32),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Container(
            width: 120,
            height: 120,
            decoration: const BoxDecoration(
              color: AppColors.primarySurface,
              shape: BoxShape.circle,
            ),
            child: Icon(icon, size: 52, color: AppColors.primary),
          ),
          const SizedBox(height: 24),
          Text(
            title,
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.titleLarge,
          ),
          const SizedBox(height: 8),
          Text(
            message,
            textAlign: TextAlign.center,
            style: const TextStyle(color: AppColors.textSecondary),
          ),
          if (action != null) ...[
            const SizedBox(height: 28),
            SizedBox(
              width: double.infinity,
              child: FilledButton(onPressed: action, child: Text(actionLabel)),
            ),
          ],
        ],
      ),
    ),
  );
}
