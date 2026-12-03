import 'package:flutter/material.dart';

import '../theme/app_theme.dart';
import 'app_back_navigation.dart';
import 'app_screen_header.dart';

class ScreenshotBackButton extends StatelessWidget {
  const ScreenshotBackButton({super.key, this.onPressed});

  final VoidCallback? onPressed;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: AppColors.white,
      shape: const CircleBorder(),
      elevation: 4,
      shadowColor: AppColors.black26,
      child: IconButton(
        onPressed: onPressed ?? () => navigateBack(context),
        icon: Icon(Icons.arrow_back_ios_new_rounded, size: 20),
        color: AppColors.black,
      ),
    );
  }
}

class ScreenshotPrimaryButton extends StatelessWidget {
  const ScreenshotPrimaryButton({
    super.key,
    required this.label,
    required this.onPressed,
    this.icon,
  });

  final String label;
  final VoidCallback? onPressed;
  final IconData? icon;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: double.infinity,
      height: 58,
      child: FilledButton.icon(
        onPressed: onPressed,
        icon: icon == null ? const SizedBox.shrink() : Icon(icon),
        label: Text(label),
        style: FilledButton.styleFrom(
          backgroundColor: context.palette.primary,
          foregroundColor: AppColors.white,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(18),
          ),
          textStyle: TextStyle(
            fontSize: 16,
            fontWeight: FontWeight.w600,
          ),
        ),
      ),
    );
  }
}

class ScreenshotPageHeader extends StatelessWidget {
  const ScreenshotPageHeader({
    super.key,
    required this.title,
    this.onBack,
  });

  final String title;
  final VoidCallback? onBack;

  @override
  Widget build(BuildContext context) {
    return AppScreenHeader(title: title, onBack: onBack);
  }
}
