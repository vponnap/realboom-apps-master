import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';

import '../theme/app_theme.dart';

class riderWordmark extends StatelessWidget {
  const riderWordmark({
    super.key,
    this.fontSize = 38,
    this.center = true,
  });

  final double fontSize;
  final bool center;

  @override
  Widget build(BuildContext context) {
    final style = GoogleFonts.fredoka(
      fontSize: fontSize,
      height: 1,
      fontWeight: FontWeight.w700,
      letterSpacing: -1.8,
    );
    final row = Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Text('BEST ', style: style.copyWith(color: AppColors.black)),
        ShaderMask(
          blendMode: BlendMode.srcIn,
          shaderCallback: (bounds) => const LinearGradient(
            begin: Alignment.topLeft,
            end: Alignment.bottomRight,
            colors: [Color(0xFFF2C94C), Color(0xFFB8860B)],
          ).createShader(bounds),
          child: Text('RIDE', style: style.copyWith(color: Colors.white)),
        ),
      ],
    );
    return Semantics(
      label: 'BEST RIDE',
      image: true,
      child: center ? Center(child: row) : row,
    );
  }
}

class riderTravelSkyline extends StatelessWidget {
  const riderTravelSkyline({
    super.key,
    required this.lineColor,
    required this.trainColor,
    required this.accentColor,
    required this.windowColor,
  });

  final Color lineColor;
  final Color trainColor;
  final Color accentColor;
  final Color windowColor;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      height: 118,
      width: double.infinity,
      child: CustomPaint(
        painter: _TravelSkylinePainter(
          lineColor: lineColor,
          trainColor: trainColor,
          accentColor: accentColor,
          windowColor: windowColor,
        ),
      ),
    );
  }
}

class _TravelSkylinePainter extends CustomPainter {
  const _TravelSkylinePainter({
    required this.lineColor,
    required this.trainColor,
    required this.accentColor,
    required this.windowColor,
  });

  final Color lineColor;
  final Color trainColor;
  final Color accentColor;
  final Color windowColor;

  @override
  void paint(Canvas canvas, Size size) {
    final line = Paint()
      ..color = lineColor
      ..style = PaintingStyle.stroke
      ..strokeWidth = 1.2;
    final train = Paint()
      ..color = trainColor
      ..style = PaintingStyle.fill;
    final orange = Paint()
      ..color = accentColor
      ..style = PaintingStyle.fill;

    final base = size.height - 22;
    canvas.drawLine(
        Offset.zero.translate(0, base), Offset(size.width, base), line);
    for (var x = 12.0; x < size.width; x += 42) {
      final double height = (22 + ((x ~/ 42) % 3) * 9).toDouble();
      canvas.drawRect(Rect.fromLTWH(x, base - height, 24, height), line);
      canvas.drawArc(
        Rect.fromLTWH(x + 5, base - height - 10, 14, 16),
        3.14,
        3.14,
        false,
        line,
      );
    }

    final body = RRect.fromRectAndRadius(
      Rect.fromLTWH(0, base - 8, 192, 30),
      const Radius.circular(5),
    );
    canvas.drawRRect(body, train);
    final nose = Path()
      ..moveTo(190, base - 8)
      ..quadraticBezierTo(222, base + 3, 230, base + 22)
      ..lineTo(188, base + 22)
      ..close();
    canvas.drawPath(nose, orange);
    for (var x = 16.0; x < 174; x += 34) {
      canvas.drawRRect(
        RRect.fromRectAndRadius(
          Rect.fromLTWH(x, base - 3, 24, 10),
          const Radius.circular(2),
        ),
        Paint()..color = windowColor,
      );
    }
  }

  @override
  bool shouldRepaint(covariant _TravelSkylinePainter oldDelegate) {
    return lineColor != oldDelegate.lineColor ||
        trainColor != oldDelegate.trainColor ||
        accentColor != oldDelegate.accentColor ||
        windowColor != oldDelegate.windowColor;
  }
}
