import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/api/app_providers.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_radius.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/widgets/async_panel.dart';
import 'account_lists_screen.dart';

class SettingsScreen extends ConsumerStatefulWidget {
  const SettingsScreen({super.key});
  @override
  ConsumerState<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends ConsumerState<SettingsScreen> {
  late Future<Map<String, dynamic>> data =
      ref.read(appRepositoryProvider).preferences();
  bool busy = false;
  Future<void> save(Map<String, dynamic> value) async {
    setState(() => busy = true);
    try {
      final result = await ref
          .read(appRepositoryProvider)
          .savePreferences(value);
      if (mounted) setState(() => data = Future.value(result));
    } catch (e) {
      if (mounted)
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text('$e')));
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Widget _sectionLabel(String text) => Padding(
    padding: const EdgeInsets.fromLTRB(4, 0, 4, AppSpacing.sm),
    child: Text(
      text.toUpperCase(),
      style: const TextStyle(
        color: AppColors.textMuted,
        fontSize: 12,
        fontWeight: FontWeight.w700,
        letterSpacing: 0.4,
      ),
    ),
  );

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

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Settings')),
    body: FutureBuilder<Map<String, dynamic>>(
      future: data,
      builder: (context, snapshot) {
        if (snapshot.hasError)
          return AsyncErrorPanel(
            snapshot.error!,
            retry:
                () => setState(
                  () => data = ref.read(appRepositoryProvider).preferences(),
                ),
          );
        if (!snapshot.hasData)
          return const Center(child: CircularProgressIndicator());
        final p = snapshot.data!;
        return ListView(
          padding: const EdgeInsets.all(AppSpacing.screen),
          children: [
            _sectionLabel('Notification preferences'),
            _section([
              SwitchListTile(
                title: const Text('Order updates'),
                subtitle: const Text('Preparation and delivery updates'),
                value: p['orderUpdates'] == true,
                onChanged: busy ? null : (v) => save({...p, 'orderUpdates': v}),
              ),
              SwitchListTile(
                title: const Text('Offers & coupons'),
                subtitle: const Text('Promotions from Foodora'),
                value: p['offers'] == true,
                onChanged: busy ? null : (v) => save({...p, 'offers': v}),
              ),
            ]),
            const SizedBox(height: AppSpacing.lg),
            _sectionLabel('General'),
            _section([
              ListTile(
                leading: const Icon(
                  Icons.notifications_outlined,
                  color: AppColors.textSecondary,
                ),
                title: const Text('Notifications'),
                trailing: const Icon(Icons.chevron_right),
                onTap:
                    () => Navigator.push(
                      context,
                      MaterialPageRoute(
                        builder:
                            (_) => const AccountListScreen(
                              type: AccountListType.notifications,
                            ),
                      ),
                    ),
              ),
              const ListTile(
                leading: Icon(Icons.language, color: AppColors.textSecondary),
                title: Text('Language'),
                trailing: Text(
                  'English',
                  style: TextStyle(color: AppColors.textSecondary),
                ),
              ),
            ]),
            const SizedBox(height: AppSpacing.lg),
            _section([
              const ListTile(
                leading: Icon(
                  Icons.info_outline,
                  color: AppColors.textSecondary,
                ),
                title: Text('Foodora'),
                subtitle: Text('Good food, delivered fast.\nVersion 1.0.0'),
              ),
            ]),
          ],
        );
      },
    ),
  );
}
