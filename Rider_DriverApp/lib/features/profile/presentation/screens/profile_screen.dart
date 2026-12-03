import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/theme/theme_controller.dart';
import '../../../../core/widgets/app_confirmation_dialog.dart';
import '../../../../core/widgets/app_scroll_view.dart';
import '../../../../core/validation/person_name.dart';
import '../../../auth/providers/auth_provider.dart';

// ─────────────────────────────────────────────────────────────────────────────
// Screen
// ─────────────────────────────────────────────────────────────────────────────

class ProfileScreen extends ConsumerWidget {
  const ProfileScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final auth = ref.watch(authStateProvider);
    final palette = context.palette;
    final driverName = auth.user?.name?.trim();
    final name = driverName?.isNotEmpty == true ? driverName! : 'BEST RIDE Driver';
    // The profile's number first: an email or Google sign-in has no phone of its own.
    final phone = auth.displayPhone ?? 'Mobile not added';

    Future<void> logout() async {
      final confirm = await showAppConfirmationDialog(
        context: context,
        title: 'Sign Out',
        message: 'Are you sure you want to sign out of your driver account?',
        confirmLabel: 'Sign Out',
        confirmIcon: Icons.logout_rounded,
        icon: Icons.logout_rounded,
        tone: AppConfirmationTone.danger,
        barrierDismissible: false,
      );
      if (!confirm) return;
      await ref.read(authStateProvider.notifier).logout();
      if (context.mounted) context.go('/login');
    }

    return Scaffold(
      backgroundColor: palette.background,
      body: SafeArea(
        bottom: false,
        child: AppScrollView(
          // DriverShell's outer Scaffold already reserves space above its
          // bottomNavigationBar for this body.
          padding: const EdgeInsets.only(bottom: 8),
          children: [
            const SizedBox(height: 8),
            // ── Avatar + name ────────────────────────────────────────────
            _AvatarHeader(
              name: name,
              phone: phone,
              profileImageUrl: auth.user?.profileImageUrl,
              authHeaders: auth.authHeaders,
              onTap: () => context.push('/edit-profile'),
            ),

            const SizedBox(height: 18),

            // ── Stats row ────────────────────────────────────────────────
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 16),
              child: _StatsRow(
                stats: [
                  (
                    value: 'View',
                    label: 'Performance',
                    icon: Icons.star_rounded,
                    color: palette.ratingGold,
                    onTap: () => context.push('/detail/performance'),
                  ),
                  (
                    value: '24x7',
                    label: 'Support',
                    icon: Icons.headset_mic_rounded,
                    color: palette.driverBlue,
                    onTap: () => context.push('/detail/support'),
                  ),
                  (
                    value: auth.isOnboardingRejected
                        ? 'Rejected'
                        : auth.isOnboardingPending
                            ? 'Pending'
                            : 'Verified',
                    label: 'KYC',
                    icon: Icons.verified_rounded,
                    color: auth.isOnboardingRejected
                        ? palette.error
                        : auth.isOnboardingPending
                            ? palette.warning
                            : palette.statusGreen,
                    onTap: () => context.push('/detail/kyc'),
                  ),
                ],
              ),
            ),

            // ── DRIVER ESSENTIALS ────────────────────────────────────────
            const _SectionLabel('Driver Essentials'),
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 16),
              child: _MenuGroup(children: [
                _MenuTile(
                  icon: Icons.verified_user_outlined,
                  color: palette.statusGreen,
                  title: 'KYC Details',
                  subtitle: 'Identity, vehicle, activation status',
                  onTap: () => context.push('/detail/kyc'),
                ),
                _MenuTile(
                  icon: Icons.account_balance_outlined,
                  color: palette.driverBlue,
                  title: 'Bank Details',
                  subtitle: 'Linked account for earnings withdrawal',
                  onTap: () => context.push('/detail/bank'),
                ),
                _MenuTile(
                  icon: Icons.description_outlined,
                  color: palette.supportPurple,
                  title: 'My Documents',
                  subtitle: 'Licence, RC, insurance certificates',
                  onTap: () => context.push('/detail/documents'),
                ),
                _MenuTile(
                  icon: Icons.upload_file_outlined,
                  color: palette.accentBlue,
                  title: 'Upload Documents',
                  subtitle: 'Submit or update ID proofs',
                  onTap: () => context.push('/detail/upload-documents'),
                ),
                _MenuTile(
                  icon: Icons.mark_email_read_outlined,
                  color: palette.driverBlue,
                  title: 'Verify Email',
                  subtitle: 'Confirm an email address with an OTP',
                  onTap: () => context.push('/verify-email'),
                ),
              ]),
            ),

