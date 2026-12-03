import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/screenshot_ui.dart';

class BookingsHubScreen extends StatelessWidget {
  const BookingsHubScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: context.palette.background,
      body: SafeArea(
        child: Column(
          children: [
            ScreenshotPageHeader(
              title: 'Bookings',
              onBack: () => context.go('/home'),
            ),
            Expanded(
              child: ListView(
                padding: const EdgeInsets.fromLTRB(22, 16, 22, 24),
                children: [
                  _BookingTypeCard(
                    title: 'Cab Bookings',
                    subtitle:
                        'Check your past and scheduled station\ncab rides anytime.',
                    icon: Icons.local_taxi_rounded,
                    color: AppColors.uiFFF5C400,
                    onView: () => context.push('/my-trips'),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _BookingTypeCard extends StatelessWidget {
  const _BookingTypeCard({
    required this.title,
    required this.subtitle,
    required this.icon,
    required this.color,
    required this.onView,
  });

  final String title;
  final String subtitle;
  final IconData icon;
  final Color color;
  final VoidCallback onView;

  @override
  Widget build(BuildContext context) {
    return Container(
      height: 205,
      padding: const EdgeInsets.fromLTRB(22, 22, 16, 0),
      decoration: BoxDecoration(
        color: AppColors.white,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: AppColors.uiFFDDDDDD),
      ),
      child: Stack(
        children: [
          Positioned(
            right: -4,
            bottom: 8,
            child: Icon(icon, size: 116, color: color),
          ),
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                title,
                style: TextStyle(
                  fontSize: 18,
                  fontWeight: FontWeight.w600,
                  color: AppColors.black,
                ),
              ),
              const SizedBox(height: 8),
              Text(
                subtitle,
                style: TextStyle(
                  fontSize: 13,
                  height: 1.4,
                  color: AppColors.uiFF444444,
                ),
              ),
              const Spacer(),
              SizedBox(
                width: 200,
                height: 70,
                child: FilledButton(
                  onPressed: onView,
                  style: FilledButton.styleFrom(
                    backgroundColor: AppColors.primary,
                    shape: const RoundedRectangleBorder(
                      borderRadius: BorderRadius.vertical(
                        top: Radius.circular(12),
                      ),
                    ),
                  ),
                  child: Text('View'),
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
