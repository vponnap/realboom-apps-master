import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_content_surface.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../../core/widgets/app_ui.dart';
import '../../data/offers_repository.dart';

class OffersScreen extends ConsumerWidget {
  const OffersScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          AppScreenHeader(
            title: 'Offers & Rewards',
            subtitle: 'Savings selected for your journeys',
            actions: [
              AppNotificationButton(
                onPressed: () => context.push('/notifications'),
              ),
            ],
          ),
          Expanded(
            child: AppContentSurface(
              child: ListView(
                keyboardDismissBehavior:
                    ScrollViewKeyboardDismissBehavior.onDrag,
                physics: const AlwaysScrollableScrollPhysics(),
                padding: EdgeInsets.fromLTRB(
                  20,
                  20,
                  20,
                  24 + MediaQuery.paddingOf(context).bottom,
                ),
                children: [
          _FeaturedOffer(onBook: () => context.push('/book-ride')),
          const SizedBox(height: 18),
          _SectionHeader(title: 'Available now', action: '4 offers'),
          const SizedBox(height: 10),
          _OfferCard(
            code: 'ride50',
            title: '50% off your next ride',
            subtitle: 'Valid on your next ride pickup up to ₹120.',
            icon: Icons.local_taxi_rounded,
            color: AppColors.primary,
            expires: 'Today',
          ),
          _OfferCard(
            code: 'UPI25',
            title: 'Pay with UPI and save',
            subtitle: 'Get ₹25 cashback when your ride is paid with UPI.',
            icon: Icons.qr_code_rounded,
            color: AppColors.success,
            expires: '3 days',
          ),
          _OfferCard(
            code: 'NIGHTSAFE',
            title: 'Late night safety benefit',
            subtitle: 'No cancellation fee on eligible late-night safety trips.',
            icon: Icons.shield_rounded,
            color: AppColors.railMaroon,
            expires: 'This week',
          ),
          const SizedBox(height: 12),
          _SectionHeader(title: 'Rewards', action: 'BEST RIDE Club'),
          const SizedBox(height: 10),
                  const _RewardsPanel(),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _FeaturedOffer extends StatelessWidget {
  const _FeaturedOffer({required this.onBook});

  final VoidCallback onBook;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        gradient: LinearGradient(
          colors: [palette.primaryDark, palette.primary, palette.secondary],
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
        borderRadius: BorderRadius.circular(16),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
            decoration: BoxDecoration(
              color: AppColors.white.withValues(alpha: 0.14),
              borderRadius: BorderRadius.circular(99),
            ),
            child: Text(
              'BEST RIDE OFFERS',
              style: TextStyle(color: AppColors.white, fontWeight: FontWeight.w900),
            ),
          ),
          const SizedBox(height: 18),
          Text(
            'Book your ride before the rush',
            style: TextStyle(
              fontSize: 22,
              color: AppColors.white,
              fontWeight: FontWeight.w900,
              height: 1.1,
            ),
          ),
          const SizedBox(height: 8),
          Text(
            'Priority pickup wherever you are, live driver tracking, and saved pickup points.',
            style: TextStyle(
              fontSize: 14,
              color: AppColors.uiDCFFFFFF,
              fontWeight: FontWeight.w600,
            ),
          ),
          const SizedBox(height: 18),
          FilledButton.icon(
            onPressed: onBook,
            style: FilledButton.styleFrom(
              backgroundColor: AppColors.white,
              foregroundColor: palette.primary,
            ),
            icon: Icon(Icons.local_taxi_rounded),
            label: Text('Book ride'),
          ),
        ],
      ),
    );
  }
}

class _OfferCard extends StatelessWidget {
  _OfferCard({
    required this.code,
    required this.title,
    required this.subtitle,
    required this.icon,
    required this.color,
    required this.expires,
  });

  final String code;
  final String title;
  final String subtitle;
  final IconData icon;
  final Color color;
  final String expires;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      margin: const EdgeInsets.only(bottom: 12),
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: palette.border),
      ),
      child: Row(
        children: [
          Container(
            width: 48,
            height: 48,
            decoration: BoxDecoration(
              color: color.withValues(alpha: 0.10),
              borderRadius: BorderRadius.circular(12),
            ),
            child: Icon(icon, color: color),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(title, style: TextStyle(fontWeight: FontWeight.w900)),
                const SizedBox(height: 3),
                Text(
                  subtitle,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                    fontSize: 12,
                    color: palette.textSecondary,
                    fontWeight: FontWeight.w600,
                  ),
                ),
                const SizedBox(height: 10),
                Row(
                  children: [
                    _CodeChip(code: code),
                    const SizedBox(width: 8),
                    Text(
                      'Expires $expires',
                      style: TextStyle(
                      fontSize: 11,
                      color: palette.textMuted,
                      fontWeight: FontWeight.w700,
                    ),
                    ),
                  ],
                ),
              ],
            ),
          ),
          Icon(Icons.copy_rounded, color: palette.textMuted),
        ],
      ),
    );
  }
}

class _CodeChip extends StatelessWidget {
  const _CodeChip({required this.code});

  final String code;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 5),
      decoration: BoxDecoration(
        color: palette.secondarySoft,
        borderRadius: BorderRadius.circular(6),
      ),
      child: Text(
        code,
        style: TextStyle(
          color: palette.secondary,
          fontWeight: FontWeight.w900,
          fontSize: 12,
        ),
      ),
    );
  }
}

class _RewardsPanel extends StatelessWidget {
  const _RewardsPanel();

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: palette.border),
      ),
      child: const Row(
        children: [
          Icon(Icons.workspace_premium_rounded, color: AppColors.railGold, size: 34),
          SizedBox(width: 12),
          Expanded(
            child: Text(
              'Complete 5 rides to unlock priority support, station pickup coupons, and referral rewards.',
              style: TextStyle(fontWeight: FontWeight.w700),
            ),
          ),
        ],
      ),
    );
  }
}

class _SectionHeader extends StatelessWidget {
  const _SectionHeader({required this.title, required this.action});

  final String title;
  final String action;

  @override
  Widget build(BuildContext context) {
    return AppSectionHeader(
      title: title,
      action: action,
    );
  }
}