            // ── WORK & MONEY ──────────────────────────────────────────────
            const _SectionLabel('Work & Money'),
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 16),
              child: _MenuGroup(children: [
                _MenuTile(
                  icon: Icons.assignment_rounded,
                  color: palette.requestOrange,
                  title: 'Ride Requests',
                  subtitle: 'View and accept incoming requests',
                  onTap: () => context.push('/ride-requests'),
                ),
                _MenuTile(
                  icon: Icons.route_outlined,
                  color: palette.primary,
                  title: 'My Rides',
                  subtitle: 'Trip history, invoices, ratings',
                  onTap: () => context.go('/my-rides'),
                ),
                _MenuTile(
                  icon: Icons.bar_chart_rounded,
                  color: palette.statusGreen,
                  title: 'Earnings',
                  subtitle: 'Daily, weekly and monthly reports',
                  onTap: () => context.push('/detail/earnings'),
                ),
                _MenuTile(
                  icon: Icons.account_balance_wallet_outlined,
                  color: palette.requestOrange,
                  title: 'Wallet',
                  subtitle: 'Balance, payouts and transactions',
                  onTap: () => context.push('/detail/wallet'),
                ),
                _MenuTile(
                  icon: Icons.schedule_rounded,
                  color: palette.neutralSlate,
                  title: 'My Shifts',
                  subtitle: 'Active hours and session history',
                  onTap: () => context.push('/detail/shifts'),
                ),
                _MenuTile(
                  icon: Icons.star_rounded,
                  color: palette.ratingGold,
                  title: 'Performance',
                  subtitle: 'Rating, feedback and trip stats',
                  onTap: () => context.push('/detail/performance'),
                ),
                _MenuTile(
                  icon: Icons.local_offer_rounded,
                  color: palette.supportPurple,
                  title: 'Incentives',
                  subtitle: 'Bonuses, streaks and rewards',
                  onTap: () => context.push('/detail/incentives'),
                ),
              ]),
            ),

            // ── PREFERENCES ───────────────────────────────────────────────
            const _SectionLabel('Preferences'),
            const Padding(
              padding: EdgeInsets.symmetric(horizontal: 16),
              child: _MenuGroup(children: [
                _NotificationsTile(),
                _ThemeModeTile(),
                _ThemeStyleTile(),
              ]),
            ),

            // ── SUPPORT ───────────────────────────────────────────────────
            const _SectionLabel('Support'),
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 16),
              child: _MenuGroup(children: [
                _MenuTile(
                  icon: Icons.notifications_outlined,
                  color: palette.accentBlue,
                  title: 'Notifications',
                  subtitle: 'Ride alerts, payout updates',
                  onTap: () => context.push('/detail/notifications'),
                ),
                _MenuTile(
                  icon: Icons.support_agent_outlined,
                  color: palette.driverBlue,
                  title: 'Help & Support',
                  subtitle: 'Tickets, disputes, queries',
                  onTap: () => context.push('/detail/help'),
                ),
              ]),
            ),

            // ── SECURITY & LEGAL ──────────────────────────────────────────
            const _SectionLabel('Security & Legal'),
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 16),
              child: _MenuGroup(children: [
                _MenuTile(
                  icon: Icons.lock_outline_rounded,
                  color: palette.supportPurple,
                  title: 'Privacy & Security',
                  subtitle: 'Login sessions, data and device controls',
                  onTap: () => context.push('/detail/privacy'),
                ),
                _MenuTile(
                  icon: Icons.security_outlined,
                  color: palette.statusGreen,
                  title: 'Security Deposit',
                  subtitle: 'Deposit status and refund rules',
                  onTap: () => context.push('/detail/security-deposit'),
                ),
                _MenuTile(
                  icon: Icons.gavel_outlined,
                  color: palette.driverBlue,
                  title: 'Legal Compliance',
                  subtitle: 'Verification and regulatory details',
                  onTap: () => context.push('/detail/legal'),
                ),
                _MenuTile(
                  icon: Icons.article_outlined,
                  color: palette.neutralSlate,
                  title: 'Terms of Service',
                  subtitle: 'Driver platform agreement',
                  onTap: () => context.push('/detail/terms'),
                ),
              ]),
            ),

            // ── Account info card ─────────────────────────────────────────
            const SizedBox(height: 6),
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 16),
              child: _AccountInfoCard(
                phone: phone,
                email: auth.user?.email,
                dateOfBirth: DriverAgeRule.display(auth.user?.dateOfBirth),
              ),
            ),

            // ── Logout ────────────────────────────────────────────────────
            const SizedBox(height: 8),
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
              child: _LogoutButton(onTap: logout),
            ),

            // ── Version ───────────────────────────────────────────────────
            const SizedBox(height: 10),
            Center(
              child: Text(
                'BEST RIDE Driver v1.0.0',
                style: TextStyle(
                  color: palette.textMuted,
                  fontSize: 11,
                  fontWeight: FontWeight.w500,
                ),
              ),
            ),
            const SizedBox(height: 8),
          ],
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Avatar header
// ─────────────────────────────────────────────────────────────────────────────

