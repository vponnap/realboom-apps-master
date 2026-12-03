import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/launch/external_launcher.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_card.dart';
import '../../../../core/widgets/app_scroll_view.dart';
import '../../../support/data/support_repository.dart';
import '../../../support/domain/support_models.dart';
import '../../../support/presentation/support_strings.dart';
import '../widgets/driver_detail_scaffold.dart';

/// Help & Support: the organization's helpline (from Config, buttons hidden
/// when a contact is not set), the driver's support tickets, and the FAQ.
class SupportScreen extends ConsumerStatefulWidget {
  const SupportScreen({super.key});

  @override
  ConsumerState<SupportScreen> createState() => _SupportScreenState();
}

class _SupportScreenState extends ConsumerState<SupportScreen> {
  SupportContacts? _contacts;
  bool _loading = true;
  bool _failed = false;

  @override
  void initState() {
    super.initState();
    _loadContacts();
  }

  Future<void> _loadContacts() async {
    setState(() {
      _loading = true;
      _failed = false;
    });
    try {
      final contacts = await ref.read(supportRepositoryProvider).fetchContacts();
      if (mounted) setState(() => _contacts = contacts);
    } catch (_) {
      if (mounted) setState(() => _failed = true);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _open(Uri uri) async {
    final opened = await ref.read(externalLauncherProvider)(uri);
    if (!opened && mounted) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text(SupportStrings.launchFailed)));
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return DriverDetailScaffold(
      title: SupportStrings.title,
      subtitle: SupportStrings.subtitle,
      icon: Icons.support_agent_outlined,
      accent: palette.primary,
      child: AppScrollView(
        padding: DriverDetailScaffold.listPadding(context),
        children: [
          AppCard(
            child: Row(
              children: [
                Container(
                  width: 48,
                  height: 48,
                  decoration: BoxDecoration(
                    color: palette.primary,
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: const Icon(Icons.support_agent, color: Colors.white, size: 24),
                ),
                const SizedBox(width: 14),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        SupportStrings.headerTitle,
                        style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w800, fontSize: 15),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        SupportStrings.headerBody,
                        style: TextStyle(color: palette.textSecondary, fontSize: 12),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(height: 16),
          _buildContacts(context),
          const SizedBox(height: 16),
          Row(
            children: [
              Expanded(
                child: FilledButton.icon(
                  key: const ValueKey('support-raise-ticket'),
                  onPressed: () => context.push(SupportRoutes.newTicket),
                  icon: const Icon(Icons.add_comment_outlined, size: 18),
                  label: const Text(SupportStrings.raiseTicket),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: OutlinedButton.icon(
                  key: const ValueKey('support-my-tickets'),
                  onPressed: () => context.push(SupportRoutes.tickets),
                  icon: const Icon(Icons.forum_outlined, size: 18),
                  label: const Text(SupportStrings.myTickets),
                ),
              ),
            ],
          ),
          const SizedBox(height: 24),
          Text(
            SupportStrings.faqTitle,
            style: TextStyle(color: palette.textPrimary, fontSize: 18, fontWeight: FontWeight.w900),
          ),
          const SizedBox(height: 12),
          AppCard(
            padding: EdgeInsets.zero,
            // ExpansionTile paints on the nearest Material; without one inside the
            // card's decoration its ink is hidden (and debug builds assert).
            child: Material(
              type: MaterialType.transparency,
              child: Column(
                children: [
                  for (int i = 0; i < SupportStrings.faqs.length; i++) ...[
                    if (i > 0) Divider(height: 1, color: palette.border),
                    _FaqItem(question: SupportStrings.faqs[i].$1, answer: SupportStrings.faqs[i].$2),
                  ],
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildContacts(BuildContext context) {
    final palette = context.palette;
    if (_loading) {
      return Text(SupportStrings.contactsLoading, style: TextStyle(color: palette.textSecondary));
    }
    if (_failed) {
      return Row(
        children: [
          Expanded(
            child: Text(SupportStrings.contactsUnavailable, style: TextStyle(color: palette.textSecondary)),
          ),
          TextButton(onPressed: _loadContacts, child: const Text(SupportStrings.retry)),
        ],
      );
    }
    final contacts = _contacts ?? const SupportContacts();
    final tiles = <Widget>[
      if (contacts.phoneUri != null)
        _ContactTile(
          key: const ValueKey('support-call'),
          icon: Icons.phone_outlined,
          label: SupportStrings.call,
          value: contacts.phone!,
          color: palette.success,
          onTap: () => _open(contacts.phoneUri!),
        ),
      if (contacts.emailUri != null)
        _ContactTile(
          key: const ValueKey('support-email'),
          icon: Icons.email_outlined,
          label: SupportStrings.email,
          value: contacts.email!,
          color: palette.primary,
          onTap: () => _open(contacts.emailUri!),
        ),
      if (contacts.whatsappUri != null)
        _ContactTile(
          key: const ValueKey('support-whatsapp'),
          icon: Icons.chat_outlined,
          label: SupportStrings.whatsapp,
          value: contacts.whatsapp!,
          color: palette.success,
          onTap: () => _open(contacts.whatsappUri!),
        ),
    ];
    if (tiles.isEmpty) {
      return Text(SupportStrings.contactsNone, style: TextStyle(color: palette.textSecondary));
    }
    return Column(
      children: [
        for (var i = 0; i < tiles.length; i++) ...[
          if (i > 0) const SizedBox(height: 10),
          tiles[i],
        ],
      ],
    );
  }
}

class _ContactTile extends StatelessWidget {
  const _ContactTile({
    super.key,
    required this.icon,
    required this.label,
    required this.value,
    required this.color,
    required this.onTap,
  });

  final IconData icon;
  final String label;
  final String value;
  final Color color;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return AppCard(
      padding: EdgeInsets.zero,
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(18),
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Row(
            children: [
              Container(
                width: 38,
                height: 38,
                decoration: BoxDecoration(
                  color: color.withValues(alpha: 0.12),
                  borderRadius: BorderRadius.circular(10),
                ),
                child: Icon(icon, color: color, size: 19),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      label,
                      style: TextStyle(color: palette.textMuted, fontSize: 11, fontWeight: FontWeight.w600),
                    ),
                    const SizedBox(height: 3),
                    Text(
                      value,
                      style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w800, fontSize: 13),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _FaqItem extends StatelessWidget {
  const _FaqItem({required this.question, required this.answer});

  final String question;
  final String answer;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return ExpansionTile(
      tilePadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
      childrenPadding: const EdgeInsets.fromLTRB(16, 0, 16, 14),
      iconColor: palette.primary,
      collapsedIconColor: palette.textSecondary,
      title: Text(
        question,
        style: TextStyle(color: palette.textPrimary, fontSize: 14, fontWeight: FontWeight.w700),
      ),
      expandedCrossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(answer, style: TextStyle(color: palette.textSecondary, height: 1.5, fontSize: 13)),
      ],
    );
  }
}
