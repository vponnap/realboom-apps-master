import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_error.dart';
import '../data/helpdesk_repository.dart';
import '../domain/support_models.dart';
import '../support_constants.dart';

/// The organization's helpline. A failed read stays an error (the screens
/// say "unavailable" with a Retry), distinct from "not configured" (every
/// value null), which points the customer to the help-desk tickets.
final supportContactsProvider = FutureProvider<SupportContacts>((ref) {
  return ref.watch(supportContactsRepositoryProvider).fetch();
});

// ── My tickets ────────────────────────────────────────────────────────────

class TicketListState {
  const TicketListState({
    this.items = const [],
    this.page = -1,
    this.hasMore = false,
    this.loading = false,
    this.error = false,
  });

  final List<SupportTicket> items;

  /// Last page loaded (-1 before the first).
  final int page;
  final bool hasMore;
  final bool loading;

  /// The last load failed.
  final bool error;

  TicketListState copyWith({List<SupportTicket>? items, int? page, bool? hasMore, bool? loading, bool? error}) =>
      TicketListState(
        items: items ?? this.items,
        page: page ?? this.page,
        hasMore: hasMore ?? this.hasMore,
        loading: loading ?? this.loading,
        error: error ?? this.error,
      );
}

final ticketListProvider = StateNotifierProvider.autoDispose<TicketListController, TicketListState>((ref) {
  return TicketListController(ref.watch(helpdeskRepositoryProvider));
});

/// The customer's tickets, page by page (newest first).
class TicketListController extends StateNotifier<TicketListState> {
  TicketListController(this._repository) : super(const TicketListState());

  final HelpdeskRepository _repository;

  /// Loads the first page again.
  Future<void> refresh() => _load(0, replace: true);

  /// Loads the next page, if there is one.
  Future<void> loadMore() async {
    if (!state.hasMore || state.loading) return;
    await _load(state.page + 1, replace: false);
  }

  /// Puts a ticket just created at the top.
  void prepend(SupportTicket ticket) {
    state = state.copyWith(items: [ticket, ...state.items.where((t) => t.id != ticket.id)]);
  }

  Future<void> _load(int page, {required bool replace}) async {
    state = state.copyWith(loading: true, error: false);
    try {
      final result = await _repository.listTickets(page: page);
      final known = replace ? <SupportTicket>[] : state.items;
      final ids = known.map((t) => t.id).toSet();
      state = TicketListState(
        items: [...known, ...result.items.where((t) => !ids.contains(t.id))],
        page: result.page,
        hasMore: result.hasMore,
      );
    } catch (_) {
      state = state.copyWith(loading: false, error: true);
    }
  }
}

// ── Ticket thread ─────────────────────────────────────────────────────────

/// Outcome of sending a message in a ticket thread.
enum TicketSendResult { sent, closed, failed, invalid }

class TicketThreadState {
  const TicketThreadState({
    this.ticket,
    this.messages = const [],
    this.loading = true,
    this.error = false,
    this.sending = false,
    this.closed = false,
  });

  final SupportTicket? ticket;
  final List<TicketMessage> messages;
  final bool loading;
  final bool error;
  final bool sending;

  /// The ticket is closed (by its status or a TICKET_CLOSED answer): no more messages.
  final bool closed;

  TicketThreadState copyWith({
    SupportTicket? ticket,
    List<TicketMessage>? messages,
    bool? loading,
    bool? error,
    bool? sending,
    bool? closed,
  }) =>
      TicketThreadState(
        ticket: ticket ?? this.ticket,
        messages: messages ?? this.messages,
        loading: loading ?? this.loading,
        error: error ?? this.error,
        sending: sending ?? this.sending,
        closed: closed ?? this.closed,
      );
}

final ticketThreadProvider =
    StateNotifierProvider.autoDispose.family<TicketThreadController, TicketThreadState, String>((ref, ticketId) {
  return TicketThreadController(ref.watch(helpdeskRepositoryProvider), ticketId);
});

/// One ticket and its messages. The screen calls [refresh] every
/// [SupportCodes.threadPollInterval] while it is open.
class TicketThreadController extends StateNotifier<TicketThreadState> {
  TicketThreadController(this._repository, this.ticketId) : super(const TicketThreadState());

  final HelpdeskRepository _repository;
  final String ticketId;

  /// Re-reads the ticket and its messages. A failure keeps what is shown and
  /// flags [TicketThreadState.error]; the next poll retries.
  Future<void> refresh() async {
    try {
      final results = await Future.wait([
        _repository.getTicket(ticketId),
        _repository.listMessages(ticketId),
      ]);
      if (!mounted) return;
      final ticket = results[0] as SupportTicket;
      state = state.copyWith(
        ticket: ticket,
        messages: results[1] as List<TicketMessage>,
        loading: false,
        error: false,
        closed: state.closed || ticket.isClosed,
      );
    } catch (_) {
      if (!mounted) return;
      state = state.copyWith(loading: false, error: true);
    }
  }

  /// Sends [body] (1..[SupportCodes.maxMessageLength] characters).
  Future<TicketSendResult> send(String body) async {
    final text = body.trim();
    if (text.isEmpty || text.length > SupportCodes.maxMessageLength) return TicketSendResult.invalid;
    if (state.closed) return TicketSendResult.closed;
    if (state.sending) return TicketSendResult.failed;
    state = state.copyWith(sending: true);
    try {
      final message = await _repository.sendMessage(ticketId, text);
      if (!mounted) return TicketSendResult.sent;
      state = state.copyWith(
        sending: false,
        messages: [...state.messages.where((m) => m.id.isEmpty || m.id != message.id), message],
      );
      return TicketSendResult.sent;
    } catch (error) {
      if (!mounted) return TicketSendResult.failed;
      if (ApiError.matches(error, SupportCodes.ticketClosedHttpStatus, SupportCodes.ticketClosed)) {
        state = state.copyWith(
          sending: false,
          closed: true,
          ticket: state.ticket?.copyWith(status: TicketStatuses.closed),
        );
        return TicketSendResult.closed;
      }
      state = state.copyWith(sending: false);
      return TicketSendResult.failed;
    }
  }
}
