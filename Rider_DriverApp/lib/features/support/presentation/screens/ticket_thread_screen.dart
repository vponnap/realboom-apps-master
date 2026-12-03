import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/timezone/app_date_time.dart';
import '../../../more/presentation/widgets/driver_detail_scaffold.dart';
import '../../data/support_repository.dart';
import '../../domain/support_models.dart';
import '../support_strings.dart';

/// One ticket's conversation with support. Re-reads the ticket and its
/// messages every [HelpdeskLimits.threadPollInterval] while open; a closed
/// ticket (status CLOSED, or a 409 TICKET_CLOSED on send) disables replying.
class TicketThreadScreen extends ConsumerStatefulWidget {
  const TicketThreadScreen({super.key, required this.ticketId, this.initialTicket});

  final String ticketId;
  final SupportTicket? initialTicket;

  @override
  ConsumerState<TicketThreadScreen> createState() => _TicketThreadScreenState();
}

class _TicketThreadScreenState extends ConsumerState<TicketThreadScreen> {
  final _reply = TextEditingController();
  final _scroll = ScrollController();
  SupportTicket? _ticket;
  List<TicketMessage> _messages = const [];
  bool _loading = true;
  bool _failed = false;
  bool _sending = false;
  bool _closed = false;
  bool _refreshing = false;
  Timer? _poll;

  @override
  void initState() {
    super.initState();
    _ticket = widget.initialTicket;
    _closed = widget.initialTicket?.isClosed ?? false;
    _refresh();
    _poll = Timer.periodic(HelpdeskLimits.threadPollInterval, (_) => _refresh(silent: true));
  }

  @override
  void dispose() {
    _poll?.cancel();
    _reply.dispose();
    _scroll.dispose();
    super.dispose();
  }

  Future<void> _refresh({bool silent = false}) async {
    if (_refreshing) return;
    _refreshing = true;
    final repository = ref.read(supportRepositoryProvider);
    try {
      final results = await Future.wait<Object>([
        repository.fetchTicket(widget.ticketId),
        repository.fetchMessages(widget.ticketId),
      ]);
      if (!mounted) return;
      final ticket = results[0] as SupportTicket;
      final messages = results[1] as List<TicketMessage>;
      final grew = messages.length > _messages.length;
      setState(() {
        _ticket = ticket;
        _messages = messages;
        _closed = _closed || ticket.isClosed;
        _failed = false;
        _loading = false;
      });
      if (grew) _scrollToEnd();
    } catch (_) {
      // A failed background refresh keeps what is shown; the first load shows the error.
      if (mounted && !silent) {
        setState(() {
          _failed = _messages.isEmpty;
          _loading = false;
        });
      }
    } finally {
      _refreshing = false;
    }
  }