class _AvatarHeader extends StatelessWidget {
  const _AvatarHeader({
    required this.name,
    required this.phone,
    this.profileImageUrl,
    this.authHeaders = const {},
    this.onTap,
  });

  final String name;
  final String phone;
  final String? profileImageUrl;
  final Map<String, String> authHeaders;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final initials = name
        .split(' ')
        .where((p) => p.trim().isNotEmpty)
        .take(2)
        .map((p) => p[0].toUpperCase())
        .join();

    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 20, 16, 0),
      child: Material(
        color: Colors.transparent,
        borderRadius: BorderRadius.circular(24),
        child: InkWell(
          onTap: onTap,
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
                Container(
                  width: 68,
                  height: 68,
                  decoration: BoxDecoration(
                    color: palette.primarySoft,
                    shape: BoxShape.circle,
                    border: Border.all(
                      color: palette.primary.withValues(alpha: 0.4),
                      width: 2.5,
                    ),
                  ),
                  alignment: Alignment.center,
                  child: profileImageUrl != null
                      ? ClipOval(
                          child: CachedNetworkImage(
                            imageUrl: profileImageUrl!,
                            httpHeaders: authHeaders,
                            width: 68,
                            height: 68,
                            fit: BoxFit.cover,
                            errorWidget: (_, __, ___) => Text(
                              initials.isEmpty ? 'RD' : initials,
                              style: TextStyle(
                                color: palette.primary,
                                fontSize: 24,
                                fontWeight: FontWeight.w900,
                              ),
                            ),
                            placeholder: (_, __) => Text(
                              initials.isEmpty ? 'RD' : initials,
                              style: TextStyle(
                                color: palette.primary,
                                fontSize: 24,
                                fontWeight: FontWeight.w900,
                              ),
                            ),
                          ),
                        )
                      : Text(
                          initials.isEmpty ? 'RD' : initials,
                          style: TextStyle(
                            color: palette.primary,
                            fontSize: 24,
                            fontWeight: FontWeight.w900,
                          ),
                        ),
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
                      const SizedBox(height: 4),
                      Text(
                        phone,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: TextStyle(
                          color: palette.textSecondary,
                          fontSize: 13,
                          fontWeight: FontWeight.w500,
                        ),
                      ),
                      const SizedBox(height: 6),
                      Container(
                        padding: const EdgeInsets.symmetric(
                            horizontal: 8, vertical: 2),
                        decoration: BoxDecoration(
                          color: palette.primarySoft,
                          borderRadius: BorderRadius.circular(20),
                        ),
                        child: Text(
                          'Driver Partner',
                          style: TextStyle(
                            color: palette.primary,
                            fontSize: 10,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
                Icon(
                  Icons.chevron_right_rounded,
                  color: palette.textMuted,
                  size: 20,
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Stats row
// ─────────────────────────────────────────────────────────────────────────────

class _StatsRow extends StatelessWidget {
  const _StatsRow({required this.stats});

  final List<({String value, String label, IconData icon, Color color, VoidCallback? onTap})> stats;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Row(
      children: [
        for (int i = 0; i < stats.length; i++) ...[
          if (i > 0) const SizedBox(width: 10),
          Expanded(
            child: Material(
              color: palette.card,
              borderRadius: BorderRadius.circular(14),
              child: InkWell(
                onTap: stats[i].onTap,
                borderRadius: BorderRadius.circular(14),
                child: Container(
                  padding: const EdgeInsets.symmetric(vertical: 12),
                  decoration: BoxDecoration(
                    borderRadius: BorderRadius.circular(14),
                    border: Border.all(color: palette.border),
                  ),
                  child: Column(
                    children: [
                      Icon(stats[i].icon, color: stats[i].color, size: 20),
                      const SizedBox(height: 6),
                      Text(
                        stats[i].value,
                        style: TextStyle(
                          color: palette.textPrimary,
                          fontSize: 13,
                          fontWeight: FontWeight.w900,
                        ),
                      ),
                      Text(
                        stats[i].label,
                        style: TextStyle(
                          color: palette.textMuted,
                          fontSize: 11,
                          fontWeight: FontWeight.w500,
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),
        ],
      ],
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Section label
// ─────────────────────────────────────────────────────────────────────────────

class _SectionLabel extends StatelessWidget {
  const _SectionLabel(this.text);

  final String text;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Padding(
      padding: const EdgeInsets.fromLTRB(20, 22, 20, 8),
      child: Text(
        text.toUpperCase(),
        style: TextStyle(
          color: palette.textMuted,
          fontSize: 11,
          fontWeight: FontWeight.w700,
          letterSpacing: 0.8,
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Menu group
// ─────────────────────────────────────────────────────────────────────────────

class _MenuGroup extends StatelessWidget {
  const _MenuGroup({required this.children});

  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: palette.border),
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: 0.03),
            blurRadius: 8,
            offset: const Offset(0, 2),
          ),
        ],
      ),
      child: Column(
        children: [
          for (int i = 0; i < children.length; i++) ...[
            children[i],
            if (i < children.length - 1)
              Divider(height: 1, indent: 60, endIndent: 0, color: palette.border),
          ],
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Menu tile
// ─────────────────────────────────────────────────────────────────────────────

class _MenuTile extends StatelessWidget {
  const _MenuTile({
    required this.icon,
    required this.color,
    required this.title,
    this.subtitle,
    this.onTap,
    this.trailing,
  });

  final IconData icon;
  final Color color;
  final String title;
  final String? subtitle;
  final VoidCallback? onTap;
  final Widget? trailing;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return ListTile(
      onTap: onTap,
      contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 2),
      leading: Container(
        width: 36,
        height: 36,
        decoration: BoxDecoration(
          color: color.withValues(alpha: 0.12),
          borderRadius: BorderRadius.circular(10),
        ),
        child: Icon(icon, color: color, size: 18),
      ),
      title: Text(
        title,
        style: TextStyle(
          color: palette.textPrimary,
          fontSize: 14,
          fontWeight: FontWeight.w700,
        ),
      ),
      subtitle: subtitle != null
          ? Text(
              subtitle!,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: TextStyle(color: palette.textMuted, fontSize: 12),
            )
          : null,
      trailing: trailing ?? Icon(Icons.chevron_right_rounded, color: palette.textMuted, size: 18),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Toggle tile
// ─────────────────────────────────────────────────────────────────────────────

class _ToggleTile extends StatelessWidget {
  const _ToggleTile({
    required this.icon,
    required this.color,
    required this.title,
    required this.value,
    required this.onChanged,
    this.subtitle,
  });

  final IconData icon;
  final Color color;
  final String title;
  final String? subtitle;
  final bool value;
  final ValueChanged<bool> onChanged;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return _MenuTile(
      icon: icon,
      color: color,
      title: title,
      subtitle: subtitle,
      trailing: Switch(
        value: value,
        onChanged: onChanged,
        activeThumbColor: palette.primary,
        materialTapTargetSize: MaterialTapTargetSize.shrinkWrap,
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Notifications toggle (stateful, local-only)
// ─────────────────────────────────────────────────────────────────────────────

class _NotificationsTile extends StatefulWidget {
  const _NotificationsTile();

  @override
  State<_NotificationsTile> createState() => _NotificationsTileState();
}

class _NotificationsTileState extends State<_NotificationsTile> {
  bool _enabled = true;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return _ToggleTile(
      icon: Icons.notifications_outlined,
      color: palette.accentBlue,
      title: 'Notifications',
      subtitle: 'Ride alerts, earnings updates',
      value: _enabled,
      onChanged: (v) => setState(() => _enabled = v),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Theme tiles
// ─────────────────────────────────────────────────────────────────────────────

class _ThemeModeTile extends ConsumerWidget {
  const _ThemeModeTile();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final mode = ref.watch(themeSettingsProvider).mode;
    final isDark = mode == ThemeMode.dark;

    return _ToggleTile(
      icon: isDark ? Icons.dark_mode_rounded : Icons.light_mode_rounded,
      color: palette.neutralSlate,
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
    final styleName = styleNames[style] ?? 'Classic';

    return ListTile(
      contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 2),
      leading: Container(
        width: 36,
        height: 36,
        decoration: BoxDecoration(
          color: palette.accentBlue.withValues(alpha: 0.12),
          borderRadius: BorderRadius.circular(10),
        ),
        child: Icon(Icons.palette_outlined, color: palette.accentBlue, size: 18),
      ),
      title: Text(
        'App Theme',
        style: TextStyle(
          color: palette.textPrimary,
          fontSize: 14,
          fontWeight: FontWeight.w700,
        ),
      ),
      subtitle: Text(
        styleName,
        style: TextStyle(color: palette.textMuted, fontSize: 12),
      ),
      trailing: DropdownButton<AppThemeStyle>(
        value: style,
        underline: const SizedBox.shrink(),
        isDense: true,
        borderRadius: BorderRadius.circular(14),
        elevation: 3,
        icon: Icon(Icons.expand_more_rounded, color: palette.textMuted, size: 18),
        style: TextStyle(
          color: palette.textPrimary,
          fontSize: 13,
          fontWeight: FontWeight.w700,
        ),
        onChanged: (s) {
          if (s != null) ref.read(themeSettingsProvider.notifier).setThemeStyle(s);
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

// ─────────────────────────────────────────────────────────────────────────────
// Account info card
// ─────────────────────────────────────────────────────────────────────────────

class _AccountInfoCard extends StatelessWidget {
  const _AccountInfoCard({required this.phone, this.email, this.dateOfBirth});

  final String phone;
  final String? email;

  /// dd-MM-yyyy, null when not on the profile.
  final String? dateOfBirth;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: palette.primary.withValues(alpha: 0.06),
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: palette.primary.withValues(alpha: 0.15)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'ACCOUNT INFORMATION',
            style: TextStyle(
              color: palette.primary,
              fontSize: 10,
              fontWeight: FontWeight.w800,
              letterSpacing: 0.8,
            ),
          ),
          const SizedBox(height: 12),
          _InfoRow(icon: Icons.phone_outlined, text: phone),
          if (email != null) ...[
            const SizedBox(height: 8),
            _InfoRow(icon: Icons.email_outlined, text: email!),
          ],
          const SizedBox(height: 8),
          _InfoRow(icon: Icons.cake_outlined, text: dateOfBirth ?? 'Date of birth not added'),
        ],
      ),
    );
  }
}

class _InfoRow extends StatelessWidget {
  const _InfoRow({required this.icon, required this.text});

  final IconData icon;
  final String text;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Row(
      children: [
        Icon(icon, color: palette.primary, size: 16),
        const SizedBox(width: 10),
        Expanded(
          child: Text(
            text,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(
              color: palette.textPrimary,
              fontSize: 13,
              fontWeight: FontWeight.w600,
            ),
          ),
        ),
      ],
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Logout button
// ─────────────────────────────────────────────────────────────────────────────

class _LogoutButton extends StatelessWidget {
  const _LogoutButton({required this.onTap});

  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final darkError = Color.lerp(palette.error, Colors.black, 0.32)!;
    return Material(
      color: Colors.transparent,
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(14),
        child: Ink(
          width: double.infinity,
          padding: const EdgeInsets.symmetric(vertical: 14),
          decoration: BoxDecoration(
            color: darkError,
            borderRadius: BorderRadius.circular(14),
          ),
          child: const Row(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              Icon(Icons.logout_rounded, color: Colors.white, size: 18),
              SizedBox(width: 8),
              Text(
                'Logout',
                style: TextStyle(
                  color: Colors.white,
                  fontSize: 14,
                  fontWeight: FontWeight.w800,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
