import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/api/app_providers.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_radius.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/widgets/app_button.dart';
import '../../../shared/widgets/async_panel.dart';

class SupportScreen extends ConsumerStatefulWidget {
  const SupportScreen({super.key});
  @override
  ConsumerState<SupportScreen> createState() => _SupportScreenState();
}

class _SupportScreenState extends ConsumerState<SupportScreen> {
  late Future<List<Map<String, dynamic>>> tickets =
      ref.read(appRepositoryProvider).supportTickets();
  final message = TextEditingController();
  String topic = 'Track My Order';
  bool busy = false;
  @override
  void dispose() {
    message.dispose();
    super.dispose();
  }

  Future<void> send() async {
    if (message.text.trim().isEmpty) return;
    setState(() => busy = true);
    try {
      await ref
          .read(appRepositoryProvider)
          .createTicket(topic, message.text.trim());
      if (mounted)
        setState(() {
          message.clear();
          tickets = ref.read(appRepositoryProvider).supportTickets();
        });
    } catch (e) {
      if (mounted)
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text('$e')));
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Help & Support')),
    body: ListView(
      padding: const EdgeInsets.all(AppSpacing.screen),
      children: [
        const Text(
          'How can we help?',
          style: TextStyle(
            fontSize: 22,
            fontWeight: FontWeight.w800,
            color: AppColors.textPrimary,
          ),
        ),
        const SizedBox(height: AppSpacing.lg),
        for (final name in [
          'Track My Order',
          'Refund & Cancellation',
          'Payment Issues',
          'Offers & Coupons',
          'Account & Profile',
          'App Issues',
        ])
          Container(
            margin: const EdgeInsets.only(bottom: AppSpacing.sm),
            decoration: BoxDecoration(
              color: topic == name ? AppColors.primarySurface : Colors.white,
              borderRadius: AppRadius.lgAll,
              border: Border.all(
                color: topic == name ? AppColors.primary : AppColors.border,
                width: topic == name ? 1.4 : 1,
              ),
            ),
            child: ListTile(
              shape: RoundedRectangleBorder(borderRadius: AppRadius.lgAll),
              leading: Container(
                width: 40,
                height: 40,
                decoration: const BoxDecoration(
                  color: AppColors.primaryLight,
                  shape: BoxShape.circle,
                ),
                child: const Icon(
                  Icons.help_outline,
                  color: AppColors.primary,
                  size: 20,
                ),
              ),
              title: Text(
                name,
                style: const TextStyle(fontWeight: FontWeight.w600),
              ),
              selected: topic == name,
              trailing: Icon(
                topic == name
                    ? Icons.check_circle_rounded
                    : Icons.chevron_right,
                color: topic == name ? AppColors.primary : null,
              ),
              onTap: () => setState(() => topic = name),
            ),
          ),
        const SizedBox(height: AppSpacing.sm),
        TextField(
          controller: message,
          maxLines: 4,
          maxLength: 4000,
          decoration: const InputDecoration(
            hintText:
                'Tell us what happened. Include your order number if relevant.',
          ),
        ),
        AppButton(label: 'Contact Support', onPressed: send, loading: busy),
        const SizedBox(height: AppSpacing.xl),
        const Text(
          'Your support requests',
          style: TextStyle(
            fontSize: 18,
            fontWeight: FontWeight.w700,
            color: AppColors.textPrimary,
          ),
        ),
        const SizedBox(height: AppSpacing.sm),
        FutureBuilder<List<Map<String, dynamic>>>(
          future: tickets,
          builder: (context, snapshot) {
            if (snapshot.hasError)
              return AsyncErrorPanel(
                snapshot.error!,
                retry:
                    () => setState(
                      () =>
                          tickets =
                              ref.read(appRepositoryProvider).supportTickets(),
                    ),
              );
            if (!snapshot.hasData)
              return const Center(child: CircularProgressIndicator());
            return Column(
              children: [
                for (final t in snapshot.data!)
                  Container(
                    margin: const EdgeInsets.only(bottom: AppSpacing.sm),
                    decoration: BoxDecoration(
                      color: Colors.white,
                      borderRadius: AppRadius.lgAll,
                      border: Border.all(color: AppColors.border),
                    ),
                    clipBehavior: Clip.antiAlias,
                    child: ExpansionTile(
                      shape: const RoundedRectangleBorder(
                        side: BorderSide.none,
                      ),
                      collapsedShape: const RoundedRectangleBorder(
                        side: BorderSide.none,
                      ),
                      title: Text(
                        '${t['subject']}',
                        style: const TextStyle(fontWeight: FontWeight.w700),
                      ),
                      subtitle: Text(
                        '${t['status']}',
                        style: const TextStyle(color: AppColors.textSecondary),
                      ),
                      children: [
                        Padding(
                          padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
                          child: Text(
                            '${t['description']}',
                            style: const TextStyle(
                              color: AppColors.textSecondary,
                            ),
                          ),
                        ),
                        for (final reply in (t['replies'] as List? ?? []))
                          ListTile(
                            leading: const Icon(
                              Icons.support_agent,
                              color: AppColors.primary,
                            ),
                            title: Text('$reply'),
                          ),
                      ],
                    ),
                  ),
              ],
            );
          },
        ),
      ],
    ),
  );
}
