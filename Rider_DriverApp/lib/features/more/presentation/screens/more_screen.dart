import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/theme/theme_controller.dart';
import '../../../../core/widgets/app_scroll_view.dart';
import '../../../../core/widgets/app_ui.dart';
import '../../../../core/widgets/common_notification_icon.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../../subscription/subscription_constants.dart';

class MoreScreen extends ConsumerWidget {
  const MoreScreen({super.key});

  static final _workItems = [
    _MoreItem('My Shifts', 'Duty hours', Icons.schedule_outlined, '/detail/shifts',
        AppColors.accentBlue),
    _MoreItem('Earnings', 'Daily payouts', Icons.bar_chart_rounded,
        '/detail/earnings', AppColors.accentBlue),
    _MoreItem('Performance', 'Ratings and missed rides', Icons.insights_rounded,
        '/detail/performance', AppColors.accentBlue),
    _MoreItem('Wallet', 'Transactions', Icons.account_balance_wallet_outlined,
        '/detail/wallet',  AppColors.accentBlue),
    _MoreItem('Alerts', 'Ride events', Icons.notifications_outlined,
        '/detail/notifications', AppColors.accentBlue),
    _MoreItem('Incentives', 'Bonus and rewards', Icons.emoji_events_outlined,
        '/detail/incentives', AppColors.accentBlue),
    _MoreItem(SubscriptionStrings.menuTitle, SubscriptionStrings.menuSubtitle,
        Icons.card_membership_outlined, SubscriptionRoutes.mySubscription, AppColors.accentBlue),
  ];

  static final _supportItems = [
    _MoreItem('Help and Support', 'Trip issues, app help and payments',
        Icons.support_agent_outlined, '/detail/help', AppColors.driverBlue),
    _MoreItem('Support Center', 'Raise and track support tickets',
        Icons.help_center_outlined, '/detail/support', AppColors.accentBlue),
    _MoreItem('Security Deposit', 'Deposit status and refund rules',
        Icons.security_outlined, '/detail/security-deposit',  AppColors.accentBlue),
    _MoreItem('Terms and Conditions', 'Driver platform agreement',
        Icons.article_outlined, '/detail/terms',  AppColors.accentBlue),
    _MoreItem('Privacy and Security', 'Data, login and account controls',
        Icons.privacy_tip_outlined, '/detail/privacy', AppColors.accentBlue),
    _MoreItem('Legal Compliance', 'Verification and regulatory details',
        Icons.gavel_outlined, '/detail/legal', AppColors.accentBlue),
  ];

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final auth = ref.watch(authStateProvider);
    final driverName = auth.user?.name?.trim();
    final displayName =
        driverName?.isNotEmpty == true ? driverName! : 'Driver Partner';
    final initials = displayName
        .split(' ')
        .where((part) => part.trim().isNotEmpty)
        .take(2)
        .map((part) => part[0].toUpperCase())
        .join();

    return Scaffold(
      backgroundColor: context.palette.background,
      body: SafeArea(
        bottom: false,
        child: Focus(
          autofocus: true,
          child: AppScrollView(
              // DriverShell's outer Scaffold already reserves space above
              // its bottomNavigationBar for this body.
              padding: const EdgeInsets.fromLTRB(16, 14, 16, 24),
              children: [
                _MoreHeader(
                  displayName: displayName,
                  initials: initials.isEmpty ? 'RD' : initials,
                  driverId: auth.driverId ?? '...',
                  onProfile: () => context.push('/profile'),
                ),
                const SizedBox(height: 16),
                _WorkGrid(items: _workItems),
                const AppSectionLabel(
                  'Appearance',
                  padding: EdgeInsets.fromLTRB(4, 22, 4, 8),
                ),
                const _AppearanceGroup(),
                const AppSectionLabel(
                  'Help and Compliance',
                  padding: EdgeInsets.fromLTRB(4, 22, 4, 8),
                ),
                _OptionGroup(items: _supportItems),
              ],
          ),
        ),
      ),
    );
  }
}

class _MoreHeader extends StatelessWidget {
  const _MoreHeader({
    required this.displayName,
    required this.initials,
    required this.driverId,
    required this.onProfile,
  });

