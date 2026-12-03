import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:share_plus/share_plus.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_content_surface.dart';
import '../../../../core/widgets/app_confirmation_dialog.dart';
import '../../../../core/widgets/app_loading.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../auth/data/auth_repository.dart';
import '../../../auth/providers/auth_provider.dart';

class PrivacySecurityScreen extends ConsumerStatefulWidget {
  const PrivacySecurityScreen({super.key});

  @override
  ConsumerState<PrivacySecurityScreen> createState() =>
      _PrivacySecurityScreenState();
}

class _PrivacySecurityScreenState
    extends ConsumerState<PrivacySecurityScreen> {
  bool loading = true;
  bool savingNotifications = false;
  bool savingPrivacy = false;
  bool loginAlerts = true;
  bool notificationsEnabled = true;
  bool personalizedOffers = true;
  bool usageAnalytics = false;
  bool locationHistory = true;
  String userId = '';
  String phone = '';
  Map<String, dynamic> profile = const {};

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  Future<void> _load() async {
    final storage = ref.read(secureStorageProvider);
    userId = await storage.getUserId() ?? '';
    phone = await storage.getPhone() ?? '';
    if (userId.isNotEmpty) {
      try {
        profile = await ref.read(authRepositoryProvider).getUserProfile(userId);
      } catch (_) {
        profile = const {};
      }
    }
    loginAlerts = profile['loginAlerts'] != false;
    personalizedOffers = profile['personalizedOffers'] != false;
    usageAnalytics = profile['usageAnalytics'] == true;
    locationHistory = profile['locationHistory'] != false;
    notificationsEnabled = profile['notificationsEnabled'] != false;
    phone = profile['phoneNumber']?.toString() ?? phone;
    if (mounted) setState(() => loading = false);
  }

  Future<void> _savePrivacy() async {
    if (savingPrivacy || userId.isEmpty) return;
    setState(() => savingPrivacy = true);
    try {
      final updated =
          await ref.read(authRepositoryProvider).updatePrivacyPreferences(
            userId: userId,
            loginAlerts: loginAlerts,
            personalizedOffers: personalizedOffers,
            usageAnalytics: usageAnalytics,
            locationHistory: locationHistory,
          );
      profile = {...profile, ...updated};
    } catch (_) {
      await _load();
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Unable to update privacy preferences')),
        );
      }
    } finally {
      if (mounted) setState(() => savingPrivacy = false);
    }
  }

  Future<void> _setNotifications(bool value) async {
    if (savingNotifications || userId.isEmpty) return;
    setState(() {
      savingNotifications = true;
      notificationsEnabled = value;
    });
    try {
      await ref.read(authRepositoryProvider).updateUserProfile(
            userId: userId,
            name: profile['name']?.toString() ?? 'BEST RIDE Customer',
            phoneNumber: profile['phoneNumber']?.toString() ?? phone,
            email: profile['email']?.toString() ?? '',
            preferredPaymentMethod:
                profile['preferredPaymentMethod']?.toString(),
            emergencyContactName:
                profile['emergencyContactName']?.toString(),
            emergencyContactPhone:
                profile['emergencyContactPhone']?.toString(),
            notificationsEnabled: value,
          );
      profile = {...profile, 'notificationsEnabled': value};
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Notification preference updated')),
        );
      }
    } catch (_) {
      if (mounted) {
        setState(() => notificationsEnabled = !value);
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Unable to update notifications')),
        );
      }
    } finally {
      if (mounted) setState(() => savingNotifications = false);
    }
  }

  Future<void> _clearActivity() async {
    final confirmed = await _confirm(
      title: 'Clear local activity?',
      message:
          'This removes notifications and locally stored privacy activity from this device.',
      action: 'Clear activity',
    );
    if (!confirmed) return;
    final prefs = await SharedPreferences.getInstance();
    await prefs.remove('notification_inbox');
    if (mounted) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Local activity cleared')),
      );
    }
  }

  Future<void> _exportData() async {
    final data = {
      'exportedAt': DateTime.now().toIso8601String(),
      'profile': profile,
      'privacyPreferences': {
        'loginAlerts': loginAlerts,
        'notificationsEnabled': notificationsEnabled,
        'personalizedOffers': personalizedOffers,
        'usageAnalytics': usageAnalytics,
        'locationHistory': locationHistory,
      },
    };
    await Share.share(
      const JsonEncoder.withIndent('  ').convert(data),
      subject: 'BEST RIDE account data export',
    );
  }

  Future<void> _signOut() async {
    final confirmed = await _confirm(
      title: 'Sign out of this device?',
      message: 'You will need to verify your mobile number to sign in again.',
      action: 'Sign out',
    );
    if (!confirmed) return;
    await ref.read(authStateProvider.notifier).logout();
    if (mounted) context.go('/login');
  }

  Future<bool> _confirm({
    required String title,
    required String message,
    required String action,
  }) async {
    final signingOut = action == 'Sign out';
    return showAppConfirmationDialog(
      context: context,
      title: title,
      message: message,
      confirmLabel: action,
      icon: signingOut
          ? Icons.logout_rounded
          : Icons.cleaning_services_rounded,
      confirmIcon:
          signingOut ? Icons.logout_rounded : Icons.cleaning_services_rounded,
      tone: signingOut
          ? AppConfirmationTone.danger
          : AppConfirmationTone.warning,
    );
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    if (loading) {
      return const Scaffold(
        body: AppLoadingState(label: 'Loading privacy settings...'),
      );
    }
    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          const AppScreenHeader(
            title: 'Privacy & Security',
            subtitle: 'Protect your account and control your data',
          ),
          Expanded(
            child: AppContentSurface(
              child: ListView(
                padding: const EdgeInsets.fromLTRB(20, 22, 20, 36),
                children: [
                  _SecurityHero(phone: phone),
                  const SizedBox(height: 22),
                  const _SectionTitle(
                    title: 'Account security',
                    subtitle: 'Authentication and active session controls',
                  ),
                  const SizedBox(height: 12),
                  _SettingsGroup(
                    children: [
                      _StatusTile(
                        icon: Icons.password_rounded,
                        title: 'OTP sign-in',
                        subtitle: 'Mobile verification is required at sign-in',
                        status: 'Protected',
                        color: palette.secondary,
                      ),
                      _SwitchTile(
                        icon: Icons.notification_important_outlined,
                        title: 'Login alerts',
                        subtitle: 'Store alerts for important account activity',
                        value: loginAlerts,
                        onChanged: savingPrivacy ? null : (value) {
                          setState(() => loginAlerts = value);
                          _savePrivacy();
                        },
                      ),
                      _ActionTile(
                        icon: Icons.devices_rounded,
                        title: 'Current device',
                        subtitle: 'This browser session is active',
                        action: 'Sign out',
                        onTap: _signOut,
                      ),
                    ],
                  ),
                  const SizedBox(height: 24),
                  const _SectionTitle(
                    title: 'Communication',
                    subtitle: 'Choose which updates rider may send',
                  ),
                  const SizedBox(height: 12),
                  _SettingsGroup(
                    children: [
                      _SwitchTile(
                        icon: Icons.notifications_active_outlined,
                        title: 'Ride notifications',
                        subtitle: savingNotifications
                            ? 'Saving preference...'
                            : 'Booking, driver, payment and safety updates',
                        value: notificationsEnabled,
                        onChanged:
                            savingNotifications ? null : _setNotifications,
                      ),
                      _SwitchTile(
                        icon: Icons.local_offer_outlined,
                        title: 'Personalized offers',
                        subtitle: 'Offers based on your rider activity',
                        value: personalizedOffers,
                        onChanged: savingPrivacy ? null : (value) {
                          setState(() => personalizedOffers = value);
                          _savePrivacy();
                        },
                      ),
                    ],
                  ),
                  const SizedBox(height: 24),
                  const _SectionTitle(
                    title: 'Data controls',
                    subtitle: 'Manage local activity and personalization',
                  ),
                  const SizedBox(height: 12),
                  _SettingsGroup(
                    children: [
                      _SwitchTile(
                        icon: Icons.location_history_rounded,
                        title: 'Location history',
                        subtitle: 'Use recent places to speed up bookings',
                        value: locationHistory,
                        onChanged: savingPrivacy ? null : (value) {
                          setState(() => locationHistory = value);
                          _savePrivacy();
                        },
                      ),
                      _SwitchTile(
                        icon: Icons.analytics_outlined,
                        title: 'Usage analytics',
                        subtitle: 'Share anonymous app-performance data',
                        value: usageAnalytics,
                        onChanged: savingPrivacy ? null : (value) {
                          setState(() => usageAnalytics = value);
                          _savePrivacy();
                        },
                      ),
                      _ActionTile(
                        icon: Icons.cleaning_services_outlined,
                        title: 'Clear local activity',
                        subtitle: 'Remove stored notifications on this device',
                        action: 'Clear',
                        onTap: _clearActivity,
                      ),
                      _ActionTile(
                        icon: Icons.download_rounded,
                        title: 'Export my data',
                        subtitle: 'Share a copy of profile and preferences',
                        action: 'Export',
                        onTap: _exportData,
                      ),
                    ],
                  ),
                  const SizedBox(height: 24),
                  _DangerCard(
                    onDelete: () => context.push('/delete-account'),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _SecurityHero extends StatelessWidget {
  const _SecurityHero({required this.phone});

  final String phone;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final masked = phone.length >= 4
        ? '${List.filled(phone.length - 4, '*').join()}'
            '${phone.substring(phone.length - 4)}'
        : 'Verified account';
    return Container(
      padding: const EdgeInsets.all(22),
      decoration: BoxDecoration(
        gradient: LinearGradient(
          colors: [palette.primaryDark, palette.primary],
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
        borderRadius: BorderRadius.circular(24),
      ),
      child: Row(
        children: [
          Container(
            width: 62,
            height: 62,
            decoration: BoxDecoration(
              color: palette.textOnPrimary.withValues(alpha: 0.14),
              borderRadius: BorderRadius.circular(19),
            ),
            child: Icon(
              Icons.verified_user_rounded,
              color: palette.accent,
              size: 34,
            ),
          ),
          const SizedBox(width: 16),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Account protected',
                  style: TextStyle(
                    color: palette.textOnPrimary,
                    fontSize: 19,
                    fontWeight: FontWeight.w900,
                  ),
                ),
                const SizedBox(height: 5),
                Text(
                  'OTP verification active for $masked',
                  style: TextStyle(
                    color: palette.textOnPrimary.withValues(alpha: 0.76),
                    fontSize: 12,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _SectionTitle extends StatelessWidget {
  const _SectionTitle({required this.title, required this.subtitle});
  final String title;
  final String subtitle;

  @override
  Widget build(BuildContext context) => Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            title,
            style: TextStyle(
              color: context.palette.textPrimary,
              fontSize: 17,
              fontWeight: FontWeight.w800,
            ),
          ),
          const SizedBox(height: 3),
          Text(
            subtitle,
            style: TextStyle(
              color: context.palette.textMuted,
              fontSize: 12,
            ),
          ),
        ],
      );
}

class _SettingsGroup extends StatelessWidget {
  const _SettingsGroup({required this.children});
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
          for (var i = 0; i < children.length; i++) ...[
            children[i],
            if (i < children.length - 1)
              Divider(height: 1, indent: 68, color: palette.border),
          ],
        ],
      ),
    );
  }
}

class _SwitchTile extends StatelessWidget {
  const _SwitchTile({
    required this.icon,
    required this.title,
    required this.subtitle,
    required this.value,
    required this.onChanged,
  });
  final IconData icon;
  final String title;
  final String subtitle;
  final bool value;
  final ValueChanged<bool>? onChanged;

  @override
  Widget build(BuildContext context) => SwitchListTile(
        value: value,
        onChanged: onChanged,
        secondary: _TileIcon(icon: icon),
        title: Text(title),
        subtitle: Text(subtitle),
        contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 4),
      );
}

class _ActionTile extends StatelessWidget {
  const _ActionTile({
    required this.icon,
    required this.title,
    required this.subtitle,
    required this.action,
    required this.onTap,
  });
  final IconData icon;
  final String title;
  final String subtitle;
  final String action;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) => ListTile(
        onTap: onTap,
        leading: _TileIcon(icon: icon),
        title: Text(title),
        subtitle: Text(subtitle),
        trailing: Text(
          action,
          style: TextStyle(
            color: context.palette.primary,
            fontWeight: FontWeight.w800,
          ),
        ),
        contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 4),
      );
}

class _StatusTile extends StatelessWidget {
  const _StatusTile({
    required this.icon,
    required this.title,
    required this.subtitle,
    required this.status,
    required this.color,
  });
  final IconData icon;
  final String title;
  final String subtitle;
  final String status;
  final Color color;

  @override
  Widget build(BuildContext context) => ListTile(
        leading: _TileIcon(icon: icon),
        title: Text(title),
        subtitle: Text(subtitle),
        trailing: Container(
          padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 5),
          decoration: BoxDecoration(
            color: color.withValues(alpha: 0.11),
            borderRadius: BorderRadius.circular(20),
          ),
          child: Text(
            status,
            style: TextStyle(
              color: color,
              fontSize: 11,
              fontWeight: FontWeight.w800,
            ),
          ),
        ),
        contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 4),
      );
}

