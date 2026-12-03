import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/timezone/app_date_time.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../domain/support_models.dart';
import '../../providers/support_providers.dart';
import '../../support_constants.dart';

/// A ticket's conversation with support: the messages, a send box, and a
/// re-read every [SupportCodes.threadPollInterval] while the screen is open.
/// A closed ticket (status CLOSED or a TICKET_CLOSED answer) hides the send
/// box and says so. Route [SupportRoutes.ticketThreadTemplate].
class TicketThreadScreen extends ConsumerStatefulWidget {
  const TicketThreadScreen({super.key, required this.ticketId});

  final String ticketId;

  @override
  ConsumerState<TicketThreadScreen> createState() => _TicketThreadScreenState();
}

class _TicketThreadScreenState extends ConsumerState<TicketThreadScreen> {
  final _input = TextEditingController();
  Timer? _poll;

  TicketThreadController get _controller => ref.read(ticketThreadProvider(widget.ticketId).notifier);

  @override
  void initState() {
    super.initState();
    Future.microtask(() => _controller.refresh());
    _poll = Timer.periodic(SupportCodes.threadPollInterval, (_) {
      if (mounted) unawaited(_controller.refresh());
    });
  }

  @override
  void dispose() {
    _poll?.cancel();
    _input.dispose();
    super.dispose();
  }

  Future<void> _send() async {
    final messenger = ScaffoldMessenger.of(context);
    final result = await _controller.send(_input.text);
    switch (result) {
      case TicketSendResult.sent:
        _input.clear();
      case TicketSendResult.closed:
        messenger.showSnackBar(const SnackBar(content: Text(SupportStrings.closedNotice)));
      case TicketSendResult.failed:
        messenger.showSnackBar(const SnackBar(content: Text(SupportStrings.sendFailed)));
      case TicketSendResult.invalid:
        if (_input.text.trim().length > SupportCodes.maxMessageLength) {
          messenger.showSnackBar(SnackBar(content: Text(SupportStrings.tooLong(SupportCodes.maxMessageLength))));
        }
    }
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(ticketThreadProvider(widget.ticketId));
    final ticket = state.ticket;
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          AppScreenHeader(
            title: ticket?.subject.isNotEmpty == true ? ticket!.subject : SupportStrings.threadTitle,
            subtitle: ticket == null
                ? null
                : [TicketCategories.label(ticket.category), TicketStatuses.label(ticket.status)]
                    .where((p) => p.isNotEmpty)
                    .join('  -  '),
            showNotificationAction: false,
          ),
          if (state.error && !state.loading)
            MaterialBanner(
              content: const Text(SupportStrings.threadLoadFailed),
              actions: [TextButton(onPressed: _controller.refresh, child: const Text(SupportStrings.retry))],
            ),
          Expanded(child: _messages(state)),
          if (state.closed)
            Container(
              width: double.infinity,
              padding: const EdgeInsets.all(16),
              color: palette.backgroundSoft,
              child: Text(
                SupportStrings.closedNotice,
                textAlign: TextAlign.center,
                style: TextStyle(color: palette.textSecondary),
              ),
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
                        key: const ValueKey('ticket-reply'),
                        controller: _input,
                        minLines: 1,
                        maxLines: 4,
                        maxLength: SupportCodes.maxMessageLength,
                        decoration: const InputDecoration(hintText: SupportStrings.messageHint, counterText: ''),
                      ),
                    ),
                    const SizedBox(width: 8),
                    IconButton.filled(
                      key: const ValueKey('ticket-send'),
                      tooltip: SupportStrings.send,
                      onPressed: state.sending ? null : _send,
                      icon: const Icon(Icons.send_rounded),
                    ),
                  ],
                ),
              ),
            ),
        ],
      ),
    );
  }

  Widget _messages(TicketThreadState state) {
    if (state.loading && state.messages.isEmpty) return const Center(child: CircularProgressIndicator());
    if (state.messages.isEmpty) {
      return Center(
        child: Text(SupportStrings.noMessages, style: TextStyle(color: context.palette.textMuted)),
      );
    }
    return ListView.builder(
      padding: const EdgeInsets.all(16),
      itemCount: state.messages.length,
      itemBuilder: (context, index) => TicketMessageBubble(message: state.messages[index]),
    );
  }
}

/// One message: the customer's on the right, support's on the left.
class TicketMessageBubble extends StatelessWidget {
  const TicketMessageBubble({super.key, required this.message});

  final TicketMessage message;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final mine = message.fromRequester;
    final author = mine ? SupportStrings.you : (message.senderName ?? SupportStrings.supportTeam);
    final when = message.createdAt == null ? null : formatInZone(message.createdAt, 'dd MMM, HH:mm');
    return Align(
      alignment: mine ? Alignment.centerRight : Alignment.centerLeft,
      child: Container(
        constraints: BoxConstraints(maxWidth: MediaQuery.sizeOf(context).width * 0.78),
        margin: const EdgeInsets.only(bottom: 10),
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
        decoration: BoxDecoration(
          color: mine ? palette.primarySoft : palette.card,
          borderRadius: BorderRadius.circular(14),
          border: Border.all(color: palette.border),
        ),
        child: Column(
          crossAxisAlignment: mine ? CrossAxisAlignment.end : CrossAxisAlignment.start,
          children: [
            Text(
              when == null ? author : '$author  -  $when',
              style: TextStyle(fontSize: 11, color: palette.textMuted, fontWeight: FontWeight.w600),
            ),
            const SizedBox(height: 4),
            Text(message.body, style: TextStyle(color: palette.textPrimary)),
          ],
        ),
      ),
    );
  }
}
