import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_content_surface.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../support/domain/support_models.dart';
import '../../../support/presentation/support_contact_helpers.dart';
import '../../../support/presentation/widgets/raise_ticket_form.dart';
import '../../../support/support_constants.dart';

class SupportCenterScreen extends ConsumerWidget {
  const SupportCenterScreen({super.key});

  /// Creates a real help-desk ticket (POST /helpdesk/tickets) from the sheet
  /// and offers to open its thread.
  Future<void> _raiseTicket(BuildContext context) async {
    final ticket = await showRaiseTicketSheet(context);
    if (ticket == null || !context.mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: const Text(SupportStrings.created),
        action: ticket.id.isEmpty
            ? null
            : SnackBarAction(
                label: SupportStrings.view,
                onPressed: () => context.push(SupportRoutes.ticketThread(ticket.id)),
              ),
      ),
    );
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final contacts = watchSupportContactActions(ref);
    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
          children: [
            AppScreenHeader(
              title: 'Help & Support',
              subtitle: 'Trip, payment and account assistance',
              onBack: () => context.go('/home'),
              actions: [
                AppNotificationButton(
                  onPressed: () => context.push('/notifications'),
                ),
              ],
            ),
            Expanded(
              child: AppContentSurface(
                child: ListView(
                  padding: const EdgeInsets.fromLTRB(22, 20, 22, 16),
                  children: [
                  ClipRRect(
                    borderRadius: BorderRadius.circular(20),
                    child: Container(
                      decoration: BoxDecoration(
                        color: palette.backgroundSoft,
                        borderRadius: BorderRadius.circular(20),
                        border: Border.all(color: palette.border),
                      ),
                      child: Image.asset(
                        'assets/images/help and support.jpg',
                        width: double.infinity,
                        fit: BoxFit.contain,
                        filterQuality: FilterQuality.high,
                        errorBuilder: (_, __, ___) => SizedBox(
                          height: 160,
                          child: Center(
                            child: Icon(
                              Icons.support_agent_rounded,
                              color: palette.primary,
                              size: 54,
                            ),
                          ),
                        ),
                      ),
                    ),
                  ),
                  const SizedBox(height: 24),
                  const _SectionLabel('QUICK ACTIONS'),
                  const SizedBox(height: 14),
                  Row(
                    children: [
                      Expanded(
                        child: _QuickActionCard(
                          icon: Icons.confirmation_num_rounded,
                          title: SupportStrings.raiseTicket,
                          subtitle: SupportStrings.raiseTicketSubtitle,
                          onTap: () => _raiseTicket(context),
                        ),
                      ),
                      const SizedBox(width: 14),
                      Expanded(
                        child: _QuickActionCard(
                          icon: Icons.search_rounded,
                          title: SupportStrings.trackTicket,
                          subtitle: SupportStrings.trackTicketSubtitle,
                          onTap: () => context.push(SupportRoutes.myTickets),
                        ),
                      ),
                    ],
                  ),
                  if (contacts.isEmpty) ...[
                    const SizedBox(height: 28),
                    const SupportContactsNotice(),
                  ],
                  if (contacts.isNotEmpty) ...[
                    const SizedBox(height: 28),
                    const _SectionLabel('CONTACT US'),
                    const SizedBox(height: 14),
                    Material(
                      color: palette.card,
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(18),
                        side: BorderSide(color: palette.border),
                      ),
                      clipBehavior: Clip.antiAlias,
                      child: Column(
                        children: [
                          for (final (index, action) in contacts.indexed) ...[
                            if (index > 0) const Divider(height: 1, indent: 78),
                            _ContactTile(
                              icon: supportContactIcon(action.kind),
                              color: action.kind == SupportContactKind.email ? palette.accent : palette.primary,
                              title: supportContactLabel(action.kind),
                              subtitle: action.value,
                              onTap: () => openSupportContact(context, ref, action),
                            ),
                          ],
                        ],
                      ),
                    ),
                  ],
                  ],
                ),
              ),
            ),
          ],
      ),
    );
  }
}

class _SectionLabel extends StatelessWidget {
  const _SectionLabel(this.text);
  final String text;
  @override
  Widget build(BuildContext context) => Text(
        text,
        style: TextStyle(
          color: context.palette.textMuted,
          fontSize: 12,
          letterSpacing: 0.4,
        ),
      );
}

class _QuickActionCard extends StatelessWidget {
  const _QuickActionCard({
    required this.icon,
    required this.title,
    required this.subtitle,
    required this.onTap,
  });
  final IconData icon;
  final String title;
  final String subtitle;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(16),
      child: Container(
        height: 160,
        padding: const EdgeInsets.all(18),
        decoration: BoxDecoration(
          color: palette.card,
          borderRadius: BorderRadius.circular(16),
          border: Border.all(color: palette.border),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Container(
              width: 52,
              height: 52,
              decoration: BoxDecoration(
                color: palette.primarySoft,
                borderRadius: BorderRadius.circular(14),
              ),
              child: Icon(icon, color: palette.primary),
            ),
            const Spacer(),
            Text(title,
                style: TextStyle(
                    fontSize: 15, fontWeight: FontWeight.w600)),
            Text(
              subtitle,
              style: TextStyle(fontSize: 12, color: palette.textMuted),
            ),
          ],
        ),
      ),
    );
  }
}

class _ContactTile extends StatelessWidget {
  const _ContactTile({
    required this.icon,
    required this.color,
    required this.title,
    required this.subtitle,
    required this.onTap,
  });
  final IconData icon;
  final Color color;
  final String title;
  final String subtitle;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      onTap: onTap,
      minTileHeight: 78,
      leading: Container(
        width: 46,
        height: 46,
        decoration: BoxDecoration(
          color: color.withValues(alpha: 0.12),
          borderRadius: BorderRadius.circular(12),
        ),
        child: Icon(icon, color: color),
      ),
      title: Text(title),
      subtitle: Text(subtitle),
      trailing: Icon(Icons.chevron_right_rounded),
    );
  }
}
