import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/config/app_config.dart';
import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_loading.dart';
import '../../../../core/widgets/app_content_surface.dart';
import '../../../../core/widgets/app_confirmation_dialog.dart';
import '../../../../core/widgets/app_profile_avatar.dart';
import '../../../auth/data/auth_repository.dart';
import '../../../auth/providers/auth_provider.dart';

class ProfileScreen extends ConsumerStatefulWidget {
  const ProfileScreen({super.key});

  @override
  ConsumerState<ProfileScreen> createState() => _ProfileScreenState();
}

class _ProfileScreenState extends ConsumerState<ProfileScreen> {
  bool loading = true;
  /// The profile request failed -- shown as a banner with a retry, instead of silently
  /// displaying the placeholder name as if it were the user's real profile.
  bool loadFailed = false;
  String name = 'BEST RIDE Customer';
  String email = '';
  String phone = '';
  String profileImageUrl = '';

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  Future<void> _load() async {
    loadFailed = false;
    final userId = await ref.read(secureStorageProvider).getUserId();
    if (userId != null && userId.isNotEmpty) {
      try {
        final profile =
            await ref.read(authRepositoryProvider).getUserProfile(userId);
        name = profile['name']?.toString().trim().isNotEmpty == true
            ? profile['name'].toString()
            : name;
        email = profile['email']?.toString().trim() ?? '';
        phone =
            (profile['phoneNumber'] ?? profile['phone'])?.toString().trim() ??
                '';
        final profileImage = profile['profileImage'];
        final imagePath = profileImage is Map
            ? profileImage['filePath']?.toString() ?? ''
            : '';
        profileImageUrl = AppConfig.resolveBookingUrl(imagePath);
      } catch (_) {
        loadFailed = true;
      }
    }
    if (mounted) setState(() => loading = false);
  }

  Future<void> _logout() async {
    final confirmed = await showAppConfirmationDialog(
      context: context,
      title: 'Log out of rider?',
      message: 'You will need to sign in again to access your bookings, '
          'wallet and profile.',
      confirmLabel: 'Log out',
      icon: Icons.logout_rounded,
      confirmIcon: Icons.logout_rounded,
      tone: AppConfirmationTone.danger,
    );
    if (!confirmed || !mounted) return;
    await ref.read(authStateProvider.notifier).logout();
    if (mounted) context.go('/login');
  }