class _TileIcon extends StatelessWidget {
  const _TileIcon({required this.icon});
  final IconData icon;

  @override
  Widget build(BuildContext context) => Container(
        width: 40,
        height: 40,
        decoration: BoxDecoration(
          color: context.palette.primarySoft,
          borderRadius: BorderRadius.circular(12),
        ),
        child: Icon(icon, color: context.palette.primary, size: 21),
      );
}

class _DangerCard extends StatelessWidget {
  const _DangerCard({required this.onDelete});
  final VoidCallback onDelete;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: palette.error.withValues(alpha: 0.06),
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: palette.error.withValues(alpha: 0.20)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'Account closure',
            style: TextStyle(
              color: palette.textPrimary,
              fontSize: 16,
              fontWeight: FontWeight.w800,
            ),
          ),
          const SizedBox(height: 5),
          Text(
            'Permanently delete your account and associated customer data.',
            style: TextStyle(
              color: palette.textSecondary,
              fontSize: 12,
              height: 1.4,
            ),
          ),
          const SizedBox(height: 14),
          OutlinedButton.icon(
            onPressed: onDelete,
            style: OutlinedButton.styleFrom(
              foregroundColor: palette.error,
              side: BorderSide(color: palette.error.withValues(alpha: 0.35)),
            ),
            icon: const Icon(Icons.delete_outline_rounded),
            label: const Text('Review account deletion'),
          ),
        ],
      ),
    );
  }
}
