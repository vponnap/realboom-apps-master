import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/timezone/app_date_time.dart';
import '../../../../core/widgets/app_content_surface.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../../core/widgets/app_ui.dart';
import '../../domain/support_models.dart';
import '../../providers/support_providers.dart';
import '../../support_constants.dart';
import '../widgets/raise_ticket_form.dart';

/// "My tickets": the customer's help-desk tickets, newest first, page by
/// page; a ticket opens its thread. Route [SupportRoutes.myTickets].
class MyTicketsScreen extends ConsumerStatefulWidget {
  const MyTicketsScreen({super.key});

  @override
  ConsumerState<MyTicketsScreen> createState() => _MyTicketsScreenState();
}

class _MyTicketsScreenState extends ConsumerState<MyTicketsScreen> {
  @override
  void initState() {
    super.initState();
    Future.microtask(() => ref.read(ticketListProvider.notifier).refresh());
  }

  Future<void> _newTicket() async {
    final ticket = await showRaiseTicketSheet(context);
    if (ticket == null || !mounted) return;
    ref.read(ticketListProvider.notifier).prepend(ticket);
    ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text(SupportStrings.created)));
    if (ticket.id.isNotEmpty) context.push(SupportRoutes.ticketThread(ticket.id));
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(ticketListProvider);
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      floatingActionButton: FloatingActionButton.extended(
        onPressed: _newTicket,
        icon: const Icon(Icons.add_rounded),
        label: const Text(SupportStrings.newTicket),
      ),
      body: Column(
        children: [
          const AppScreenHeader(
            title: SupportStrings.myTicketsTitle,
            subtitle: SupportStrings.myTicketsSubtitle,
          ),
          Expanded(
            child: AppContentSurface(
              child: RefreshIndicator(
                onRefresh: () => ref.read(ticketListProvider.notifier).refresh(),
                child: _body(state),
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _body(TicketListState state) {
    if (state.items.isEmpty) {
      if (state.loading) return const Center(child: CircularProgressIndicator());
      return ListView(
        physics: const AlwaysScrollableScrollPhysics(),
        padding: const EdgeInsets.all(24),
        children: [
          if (state.error)
            AppEmptyState(
              icon: Icons.cloud_off_rounded,
              title: SupportStrings.loadFailed,
              subtitle: '',
              actionLabel: SupportStrings.retry,
              onAction: () => ref.read(ticketListProvider.notifier).refresh(),
            )
          else
            const AppEmptyState(
              icon: Icons.confirmation_num_outlined,
              title: SupportStrings.noTickets,
              subtitle: SupportStrings.noTicketsBody,
            ),
        ],
      );
    }
    return ListView.separated(
      physics: const AlwaysScrollableScrollPhysics(),
      padding: const EdgeInsets.fromLTRB(16, 16, 16, 96),
      itemCount: state.items.length + (state.hasMore || state.error ? 1 : 0),
      separatorBuilder: (_, __) => const SizedBox(height: 10),
      itemBuilder: (context, index) {
        if (index >= state.items.length) {
          return Center(
            child: TextButton(
              onPressed: state.loading ? null : () => ref.read(ticketListProvider.notifier).loadMore(),
              child: Text(state.error ? SupportStrings.retry : SupportStrings.loadMore),
            ),
          );
        }
        return TicketTile(
          ticket: state.items[index],
          onTap: () => context.push(SupportRoutes.ticketThread(state.items[index].id)),
        );
      },
    );
  }
}

/// One ticket in the list: subject, category, status, last activity.
class TicketTile extends StatelessWidget {
  const TicketTile({super.key, required this.ticket, required this.onTap});

  final SupportTicket ticket;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final when = ticket.lastMessageAt ?? ticket.updatedAt ?? ticket.createdAt;
    return Material(
      color: palette.card,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(16),
        side: BorderSide(color: palette.border),
      ),
      clipBehavior: Clip.antiAlias,
      child: ListTile(
        onTap: onTap,
        title: Text(ticket.subject, maxLines: 1, overflow: TextOverflow.ellipsis),
        subtitle: Text(
          [
            TicketCategories.label(ticket.category),
            TicketStatuses.label(ticket.status),
            if (when != null) formatInZone(when, 'dd MMM, HH:mm'),
          ].where((part) => part.isNotEmpty).join('  -  '),
        ),
        trailing: ticket.unreadForRequester
            ? Chip(label: const Text(SupportStrings.unread), backgroundColor: palette.primarySoft)
            : const Icon(Icons.chevron_right_rounded),
      ),
    );
  }
}