  void _scrollToEnd() {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted || !_scroll.hasClients) return;
      _scroll.jumpTo(_scroll.position.maxScrollExtent);
    });
  }

  Future<void> _send() async {
    final body = _reply.text.trim();
    if (body.isEmpty || _sending || _closed) return;
    setState(() => _sending = true);
    try {
      final sent = await ref.read(supportRepositoryProvider).sendMessage(widget.ticketId, body);
      if (!mounted) return;
      _reply.clear();
      setState(() => _messages = [..._messages.where((m) => m.id.isEmpty || m.id != sent.id), sent]);
      _scrollToEnd();
    } on HelpdeskException catch (e) {
      if (!mounted) return;
      if (e.isTicketClosed) {
        setState(() {
          _closed = true;
          _ticket = _ticket?.withStatus(TicketStatuses.closed);
        });
        _showMessage(SupportStrings.ticketClosed);
      } else {
        _showMessage(e.isNetwork ? SupportStrings.network : SupportStrings.sendFailed);
      }
    } catch (_) {
      if (mounted) _showMessage(SupportStrings.sendFailed);
    } finally {
      if (mounted) setState(() => _sending = false);
    }
  }

  void _showMessage(String text) {
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(text)));
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final ticket = _ticket;
    return DriverDetailScaffold(
      title: ticket?.subject.isNotEmpty == true ? ticket!.subject : SupportStrings.myTickets,
      subtitle: ticket == null
          ? SupportStrings.threadSubtitle
          : '${SupportStrings.categoryLabel(ticket.category)} · ${SupportStrings.statusLabel(ticket.status)}',
      icon: Icons.forum_outlined,
      accent: palette.primary,
      fallbackRoute: '/support/tickets',
      child: Column(
        children: [
          Expanded(child: _buildMessages(context)),
          if (_closed)
            Container(
              key: const ValueKey('thread-closed'),
              width: double.infinity,
              padding: const EdgeInsets.all(12),
              color: palette.warning.withValues(alpha: 0.12),
              child: Text(SupportStrings.ticketClosed, style: TextStyle(color: palette.textPrimary)),
            )
          else
            SafeArea(
              top: false,
              child: Padding(
                padding: const EdgeInsets.fromLTRB(12, 8, 12, 12),
                child: Row(
                  children: [
                    Expanded(
                      child: TextField(
                        key: const ValueKey('thread-reply'),
                        controller: _reply,
                        minLines: 1,
                        maxLines: 4,
                        maxLength: HelpdeskLimits.messageMaxLength,
                        decoration: const InputDecoration(hintText: SupportStrings.replyHint, counterText: ''),
                      ),
                    ),
                    const SizedBox(width: 8),
                    IconButton.filled(
                      key: const ValueKey('thread-send'),
                      tooltip: SupportStrings.send,
                      onPressed: _sending ? null : _send,
                      icon: _sending
                          ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2))
                          : const Icon(Icons.send_rounded),
                    ),
                  ],
                ),
              ),
            ),
        ],
      ),
    );
  }

  Widget _buildMessages(BuildContext context) {
    final palette = context.palette;
    if (_loading && _messages.isEmpty) return const Center(child: CircularProgressIndicator());
    if (_failed) {
      return Center(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(SupportStrings.threadFailed, style: TextStyle(color: palette.error)),
            TextButton(onPressed: _refresh, child: const Text(SupportStrings.retry)),
          ],
        ),
      );
    }
    if (_messages.isEmpty) {
      return Center(child: Text(SupportStrings.threadEmpty, style: TextStyle(color: palette.textSecondary)));
    }
    return ListView.builder(
      controller: _scroll,
      padding: const EdgeInsets.fromLTRB(12, 12, 12, 12),
      itemCount: _messages.length,
      itemBuilder: (context, i) => _Bubble(message: _messages[i]),
    );
  }
}

class _Bubble extends StatelessWidget {
  const _Bubble({required this.message});

  final TicketMessage message;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final mine = message.fromMe;
    final who = mine ? SupportStrings.you : (message.senderName ?? SupportStrings.supportTeam);
    final when = message.createdAt == null ? '' : formatInZone(message.createdAt, SupportStrings.dateTimePattern);
    return Align(
      alignment: mine ? Alignment.centerRight : Alignment.centerLeft,
      child: Container(
        margin: const EdgeInsets.symmetric(vertical: 4),
        padding: const EdgeInsets.all(10),
        constraints: BoxConstraints(maxWidth: MediaQuery.of(context).size.width * 0.78),
        decoration: BoxDecoration(
          color: mine ? palette.primary.withValues(alpha: 0.14) : palette.card,
          borderRadius: BorderRadius.circular(12),
          border: Border.all(color: palette.border),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              when.isEmpty ? who : '$who · $when',
              style: TextStyle(color: palette.textMuted, fontSize: 11, fontWeight: FontWeight.w700),
            ),
            const SizedBox(height: 4),
            Text(message.body, style: TextStyle(color: palette.textPrimary)),
          ],
        ),
      ),
    );
  }
}