  @override
  Widget build(BuildContext context) {
    if (loading) {
      return const Scaffold(
        body: AppLoadingState(label: 'Loading your profile...'),
      );
    }
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      body: SafeArea(
        bottom: false,
        child: AppContentSurface(
          child: ListView(
            padding: const EdgeInsets.fromLTRB(20, 12, 20, 16),
            children: [
              if (loadFailed) ...[
                Container(
                  padding: const EdgeInsets.fromLTRB(14, 10, 8, 10),
                  decoration: BoxDecoration(
                    color: palette.error.withValues(alpha: 0.08),
                    borderRadius: BorderRadius.circular(14),
                    border: Border.all(color: palette.error.withValues(alpha: 0.35)),
                  ),
                  child: Row(
                    children: [
                      Icon(Icons.error_outline_rounded, color: palette.error, size: 20),
                      const SizedBox(width: 10),
                      Expanded(
                        child: Text(
                          'We couldn\'t load your profile details.',
                          style: TextStyle(color: palette.textPrimary, fontSize: 13, fontWeight: FontWeight.w600),
                        ),
                      ),
                      TextButton(
                        onPressed: () {
                          setState(() => loading = true);
                          _load();
                        },
                        child: const Text('Retry'),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 12),
              ],
              InkWell(
                onTap: () =>
                    context.push('/profile-detail').then((_) => _load()),
                borderRadius: BorderRadius.circular(24),
                child: Ink(
                  padding: const EdgeInsets.all(20),
                  decoration: BoxDecoration(
                    color: palette.card,
                    borderRadius: BorderRadius.circular(24),
                    border: Border.all(color: palette.border),
                  ),
                  child: Row(
                    children: [
                      AppProfileAvatar(
                        name: name,
                        imageUrl: profileImageUrl,
                        radius: 36,
                        backgroundColor: palette.primarySoft,
                        foregroundColor: palette.primary,
                        fontSize: 28,
                      ),
                      const SizedBox(width: 16),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              name,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: TextStyle(
                                color: palette.textPrimary,
                                fontSize: 20,
                                fontWeight: FontWeight.w800,
                              ),
                            ),
                            if (email.isNotEmpty || phone.isNotEmpty) ...[
                              const SizedBox(height: 5),
                              Text(
                                email.isNotEmpty ? email : phone,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: TextStyle(
                                  color: palette.textSecondary,
                                  fontSize: 13,
                                ),
                              ),
                            ],
                            const SizedBox(height: 10),
                            Text(
                              'View and edit profile',
                              style: TextStyle(
                                color: palette.accent,
                                fontSize: 12,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ],
                        ),
                      ),
                      Icon(
                        Icons.chevron_right_rounded,
                        color: palette.textMuted,
                      ),
                    ],
                  ),
                ),
              ),
              const SizedBox(height: 24),
              const _SectionTitle(
                title: 'Quick actions',
                subtitle: 'Trips, payments and saved preferences',
              ),
              const SizedBox(height: 14),
              GridView.count(
                shrinkWrap: true,
                physics: const NeverScrollableScrollPhysics(),
                crossAxisCount: 4,
                crossAxisSpacing: 10,
                mainAxisSpacing: 10,
                childAspectRatio: 0.82,
                children: [
                  _ProfileShortcut(
                    icon: Icons.route_rounded,
                    color: palette.primary,
                    label: 'My Trips',
                    onTap: () => context.push('/my-trips'),
                  ),
                  _ProfileShortcut(
                    icon: Icons.account_balance_wallet_rounded,
                    color: palette.secondary,
                    label: 'Wallet',
                    onTap: () => context.push('/wallet'),
                  ),
                  _ProfileShortcut(
                    icon: Icons.bookmark_rounded,
                    color: palette.accent,
                    label: 'Places',
                    onTap: () => context.push('/saved-places'),
                  ),
                  _ProfileShortcut(
                    icon: Icons.local_offer_rounded,
                    color: palette.accentBlue,
                    label: 'Offers',
                    onTap: () => context.push('/offers'),
                  ),
                ],
              ),
              const SizedBox(height: 28),
              const _SectionTitle(title: 'Travel & safety'),
              const SizedBox(height: 12),
              _ProfileMenuGroup(
                children: [
                  _ProfileMenuTile(
                    icon: Icons.receipt_long_rounded,
                    label: 'Bookings',
                    subtitle: 'Upcoming and previous bookings',
                    onTap: () => context.go('/bookings'),
                  ),
                  _ProfileMenuTile(
                    icon: Icons.group_rounded,
                    label: 'Trusted contacts',
                    subtitle: 'Manage emergency contacts',
                    onTap: () => context.push('/trusted-contacts'),
                  ),
                  _ProfileMenuTile(
                    icon: Icons.shield_outlined,
                    label: 'Safety center',
                    subtitle: 'Travel safety tools and guidance',
                    onTap: () => context.push('/safety'),
                  ),
                ],
              ),
              const SizedBox(height: 26),
              const _SectionTitle(title: 'Account & preferences'),
              const SizedBox(height: 12),
              _ProfileMenuGroup(
                children: [
                  _ProfileMenuTile(
                    icon: Icons.manage_accounts_rounded,
                    label: 'Edit profile',
                    subtitle: 'Personal and contact details',
                    onTap: () =>
                        context.push('/edit-profile').then((_) => _load()),
                  ),
                  _ProfileMenuTile(
                    icon: Icons.notifications_outlined,
                    label: 'Notifications',
                    subtitle: 'Ride and account updates',
                    onTap: () => context.push('/notifications'),
                  ),
                  _ProfileMenuTile(
                    icon: Icons.palette_outlined,
                    label: 'Appearance',
                    subtitle: 'Theme mode and application colors',
                    onTap: () => context.push('/appearance'),
                  ),
                  _ProfileMenuTile(
                    icon: Icons.lock_outline_rounded,
                    label: 'Privacy',
                    subtitle: 'Privacy and account controls',
                    onTap: () => context.push('/privacy'),
                  ),
                ],
              ),
              const SizedBox(height: 26),
              const _SectionTitle(title: 'Help & legal'),
              const SizedBox(height: 12),
              _ProfileMenuGroup(
                children: [
                  _ProfileMenuTile(
                    icon: Icons.support_agent_rounded,
                    label: 'Help & support',
                    subtitle: 'Trip, payment and account help',
                    onTap: () => context.go('/support'),
                  ),
                  _ProfileMenuTile(
                    icon: Icons.help_outline_rounded,
                    label: 'FAQs',
                    subtitle: 'Answers to common questions',
                    onTap: () => context.push('/faq'),
                  ),
                  _ProfileMenuTile(
                    icon: Icons.contact_support_outlined,
                    label: 'Contact us',
                    subtitle: 'Talk to the rider team',
                    onTap: () => context.push('/contact-us'),
                  ),
                  _ProfileMenuTile(
                    icon: Icons.article_outlined,
                    label: 'Terms & conditions',
                    subtitle: 'Service terms and policies',
                    onTap: () => context.push('/terms'),
                  ),
                ],
              ),
              const SizedBox(height: 26),
              _ProfileMenuGroup(
                children: [
                  _ProfileMenuTile(
                    icon: Icons.delete_outline_rounded,
                    label: 'Delete account',
                    subtitle: 'Permanently remove your account',
                    danger: true,
                    onTap: () => context.push('/delete-account'),
                  ),
                ],
              ),
              const SizedBox(height: 18),
              OutlinedButton.icon(
                onPressed: _logout,
                style: OutlinedButton.styleFrom(
                  foregroundColor: palette.error,
                  side: BorderSide(
                    color: palette.error.withValues(alpha: 0.28),
                  ),
                  minimumSize: const Size.fromHeight(54),
                  backgroundColor: palette.error.withValues(alpha: 0.06),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(16),
                  ),
                ),
                icon: Icon(Icons.logout_rounded),
                label: Text(
                  'Logout',
                  style: TextStyle(fontWeight: FontWeight.w700),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _ProfileShortcut extends StatelessWidget {
  const _ProfileShortcut({
    required this.icon,
    required this.color,
    required this.label,
    required this.onTap,
  });

  final IconData icon;
  final Color color;
  final String label;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(18),
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 12),
        decoration: BoxDecoration(
          color: palette.card,
          borderRadius: BorderRadius.circular(18),
          border: Border.all(color: color.withValues(alpha: 0.13)),
        ),
        child: Column(
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            Container(
              width: 42,
              height: 42,
              decoration: BoxDecoration(
                color: color.withValues(alpha: 0.11),
                borderRadius: BorderRadius.circular(13),
              ),
              child: Icon(icon, size: 23, color: color),
            ),
            const SizedBox(height: 9),
            Text(
              label,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              textAlign: TextAlign.center,
              style: TextStyle(
                fontSize: 11,
                color: palette.textPrimary,
                fontWeight: FontWeight.w700,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _ProfileMenuTile extends StatelessWidget {
  const _ProfileMenuTile({
    required this.icon,
    required this.label,
    required this.subtitle,
    required this.onTap,
    this.danger = false,
  });

  final IconData icon;
  final String label;
  final String subtitle;
  final VoidCallback onTap;
  final bool danger;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return ListTile(
      onTap: onTap,
      minTileHeight: 70,
      contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 3),
      leading: Container(
        width: 42,
        height: 42,
        decoration: BoxDecoration(
          color: danger
              ? palette.error.withValues(alpha: 0.10)
              : palette.primarySoft,
          borderRadius: BorderRadius.circular(13),
        ),
        child: Icon(
          icon,
          color: danger ? palette.error : palette.primary,
          size: 22,
        ),
      ),
      title: Text(
        label,
        style: TextStyle(
          fontSize: 15,
          fontWeight: FontWeight.w700,
          color: danger ? palette.error : palette.textPrimary,
        ),
      ),
      subtitle: Text(
        subtitle,
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
        style: TextStyle(fontSize: 12, color: palette.textMuted),
      ),
      trailing: Icon(
        Icons.chevron_right_rounded,
        color: danger ? palette.error : palette.textMuted,
      ),
    );
  }
}

class _ProfileMenuGroup extends StatelessWidget {
  const _ProfileMenuGroup({required this.children});

  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Material(
      color: palette.card,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(20),
        side: BorderSide(color: palette.border),
      ),
      clipBehavior: Clip.antiAlias,
      child: Column(
        children: [
          for (var index = 0; index < children.length; index++) ...[
            children[index],
            if (index < children.length - 1)
              const Divider(height: 1, indent: 70),
          ],
        ],
      ),
    );
  }
}

class _SectionTitle extends StatelessWidget {
  const _SectionTitle({required this.title, this.subtitle});

  final String title;
  final String? subtitle;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          title,
          style: TextStyle(
            color: palette.textPrimary,
            fontSize: 17,
            fontWeight: FontWeight.w800,
          ),
        ),
        if (subtitle != null) ...[
          const SizedBox(height: 3),
          Text(
            subtitle!,
            style: TextStyle(
              color: palette.textMuted,
              fontSize: 12,
            ),
          ),
        ],
      ],
    );
  }
}