  final String displayName;
  final String initials;
  final String driverId;
  final VoidCallback onProfile;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return GestureDetector(
      onTap: onProfile,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
        decoration: BoxDecoration(
          gradient: LinearGradient(
            colors: [palette.primaryDark, palette.primary],
            begin: Alignment.topLeft,
            end: Alignment.bottomRight,
          ),
          borderRadius: BorderRadius.circular(20),
          boxShadow: [
            BoxShadow(
              color: palette.primary.withValues(alpha: 0.25),
              blurRadius: 18,
              offset: const Offset(0, 6),
            ),
          ],
        ),
        child: Row(
          children: [
            Container(
              width: 46,
              height: 46,
              decoration: BoxDecoration(
                color: Colors.white.withValues(alpha: 0.18),
                shape: BoxShape.circle,
                border: Border.all(
                  color: Colors.white.withValues(alpha: 0.5),
                  width: 2,
                ),
              ),
              alignment: Alignment.center,
              child: Text(
                initials,
                style: const TextStyle(
                  color: Colors.white,
                  fontSize: 16,
                  fontWeight: FontWeight.w900,
                ),
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    displayName,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(
                      color: Colors.white,
                      fontSize: 16,
                      fontWeight: FontWeight.w900,
                    ),
                  ),
                  const SizedBox(height: 3),
                  Container(
                    padding: const EdgeInsets.symmetric(
                        horizontal: 8, vertical: 2),
                    decoration: BoxDecoration(
                      color: Colors.white.withValues(alpha: 0.15),
                      borderRadius: BorderRadius.circular(20),
                    ),
                    child: Text(
                      'Driver Partner · ID: $driverId',
                      style: TextStyle(
                        color: Colors.white.withValues(alpha: 0.85),
                        fontSize: 10,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(width: 8),
            CommonNotificationIcon(
              iconColor: Colors.white,
              backgroundColor: Colors.white.withValues(alpha: 0.18),
            ),
          ],
        ),
      ),
    );
  }
}
class _WorkGrid extends StatelessWidget {
  const _WorkGrid({required this.items});

  final List<_MoreItem> items;

  @override
  Widget build(BuildContext context) {
    return GridView.builder(
      shrinkWrap: true,
      primary: false,
      physics: const NeverScrollableScrollPhysics(),
      itemCount: items.length,
      gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
        crossAxisCount: 2,
        mainAxisSpacing: 10,
        crossAxisSpacing: 10,
        childAspectRatio: 1.72,
      ),
      itemBuilder: (context, index) => _WorkCard(item: items[index]),
    );
  }
}

class _WorkCard extends StatelessWidget {
  const _WorkCard({required this.item});

