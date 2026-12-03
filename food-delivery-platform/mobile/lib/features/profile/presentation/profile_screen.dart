import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/api/app_providers.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_radius.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/widgets/async_panel.dart';
import '../../auth/presentation/auth_controller.dart';
import 'addresses_screen.dart';
import 'account_lists_screen.dart';
import 'edit_profile_screen.dart';
import 'settings_screen.dart';
import 'support_screen.dart';
import '../../../shared/widgets/food_image.dart';
import '../../orders/presentation/orders_screen.dart';

class ProfileScreen extends ConsumerWidget {
  const ProfileScreen({super.key});
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final profile = ref.watch(profileProvider);
    return Scaffold(
      appBar: AppBar(
        title: const Text('Profile'),
        actions: [
          TextButton(
            onPressed: () => _logout(context, ref),
            style: TextButton.styleFrom(foregroundColor: AppColors.error),
            child: const Text('Logout'),
          ),
        ],
      ),
      body: profile.when(
        loading: () => const Center(child: CircularProgressIndicator()),
        error:
            (e, _) => AsyncErrorPanel(
              e,
              retry: () => ref.invalidate(profileProvider),
            ),
        data:
            (p) => ListView(
              padding: const EdgeInsets.all(AppSpacing.screen),
              children: [
                Container(
                  width: double.infinity,
                  padding: const EdgeInsets.all(AppSpacing.xl),
                  decoration: BoxDecoration(
                    gradient: const LinearGradient(
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                      colors: AppColors.gradientGreen,
                    ),
                    borderRadius: AppRadius.lgAll,
                  ),
                  child: Column(
                    children: [
                      ClipOval(
                        child: FoodImage(
                          p['profileImage']?.toString() ?? '',
                          width: 76,
                          height: 76,
                        ),
                      ),
                      const SizedBox(height: AppSpacing.md),
                      Text(
                        '${p['firstName']} ${p['lastName']}',
                        textAlign: TextAlign.center,
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 20,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                      const SizedBox(height: AppSpacing.xs),
                      Text(
                        '${p['email']}',
                        textAlign: TextAlign.center,
                        style: const TextStyle(
                          color: Colors.white70,
                          fontSize: 13,
                        ),
                      ),
                      Text(
                        '${p['mobile']}',
                        textAlign: TextAlign.center,
                        style: const TextStyle(
                          color: Colors.white70,
                          fontSize: 13,
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: AppSpacing.xl),
                _section([
                  _destination(
                    context,
                    Icons.receipt_long_outlined,
                    'My Orders',
                    const OrdersScreen(),
                  ),
                  _destination(
                    context,
                    Icons.edit_outlined,
                    'Edit profile',
                    EditProfileScreen(profile: p),
                  ),
                  ListTile(
                    leading: _menuIcon(Icons.password_rounded),
                    title: const Text('Change password'),
                    trailing: const Icon(Icons.chevron_right),
                    onTap: () => _changePassword(context, ref),
                  ),
                  ListTile(
                    leading: _menuIcon(Icons.location_on_outlined),
                    title: const Text('My addresses'),
                    trailing: const Icon(Icons.chevron_right),
                    onTap:
                        () => Navigator.push(
                          context,
                          MaterialPageRoute(
                            builder: (_) => const AddressesScreen(),
                          ),
                        ),
                  ),
                ]),
                const SizedBox(height: AppSpacing.lg),
                _section([
                  _destination(
                    context,
                    Icons.favorite_outline,
                    'Favorites',
                    const AccountListScreen(type: AccountListType.favorites),
                  ),
                  _destination(
                    context,
                    Icons.payment,
                    'Payment history',
                    const AccountListScreen(type: AccountListType.payments),
                  ),
                  _destination(
                    context,
                    Icons.local_offer_outlined,
                    'Coupons',
                    const AccountListScreen(type: AccountListType.coupons),
                  ),
                  _destination(
                    context,
                    Icons.notifications_outlined,
                    'Notifications',
                    const AccountListScreen(
                      type: AccountListType.notifications,
                    ),
                  ),
                ]),
                const SizedBox(height: AppSpacing.lg),
                _section([
                  _destination(
                    context,
                    Icons.help_outline,
                    'Help & support',
                    const SupportScreen(),
                  ),
                  _destination(
                    context,
                    Icons.settings_outlined,
                    'Settings',
                    const SettingsScreen(),
                  ),
                ]),
                const SizedBox(height: AppSpacing.lg),
                _section([
                  ListTile(
                    leading: _menuIcon(Icons.logout_rounded, destructive: true),
                    title: const Text(
                      'Logout',
                      style: TextStyle(
                        color: AppColors.error,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    onTap: () => _logout(context, ref),
                  ),
                ]),
              ],
            ),
      ),
    );
  }

  Widget _section(List<Widget> children) => Container(
    decoration: BoxDecoration(
      color: Colors.white,
      borderRadius: AppRadius.lgAll,
      border: Border.all(color: AppColors.border),
    ),
    child: Column(
      children: [
        for (var i = 0; i < children.length; i++) ...[
          children[i],
          if (i != children.length - 1)
            const Divider(height: 1, indent: 16, endIndent: 16),
        ],
      ],
    ),
  );

  Future<void> _logout(BuildContext context, WidgetRef ref) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder:
          (dialog) => AlertDialog(
            title: const Text('Logout?'),
            content: const Text(
              'Are you sure you want to logout from your account?',
            ),
            actions: [
              TextButton(
                onPressed: () => Navigator.pop(dialog, false),
                child: const Text('Cancel'),
              ),
              FilledButton(
                onPressed: () => Navigator.pop(dialog, true),
                style: FilledButton.styleFrom(backgroundColor: AppColors.error),
                child: const Text('Logout'),
              ),
            ],
          ),
    );
    if (confirmed == true && context.mounted) {
      await ref.read(authControllerProvider.notifier).logout();
    }
  }

  Widget _destination(
    BuildContext context,
    IconData icon,
    String title,
    Widget page,
  ) => ListTile(
    leading: _menuIcon(icon),
    title: Text(title),
    trailing: const Icon(Icons.chevron_right),
    onTap:
        () => Navigator.push(context, MaterialPageRoute(builder: (_) => page)),
  );

  Widget _menuIcon(IconData icon, {bool destructive = false}) => Container(
    width: 44,
    height: 44,
    decoration: BoxDecoration(
      color: destructive ? AppColors.errorSurface : AppColors.primaryLight,
      borderRadius: AppRadius.mdAll,
    ),
    child: Icon(
      icon,
      color: destructive ? AppColors.error : AppColors.primary,
      size: 22,
    ),
  );

  Future<void> _changePassword(BuildContext context, WidgetRef ref) async {
    final current = TextEditingController();
    final next = TextEditingController();
    final changed = await showDialog<bool>(
      context: context,
      builder:
          (dialogContext) => StatefulBuilder(
            builder:
                (dialogContext, setDialogState) => AlertDialog(
                  title: const Text('Change password'),
                  content: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      TextField(
                        controller: current,
                        obscureText: true,
                        decoration: const InputDecoration(
                          labelText: 'Current password',
                        ),
                      ),
                      const SizedBox(height: 12),
                      TextField(
                        controller: next,
                        obscureText: true,
                        onChanged: (_) => setDialogState(() {}),
                        decoration: const InputDecoration(
                          labelText: 'New password',
                          helperText: 'At least 8 characters',
                        ),
                      ),
                    ],
                  ),
                  actions: [
                    TextButton(
                      onPressed: () => Navigator.pop(dialogContext, false),
                      child: const Text('Cancel'),
                    ),
                    FilledButton(
                      onPressed:
                          next.text.length < 8
                              ? null
                              : () async {
                                await ref
                                    .read(appRepositoryProvider)
                                    .changePassword(current.text, next.text);
                                if (dialogContext.mounted) {
                                  Navigator.pop(dialogContext, true);
                                }
                              },
                      child: const Text('Update'),
                    ),
                  ],
                ),
          ),
    );
    current.dispose();
    next.dispose();
    if (changed == true && context.mounted) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Password changed successfully')),
      );
    }
  }
}
