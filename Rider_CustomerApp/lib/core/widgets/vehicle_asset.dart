import 'package:flutter/material.dart';

String vehicleAssetPath(String? vehicleType) {
  final value =
      (vehicleType ?? '').toLowerCase().replaceAll(RegExp(r'[^a-z]'), '');
  if (value.contains('bike') || value.contains('motor')) {
    return 'assets/images/Bike.jpg';
  }
  if (value.contains('auto') || value.contains('rickshaw')) {
    return 'assets/images/Auto.jpg';
  }
  if (value.contains('battery') ||
      value.contains('electric') ||
      value.contains('ev')) {
    return 'assets/images/car EV.jpg';
  }
  if (value.contains('premium') || value.contains('luxury')) {
    return 'assets/images/car Premium.jpg';
  }
  if (value.contains('economy') || value.contains('mini')) {
    return 'assets/images/car Economy.jpg';
  }
  return 'assets/images/car.jpg';
}

class VehicleAsset extends StatelessWidget {
  const VehicleAsset({
    super.key,
    required this.vehicleType,
    this.width,
    this.height,
    this.borderRadius = const BorderRadius.all(Radius.circular(16)),
    this.fit = BoxFit.cover,
  });

  final String? vehicleType;
  final double? width;
  final double? height;
  final BorderRadius borderRadius;
  final BoxFit fit;

  @override
  Widget build(BuildContext context) {
    return ClipRRect(
      borderRadius: borderRadius,
      child: Image.asset(
        vehicleAssetPath(vehicleType),
        width: width,
        height: height,
        fit: fit,
        filterQuality: FilterQuality.medium,
        errorBuilder: (_, __, ___) => Container(
          width: width,
          height: height,
          color: Theme.of(context).colorScheme.surfaceContainerHighest,
          alignment: Alignment.center,
          child: Icon(
            Icons.local_taxi_rounded,
            color: Theme.of(context).colorScheme.primary,
          ),
        ),
      ),
    );
  }
}