  final _MoreItem item;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return InkWell(
      onTap: () => context.push(item.route),
      borderRadius: BorderRadius.circular(AppRadius.cardLg),
      child: Container(
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(
          color: palette.card,
          borderRadius: BorderRadius.circular(AppRadius.cardLg),
          border: Border.all(color: palette.border),
          boxShadow: [
            BoxShadow(
              color: Colors.black.withValues(alpha: 0.03),
              blurRadius: 8,
              offset: const Offset(0, 2),
            ),
          ],
        ),
        child: Row(
          children: [
            Container(
              width: 36,
              height: 36,
              decoration: BoxDecoration(
                color: item.color.withValues(alpha: 0.10),
                borderRadius: BorderRadius.circular(AppRadius.cardSm),
              ),
              child: Icon(item.icon, color: item.color, size: 18),
            ),
            const SizedBox(width: 10),
            Expanded(
              child: Column(
                mainAxisAlignment: MainAxisAlignment.center,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    item.title,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.titleSmall,
                  ),
                  const SizedBox(height: 2),
                  Text(
                    item.subtitle,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                          color: palette.textMuted,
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
}

class _AppearanceGroup extends StatelessWidget {
  const _AppearanceGroup();

  @override
  Widget build(BuildContext context) {
    return const AppMenuGroup(
      children: [
        _ThemeModeTile(),
        _ThemeStyleTile(),
      ],
    );
  }
}

class _ThemeModeTile extends ConsumerWidget {
  const _ThemeModeTile();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final mode = ref.watch(themeSettingsProvider).mode;
    final isDark = mode == ThemeMode.dark;
    return _ToggleTile(
      icon: isDark ? Icons.dark_mode_rounded : Icons.light_mode_rounded,
      color: AppColors.neutralSlate,
      title: 'Dark Mode',
      subtitle: isDark ? 'On' : 'Off',
      value: isDark,
      onChanged: (_) {
        ref.read(themeSettingsProvider.notifier).setThemeMode(
              isDark ? ThemeMode.light : ThemeMode.dark,
            );
      },
    );
  }
}

class _ThemeStyleTile extends ConsumerWidget {
  const _ThemeStyleTile();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final style = ref.watch(themeSettingsProvider).style;
    final styleNames = {
      AppThemeStyle.railConnect: 'Classic',
      AppThemeStyle.nextGen: 'Next Gen',
      AppThemeStyle.tourism: 'Tourism',
    };
    return ListTile(
      contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 2),
      leading:  _IconBox(
        icon: Icons.palette_outlined,
        color: AppColors.accentBlue,
      ),
      title: Text('App Theme', style: Theme.of(context).textTheme.titleSmall),
      subtitle: Text(styleNames[style] ?? 'Classic'),
      trailing: DropdownButton<AppThemeStyle>(
        value: style,
        underline: const SizedBox.shrink(),
        isDense: true,
        borderRadius: BorderRadius.circular(14),
        elevation: 3,
        icon: Icon(Icons.expand_more_rounded, color: palette.textMuted, size: 18),
        style: Theme.of(context).textTheme.labelMedium?.copyWith(
              color: palette.textPrimary,
            ),
        onChanged: (next) {
          if (next != null) {
            ref.read(themeSettingsProvider.notifier).setThemeStyle(next);
          }
        },
        items: const [
          DropdownMenuItem(
            value: AppThemeStyle.railConnect,
            child: Text('Classic'),
          ),
          DropdownMenuItem(
            value: AppThemeStyle.nextGen,
            child: Text('Next Gen'),
          ),
          DropdownMenuItem(
            value: AppThemeStyle.tourism,
            child: Text('Tourism'),
          ),
        ],
      ),
    );
  }
}

class _OptionGroup extends StatelessWidget {
  const _OptionGroup({required this.items});

  final List<_MoreItem> items;

  @override
  Widget build(BuildContext context) {
    return AppMenuGroup(
      children: [
        for (final item in items) _OptionTile(item: item),
      ],
    );
  }
}

class _OptionTile extends StatelessWidget {
  const _OptionTile({required this.item});

  final _MoreItem item;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return ListTile(
      contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 5),
      leading: _IconBox(icon: item.icon, color: item.color),
      title: Text(item.title, style: Theme.of(context).textTheme.titleSmall),
      subtitle: Text(
        item.subtitle,
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
      ),
      trailing: Icon(Icons.chevron_right_rounded, color: palette.textMuted),
      onTap: () => context.push(item.route),
    );
  }
}

class _ToggleTile extends StatelessWidget {
  const _ToggleTile({
    required this.icon,
    required this.color,
    required this.title,
    required this.subtitle,
    required this.value,
    required this.onChanged,
  });

  final IconData icon;
  final Color color;
  final String title;
  final String subtitle;
  final bool value;
  final ValueChanged<bool> onChanged;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 2),
      leading: _IconBox(icon: icon, color: color),
      title: Text(title, style: Theme.of(context).textTheme.titleSmall),
      subtitle: Text(subtitle),
      trailing: Switch(
        value: value,
        onChanged: onChanged,
        activeThumbColor: AppColors.primary,
        materialTapTargetSize: MaterialTapTargetSize.shrinkWrap,
      ),
    );
  }
}

class _IconBox extends StatelessWidget {
  const _IconBox({required this.icon, required this.color});

  final IconData icon;
  final Color color;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: 36,
      height: 36,
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.10),
        borderRadius: BorderRadius.circular(AppRadius.cardSm),
      ),
      child: Icon(icon, color: color, size: 18),
    );
  }
}

class _MoreItem {
  const _MoreItem(this.title, this.subtitle, this.icon, this.route, this.color);

  final String title;
  final String subtitle;
  final IconData icon;
  final String route;
  final Color color;
}



