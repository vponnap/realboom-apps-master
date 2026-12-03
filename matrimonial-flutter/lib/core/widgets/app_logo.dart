import 'dart:math' as math;

import 'package:flutter/material.dart';

import '../theme/app_theme.dart';

/// The Pasupu Kumkuma mark: a turmeric (pasupu) disc and a kumkum disc
/// overlapping like the two auspicious pastes applied together at a
/// wedding — the overlap blends into a warm marigold tone, read as "two
/// lives joining." Rendered entirely with [CustomPainter] as a jeweled
/// medallion (radial-gradient discs, a soft colored shadow, a double gold
/// ring, and a small sparkle seal) rather than flat shapes, for a more
/// premium feel — no image asset.
class AppLogo extends StatelessWidget {
  const AppLogo({super.key, this.size = 64});

  final double size;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: size,
      height: size,
      child: CustomPaint(painter: _AppLogoPainter()),
    );
  }
}

class _AppLogoPainter extends CustomPainter {
  @override
  void paint(Canvas canvas, Size size) {
    final center = Offset(size.width / 2, size.height / 2);
    final ringRadius = size.width * 0.49;
    final discRadius = size.width * 0.34;
    final offset = size.width * 0.145;

    // Soft colored shadow beneath the whole medallion.
    canvas.drawCircle(
      center.translate(0, size.height * 0.045),
      ringRadius * 0.94,
      Paint()
        ..color = AppColors.kumkumDark.withValues(alpha: 0.28)
        ..maskFilter = MaskFilter.blur(BlurStyle.normal, size.width * 0.06),
    );

    // Outer gold ring, then a fainter hairline inner ring.
    canvas.drawCircle(
      center,
      ringRadius,
      Paint()
        ..color = AppColors.haldi
        ..style = PaintingStyle.stroke
        ..strokeWidth = size.width * 0.032,
    );
    canvas.drawCircle(
      center,
      ringRadius - size.width * 0.05,
      Paint()
        ..color = AppColors.haldi.withValues(alpha: 0.45)
        ..style = PaintingStyle.stroke
        ..strokeWidth = size.width * 0.012,
    );

    final kumkumCenter = center.translate(-offset, 0);
    final pasupuCenter = center.translate(offset, 0);

    canvas.drawCircle(
      kumkumCenter,
      discRadius,
      Paint()
        ..shader =
            RadialGradient(
              center: const Alignment(-0.35, -0.35),
              colors: [
                AppColors.kumkumLight,
                AppColors.kumkum,
                AppColors.kumkumDark,
              ],
              stops: const [0.0, 0.62, 1.0],
            ).createShader(
              Rect.fromCircle(center: kumkumCenter, radius: discRadius),
            ),
    );

    // Pasupu disc slightly transparent so the overlap lens blends into a
    // warm marigold tone via normal alpha compositing.
    canvas.drawCircle(
      pasupuCenter,
      discRadius,
      Paint()
        ..shader =
            RadialGradient(
              center: const Alignment(-0.35, -0.35),
              colors: [
                Color.lerp(
                  AppColors.pasupu,
                  Colors.white,
                  0.4,
                )!.withValues(alpha: 0.92),
                AppColors.pasupu.withValues(alpha: 0.92),
                AppColors.pasupuDark.withValues(alpha: 0.92),
              ],
              stops: const [0.0, 0.62, 1.0],
            ).createShader(
              Rect.fromCircle(center: pasupuCenter, radius: discRadius),
            ),
    );

    _drawSparkle(
      canvas,
      center.translate(0, -ringRadius * 0.98),
      size.width * 0.052,
    );
  }

  void _drawSparkle(Canvas canvas, Offset at, double armLength) {
    final paint = Paint()..color = AppColors.haldi;
    final path = Path();
    for (var i = 0; i < 4; i++) {
      final angle = i * math.pi / 2;
      final tip = at.translate(
        math.cos(angle) * armLength,
        math.sin(angle) * armLength,
      );
      final side1 = at.translate(
        math.cos(angle + math.pi / 2) * armLength * 0.22,
        math.sin(angle + math.pi / 2) * armLength * 0.22,
      );
      final side2 = at.translate(
        math.cos(angle - math.pi / 2) * armLength * 0.22,
        math.sin(angle - math.pi / 2) * armLength * 0.22,
      );
      path
        ..moveTo(side1.dx, side1.dy)
        ..lineTo(tip.dx, tip.dy)
        ..lineTo(side2.dx, side2.dy)
        ..lineTo(at.dx, at.dy)
        ..close();
    }
    canvas.drawPath(path, paint);
    canvas.drawCircle(at, armLength * 0.16, paint);
  }

  @override
  bool shouldRepaint(covariant _AppLogoPainter oldDelegate) => false;
}

/// Renders [AppLogo] to a square PNG at [pixelSize] — used by the one-off
/// app-icon generation script (see tool/generate_app_icon.dart), never at
/// app runtime.
class AppLogoIconTarget extends StatelessWidget {
  const AppLogoIconTarget({super.key, required this.pixelSize});

  final double pixelSize;

  @override
  Widget build(BuildContext context) {
    return RepaintBoundary(
      child: Container(
        width: pixelSize,
        height: pixelSize,
        color: AppColors.background,
        alignment: Alignment.center,
        child: AppLogo(size: pixelSize * 0.82),
      ),
    );
  }
}
