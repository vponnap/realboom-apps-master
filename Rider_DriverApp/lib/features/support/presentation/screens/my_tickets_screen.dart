import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/timezone/app_date_time.dart';
import '../../../../core/widgets/app_card.dart';
import '../../../more/presentation/widgets/driver_detail_scaffold.dart';
import '../../data/support_repository.dart';
import '../../domain/support_models.dart';
import '../support_strings.dart';

/// The driver's support tickets, newest first, a page at a time.
class MyTicketsScreen extends ConsumerStatefulWidget {
  const MyTicketsScreen({super.key});

  @override
  ConsumerState<MyTicketsScreen> createState() => _MyTicketsScreenState();
}

class _MyTicketsScreenState extends ConsumerState<MyTicketsScreen> {
  final List<SupportTicket> _tickets = [];
  int _nextPage = 0;
  int _total = 0;
  bool _loading = false;
  bool _failed = false;

  bool get _hasMore => _tickets.length < _total;

  @override
  void initState() {
    super.initState();
    _reload();
  }

  Future<void> _reload() async {
    _tickets.clear();
    _nextPage = 0;
    _total = 0;
    await _loadMore();
  }

  Future<void> _loadMore() async {
    if (_loading) return;
    setState(() {
      _loading = true;
      _failed = false;
    });
    try {
      final page = await ref.read(supportRepositoryProvider).fetchTickets(page: _nextPage);
      if (!mounted) return;
      setState(() {
        final known = _tickets.map((t) => t.id).toSet();
        _tickets.addAll(page.items.where((t) => !known.contains(t.id)));
        _total = page.total;
        _nextPage = page.page + 1;
      });
    } catch (_) {
      if (mounted) setState(() => _failed = true);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _openNew() async {
    await context.push(SupportRoutes.newTicket);
    if (mounted) await _reload();
  }

  Future<void> _openTicket(SupportTicket ticket) async {
    await context.push(SupportRoutes.ticket(ticket.id), extra: ticket);
    if (mounted) await _reload();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return DriverDetailScaffold(
      title: SupportStrings.ticketsTitle,
      subtitle: SupportStrings.ticketsSubtitle,
      icon: Icons.forum_outlined,
      accent: palette.primary,
      fallbackRoute: '/support',
      actions: [
        IconButton(
          key: const ValueKey('tickets-new'),
          tooltip: SupportStrings.raiseTicket,
          onPressed: _openNew,
          icon: const Icon(Icons.add_comment_outlined),
        ),
      ],
      child: RefreshIndicator(
        onRefresh: _reload,
        child: ListView(
          padding: DriverDetailScaffold.listPadding(context),
          children: [
            if (_tickets.isEmpty && !_loading && !_failed)
              Padding(
                padding: const EdgeInsets.symmetric(vertical: 32),
                child: Column(
                  children: [
                    Text(SupportStrings.ticketsEmpty, style: TextStyle(color: palette.textSecondary)),
                    const SizedBox(height: 12),
                    FilledButton(onPressed: _openNew, child: const Text(SupportStrings.raiseTicket)),
                  ],
                ),
              ),
            for (final ticket in _tickets) ...[
              _TicketTile(ticket: ticket, onTap: () => _openTicket(ticket)),
              const SizedBox(height: 10),
            ],
            if (_failed)
              Row(
                children: [
                  Expanded(child: Text(SupportStrings.ticketsFailed, style: TextStyle(color: palette.error))),
                  TextButton(onPressed: _loadMore, child: const Text(SupportStrings.retry)),
                ],
              ),
            if (_loading)
              const Padding(
                padding: EdgeInsets.all(16),
                child: Center(child: CircularProgressIndicator()),
              )
            else if (_hasMore && !_failed)
              OutlinedButton(
                key: const ValueKey('tickets-load-more'),
                onPressed: _loadMore,
                child: const Text(SupportStrings.loadMore),
              ),
          ],
        ),
      ),
    );
  }
}

class _TicketTile extends StatelessWidget {
  const _TicketTile({required this.ticket, required this.onTap});

  final SupportTicket ticket;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final when = ticket.lastMessageAt ?? ticket.updatedAt ?? ticket.createdAt;
    return AppCard(
      padding: EdgeInsets.zero,
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(18),
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Expanded(
                    child: Text(
                      ticket.subject,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w800),
                    ),
                  ),
                  _StatusChip(status: ticket.status),
                ],
              ),
              const SizedBox(height: 6),
              Wrap(
                spacing: 8,
                children: [
                  Text(SupportStrings.categoryLabel(ticket.category), style: TextStyle(color: palette.textSecondary, fontSize: 12)),
                  if (ticket.rideId != null)
                    Text(SupportStrings.rideLabel(ticket.rideId!), style: TextStyle(color: palette.textSecondary, fontSize: 12)),
                  if (when != null)
                    Text(formatInZone(when, SupportStrings.dateTimePattern), style: TextStyle(color: palette.textMuted, fontSize: 12)),
                  if (ticket.unreadForRequester)
                    Text(SupportStrings.unread, style: TextStyle(color: palette.primary, fontSize: 12, fontWeight: FontWeight.w800)),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _StatusChip extends StatelessWidget {
  const _StatusChip({required this.status});

  final String status;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final color = switch (status) {
      TicketStatuses.resolved || TicketStatuses.closed => palette.success,
      TicketStatuses.inProgress => palette.primary,
      _ => palette.warning,
    };
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
      decoration: BoxDecoration(color: color.withValues(alpha: 0.12), borderRadius: BorderRadius.circular(8)),
      child: Text(
        SupportStrings.statusLabel(status),
        style: TextStyle(color: color, fontSize: 11, fontWeight: FontWeight.w800),
      ),
    );
  }
}
