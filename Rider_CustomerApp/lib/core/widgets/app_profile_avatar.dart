import 'package:flutter/material.dart';

class AppProfileAvatar extends StatelessWidget {
  const AppProfileAvatar({
    super.key,
    required this.name,
    required this.imageUrl,
    required this.radius,
    required this.backgroundColor,
    required this.foregroundColor,
    this.fontSize,
  });

  final String name;
  final String imageUrl;
  final double radius;
  final Color backgroundColor;
  final Color foregroundColor;
  final double? fontSize;

  @override
  Widget build(BuildContext context) {
    final fallback = ColoredBox(
      color: backgroundColor,
      child: Center(
        child: Text(
          name.trim().isEmpty ? 'R' : name.trim()[0].toUpperCase(),
          style: TextStyle(
            color: foregroundColor,
            fontSize: fontSize ?? radius * 0.78,
            fontWeight: FontWeight.w800,
          ),
        ),
      ),
    );

    return SizedBox.square(
      dimension: radius * 2,
      child: ClipOval(
        child: imageUrl.trim().isEmpty
            ? fallback
            : Image.network(
                imageUrl,
                fit: BoxFit.cover,
                errorBuilder: (_, __, ___) => fallback,
              ),
      ),
    );
  }
}
