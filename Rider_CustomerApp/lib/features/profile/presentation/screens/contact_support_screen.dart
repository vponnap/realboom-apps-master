import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/platform/external_actions.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_content_surface.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../support/domain/support_models.dart';
import '../../../support/presentation/support_contact_helpers.dart';
import '../../../support/presentation/widgets/raise_ticket_form.dart';
import '../../../support/support_constants.dart';

/// Profile -> Contact us: the organization's helpline (from Config, buttons
/// hidden when not set) and a help-desk ticket form (POST /helpdesk/tickets;
/// the retired Rider_CustomerService ticket API is no longer used).
class ContactSupportScreen extends ConsumerStatefulWidget {
  const ContactSupportScreen({super.key});

  @override
  ConsumerState<ContactSupportScreen> createState() =>
      _ContactSupportScreenState();
}

class _ContactSupportScreenState extends ConsumerState<ContactSupportScreen> {
  void _onCreated(SupportTicket ticket) {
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
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          const AppScreenHeader(
            title: 'Contact Us',
            subtitle: 'Talk to the rider support team',
          ),
          Expanded(
            child: AppContentSurface(
              child: ListView(
                keyboardDismissBehavior:
                    ScrollViewKeyboardDismissBehavior.onDrag,
                padding: const EdgeInsets.fromLTRB(20, 22, 20, 36),
                children: [
                  Container(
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
                            color:
                                palette.textOnPrimary.withValues(alpha: 0.14),
                            borderRadius: BorderRadius.circular(19),
                          ),
                          child: Icon(
                            Icons.support_agent_rounded,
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
                                'How can we help?',
                                style: TextStyle(
                                  color: palette.textOnPrimary,
                                  fontSize: 20,
                                  fontWeight: FontWeight.w900,
                                ),
                              ),
                              const SizedBox(height: 5),
                              Text(
                                'Support for trips, payments, refunds and '
                                'account questions.',
                                style: TextStyle(
                                  color: palette.textOnPrimary
                                      .withValues(alpha: 0.76),
                                  fontSize: 12,
                                  height: 1.4,
                                ),
                              ),
                            ],
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 22),
                  Text(
                    'Contact options',
                    style: TextStyle(
                      color: palette.textPrimary,
                      fontSize: 17,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  const SizedBox(height: 12),
                  const SupportContactsNotice(),
                  const SizedBox(height: 10),
                  for (final action in watchSupportContactActions(ref)) ...[
                    _ContactCard(
                      icon: supportContactIcon(action.kind),
                      color: action.kind == SupportContactKind.email ? palette.accent : palette.secondary,
                      title: supportContactLabel(action.kind),
                      value: action.value,
                      detail: '',
                      onTap: () => openSupportContact(context, ref, action),
                    ),
                    const SizedBox(height: 10),
                  ],
                  _ContactCard(
                    icon: Icons.location_on_rounded,
                    color: palette.error,
                    title: 'Head office',
                    value: 'T-HUB, Knowledge City, Hyderabad',
                    detail: 'Raidurgam, Telangana 500081',
                    onTap: () => openExternalOrNotify(
                      context,
                      ref,
                      Uri.https('www.google.com', '/maps/search/', {
                        'api': '1',
                        'query': 'T-HUB Knowledge City Hyderabad',
                      }),
                      failureMessage: SupportStrings.launchFailed,
                    ),
                  ),
                  const SizedBox(height: 26),
                  Container(
                    padding: const EdgeInsets.all(18),
                    decoration: BoxDecoration(
                      color: palette.card,
                      borderRadius: BorderRadius.circular(22),
                      border: Border.all(color: palette.border),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'Send us a message',
                          style: TextStyle(
                            color: palette.textPrimary,
                            fontSize: 17,
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                        const SizedBox(height: 5),
                        Text(
                          'Include your ride ID for booking-related questions.',
                          style: TextStyle(
                            color: palette.textMuted,
                            fontSize: 12,
                          ),
                        ),
                        const SizedBox(height: 16),
                        RaiseTicketForm(showRideId: true, onCreated: _onCreated),
                      ],
                    ),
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

class _ContactCard extends StatelessWidget {
  const _ContactCard({
    required this.icon,
    required this.color,
    required this.title,
    required this.value,
    required this.detail,
    required this.onTap,
  });

  final IconData icon;
  final Color color;
  final String title;
  final String value;
  final String detail;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Material(
      color: palette.card,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(18),
        side: BorderSide(color: palette.border),
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Row(
            children: [
              Container(
                width: 48,
                height: 48,
                decoration: BoxDecoration(
                  color: color.withValues(alpha: 0.11),
                  borderRadius: BorderRadius.circular(15),
                ),
                child: Icon(icon, color: color),
              ),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      title,
                      style: TextStyle(
                        color: palette.textPrimary,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 3),
                    Text(
                      value,
                      style: TextStyle(
                        color: color,
                        fontSize: 13,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    if (detail.isNotEmpty) const SizedBox(height: 2),
                    if (detail.isNotEmpty)
                      Text(
                      detail,
                      style: TextStyle(
                        color: palette.textMuted,
                        fontSize: 11,
                      ),
                    ),
                  ],
                ),
              ),
              Icon(Icons.chevron_right_rounded, color: palette.textMuted),
            ],
          ),
        ),
      ),
    );
  }
}
