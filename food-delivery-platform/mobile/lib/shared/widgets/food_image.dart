import 'dart:convert';
import 'package:flutter/material.dart';
import '../../core/constants/api_constants.dart';
import '../../core/theme/app_colors.dart';

class FoodImage extends StatelessWidget {
  const FoodImage(
    this.source, {
    this.width,
    this.height = 100,
    this.fit = BoxFit.cover,
    this.fallbackLabel = '',
    super.key,
  });
  final String source;
  final double? width;
  final double height;
  final BoxFit fit;
  final String fallbackLabel;

  IconData _fallbackIcon() {
    final label = fallbackLabel.toLowerCase();
    if (label.contains('pizza')) return Icons.local_pizza_rounded;
    if (label.contains('biryani') || label.contains('rice')) {
      return Icons.rice_bowl_rounded;
    }
    if (label.contains('burger')) return Icons.lunch_dining_rounded;
    if (label.contains('chinese') || label.contains('noodle')) {
      return Icons.ramen_dining_rounded;
    }
    if (label.contains('dessert') ||
        label.contains('sweet') ||
        label.contains('cake')) {
      return Icons.cake_rounded;
    }
    if (label.contains('healthy') ||
        label.contains('salad') ||
        label.contains('veg')) {
      return Icons.eco_rounded;
    }
    return Icons.restaurant_rounded;
  }

  @override
  Widget build(BuildContext context) {
    Widget fallback() => Container(
      width: width,
      height: height,
      color: AppColors.primarySurface,
      child: Icon(_fallbackIcon(), color: AppColors.primary, size: 32),
    );
    if (source.isEmpty) return fallback();
    if (source.startsWith('data:image/')) {
      try {
        return Image.memory(
          base64Decode(source.split(',').last),
          width: width,
          height: height,
          fit: fit,
          errorBuilder: (_, __, ___) => fallback(),
        );
      } on FormatException {
        return fallback();
      }
    }
    if (source.startsWith('assets/')) {
      return Image.asset(
        source,
        width: width,
        height: height,
        fit: fit,
        errorBuilder: (_, __, ___) => fallback(),
      );
    }
    final url =
        source.startsWith('/') ? '${ApiConstants.baseUrl}$source' : source;
    return Image.network(
      url,
      width: width,
      height: height,
      fit: fit,
      errorBuilder: (_, __, ___) => fallback(),
    );
  }
}
