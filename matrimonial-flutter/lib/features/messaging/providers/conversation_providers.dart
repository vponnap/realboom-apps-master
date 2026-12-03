import 'dart:async';

import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../../../core/socket/messaging_socket_service.dart';
import '../../profile/providers/my_profile_provider.dart';
import '../data/messaging_repository.dart';
import '../domain/message_models.dart';

part 'conversation_providers.g.dart';

@riverpod
Future<List<Conversation>> conversations(Ref ref) {
  return ref
      .watch(messagingRepositoryProvider)
      .getConversations()
      .then((p) => p.items);
}

const _pageSize = 20;

/// Whether [otherProfileId] is currently typing in this chat — driven by
/// `/user/queue/typing` pushes, with a safety auto-clear in case the
/// explicit `typing:false` event is ever missed (e.g. the other side's app
/// backgrounds mid-keystroke).
@riverpod
class TypingState extends _$TypingState {
  Timer? _clearTimer;

  @override
  bool build(String otherProfileId) {
    ref.onDispose(() => _clearTimer?.cancel());
    return false;
  }

  void set(bool value) {
    _clearTimer?.cancel();
    state = value;
    if (value) {
      _clearTimer = Timer(const Duration(seconds: 5), () => state = false);
    }
  }
}

/// Live chat state for one *other profile* — deliberately keyed by
/// [otherProfileId], not a conversationId. matrimonial-api only creates a
/// Conversation lazily on the first `POST /api/messages` (see
/// MessagingService.findOrCreateConversation) — a mutual match that hasn't
/// exchanged a first message yet has no Conversation row at all, so a chat
/// screen that required one up front would never be able to open. This looks
/// up any existing conversation for history, but works equally well with none.
///
/// Division of labour between the two channels, after live-sending over STOMP
/// proved to be the wrong trade:
///
///  * **REST owns sending and history.** `POST /api/messages` answers with the
///    persisted message — a real id, the server's timestamp, and the
///    conversation id — on the same call. A STOMP SEND has no reply frame, so
///    a socket send could only ever be *hoped* to have persisted, and the one
///    signal that it had (the server's echo) was also the one that could go
///    missing. Every send therefore goes over REST now, including retries.
///  * **The socket owns live delivery only.** Incoming messages, typing and
///    delete pushes. It is connected in the background and is never awaited on
///    the way to the history: a socket that could not connect used to fail this
///    provider's build outright, which emptied the chat screen of history that
///    was sitting on the server the whole time.
@riverpod
class ConversationMessages extends _$ConversationMessages {
  StreamSubscription<Map<String, dynamic>>? _subscription;
  StreamSubscription<Map<String, dynamic>>? _typingSubscription;
  StreamSubscription<Map<String, dynamic>>? _deletedSubscription;

  String? _conversationId;

  /// Page 0 is the *newest* slice (see MessagingService.listMessagesPage), so
  /// paging backwards through history means counting this up.
  int _oldestPageLoaded = 0;
  bool _hasMoreHistory = false;
  bool _loadingEarlier = false;

  /// True once the REST history has landed. Until then `state` does not exist
  /// yet and anything assigned to it would be overwritten by build()'s return
  /// value — live pushes that arrive in that window are held in [_buffered]
  /// and folded into the first state instead of being dropped.
  bool _historyLoaded = false;
  final List<Message> _buffered = [];

  bool get hasMoreHistory => _hasMoreHistory;

  @override
  Future<List<Message>> build(String otherProfileId) async {
    final socket = ref.watch(messagingSocketServiceProvider);
    _listen(socket, otherProfileId);
    // Deliberately not awaited, and its failure deliberately swallowed: the
    // socket is an enhancement to a chat, not a precondition for reading one.
    unawaited(_connectQuietly(socket));

    final repo = ref.read(messagingRepositoryProvider);
    // Fetched fresh rather than read off `conversationsProvider`'s cache: a
    // conversation created by a send moments ago is not in that cache, and
    // reading the stale list found no conversation — so re-opening a chat that
    // had just been used showed an empty thread with its history apparently
    // gone. Watching the provider instead is not an option here: this notifier
    // invalidates it, which would rebuild it in a loop.
    final conversations = (await repo.getConversations()).items;
    final matches = conversations.where(
      (c) => c.otherProfileId == otherProfileId,
    );
    final existing = matches.isEmpty ? null : matches.first;
    if (existing == null) {
      // No first message sent yet on either side — a normal, valid state, not
      // an error. The chat starts empty and creates the conversation the
      // moment either side sends something.
      _historyLoaded = true;
      return _drainBuffer(const []);
    }

    _conversationId = existing.id;
    _oldestPageLoaded = 0;
    final latest = await repo.getMessages(
      existing.id,
      page: 0,
      size: _pageSize,
    );
    _hasMoreHistory = !latest.last;
    unawaited(repo.markRead(existing.id));
    _historyLoaded = true;
    return _drainBuffer(latest.items);
  }

  Future<void> _connectQuietly(MessagingSocketService socket) async {
    try {
      await socket.connect();
    } catch (_) {
      // Live delivery is unavailable this session; history, sending and the
      // rest of the screen carry on over REST.
    }
  }

  void _listen(MessagingSocketService socket, String otherProfileId) {
    _subscription = socket.messages.listen((data) {
      final incoming = Message.fromJson(data);
      final fromThem = data['senderProfileId'] == otherProfileId;
      // Anything that is neither theirs nor an echo of ours in *this* thread
      // belongs to another chat.
      if (!fromThem && incoming.conversationId != _conversationId) return;

      if (!_historyLoaded) {
        _buffered.add(incoming);
        return;
      }

      // First message on either side: the server has just created the
      // conversation, so the cached list (conversations screen, home-screen
      // counts) is now out of date.
      if (_conversationId == null) {
        _conversationId = incoming.conversationId;
        ref.invalidate(conversationsProvider);
      }

      state = AsyncData(_upsert(state.value ?? const [], incoming));
      if (fromThem) {
        unawaited(
          ref
              .read(messagingRepositoryProvider)
              .markRead(incoming.conversationId),
        );
      }
    });
    ref.onDispose(() => _subscription?.cancel());

    _typingSubscription = socket.typing.listen((data) {
      if (data['profileId'] != otherProfileId) return;
      ref
          .read(typingStateProvider(otherProfileId).notifier)
          .set(data['typing'] as bool? ?? false);
    });
    ref.onDispose(() => _typingSubscription?.cancel());

    _deletedSubscription = socket.deletedMessages.listen((data) {
      if (data['conversationId'] != _conversationId) return;
      final messageId = data['messageId'] as String?;
      if (messageId == null) return;
      final current = state.value ?? const <Message>[];
      state = AsyncData([
        for (final m in current)
          if (m.id == messageId) m.copyWith(deleted: true) else m,
      ]);
    });
    ref.onDispose(() => _deletedSubscription?.cancel());
  }

  List<Message> _drainBuffer(List<Message> history) {
    var merged = _sorted(history);
    for (final message in _buffered) {
      merged = _upsert(merged, message);
    }
    _buffered.clear();
    return merged;
  }

  /// Inserts [incoming], replacing any copy of the same message already on
  /// screen. The match is by server id *or* by correlation id, because the same
  /// message legitimately arrives twice by two routes — the socket echo and the
  /// REST response to our own send — in whichever order the network delivers
  /// them, and an optimistic bubble has no server id to match on yet.
  List<Message> _upsert(List<Message> current, Message incoming) {
    var replaced = false;
    final next = <Message>[];
    for (final m in current) {
      final sameMessage =
          m.id == incoming.id ||
          (m.clientMessageId != null &&
              m.clientMessageId == incoming.clientMessageId);
      if (sameMessage) {
        if (replaced) continue;
        next.add(incoming);
        replaced = true;
      } else {
        next.add(m);
      }
    }
    if (!replaced) next.add(incoming);
    return _sorted(next);
  }

  List<Message> _sorted(List<Message> messages) {
    final copy = [...messages];
    copy.sort((a, b) => a.sentAt.compareTo(b.sentAt));
    return copy;
  }

  void _markFailed(String clientMessageId) {
    final current = state.value ?? const <Message>[];
    state = AsyncData([
      for (final m in current)
        if (m.clientMessageId == clientMessageId)
          m.copyWith(sendState: MessageSendState.failed)
        else
          m,
    ]);
  }

  /// Re-reads the newest page so the other member's read receipts, reactions and
  /// deletions appear without reopening the chat (the web app polls the same
  /// way). Quiet on failure: the thread on screen simply stays as it is.
  Future<void> refreshLatest() async {
    final conversationId = _conversationId;
    if (conversationId == null || state.value == null) return;
    try {
      final latest = await ref
          .read(messagingRepositoryProvider)
          .getMessages(conversationId, page: 0, size: _pageSize);
      var next = state.value ?? const <Message>[];
      for (final m in latest.items) {
        next = _upsert(next, m);
      }
      state = AsyncData(next);
    } catch (_) {
      // A missed refresh is retried on the next tick.
    }
  }

  /// Pages backwards into older history. Page 0 is the newest slice, so each
  /// call asks for the next page *up*; `last` on the page envelope — not a
  /// short page — is what says there is nothing older left.
  Future<void> loadEarlier() async {
    final conversationId = _conversationId;
    if (conversationId == null ||
        !_hasMoreHistory ||
        _loadingEarlier ||
        state.value == null) {
      return;
    }
    _loadingEarlier = true;
    try {
      final nextPage = _oldestPageLoaded + 1;
      final older = await ref
          .read(messagingRepositoryProvider)
          .getMessages(conversationId, page: nextPage, size: _pageSize);
      _oldestPageLoaded = nextPage;
      _hasMoreHistory = !older.last;
      if (older.items.isEmpty) return;
      final current = state.value ?? const <Message>[];
      final ids = current.map((m) => m.id).toSet();
      state = AsyncData(
        _sorted([...current, ...older.items.where((m) => !ids.contains(m.id))]),
      );
    } finally {
      _loadingEarlier = false;
    }
  }

  /// Sends over REST — `POST /api/messages`, the same endpoint that persists
  /// the message, creates the Conversation on a genuinely first message, pushes
  /// it to the recipient's socket and sends their push notification. The copy
  /// drawn immediately is marked `pending` and replaced by the server's own on
  /// response, so a failure is a bubble the customer can retry rather than a
  /// message that silently never existed.
  ///
  /// Text, an attachment, or both — the optimistic-append and first-message
  /// bookkeeping is identical either way, so attachments reuse this path.
  Future<bool> send(
    String receiverProfileId,
    String content, {
    String? attachmentFileRef,
    String? attachmentFileName,
  }) {
    final clientMessageId = '${DateTime.now().microsecondsSinceEpoch}';
    return _sendOverRest(
      receiverProfileId: receiverProfileId,
      clientMessageId: clientMessageId,
      content: content,
      attachmentFileRef: attachmentFileRef,
      attachmentFileName: attachmentFileName,
      optimistic: Message(
        // Namespaced so it can never collide with a server id, and so a stale
        // local copy is obvious in a log.
        id: 'local-$clientMessageId',
        conversationId: _conversationId ?? '',
        senderProfileId: ref.read(myProfileControllerProvider).value?.id ?? '',
        content: content.isEmpty ? null : content,
        attachmentFileRef: attachmentFileRef,
        attachmentFileName: attachmentFileName,
        // The type is unknown until the server answers; leaving it null keeps a
        // document from briefly rendering as a broken picture.
        attachmentContentType: null,
        sentAt: DateTime.now().toUtc(),
        clientMessageId: clientMessageId,
        sendState: MessageSendState.pending,
      ),
    );
  }

  /// Re-sends a message that failed. Never automatic — an auto-retry could
  /// duplicate a message the server did receive but failed to answer for, and
  /// only the customer can judge whether that matters.
  Future<bool> retryFailed(String receiverProfileId, Message failed) {
    final clientMessageId =
        failed.clientMessageId ?? '${DateTime.now().microsecondsSinceEpoch}';
    return _sendOverRest(
      receiverProfileId: receiverProfileId,
      clientMessageId: clientMessageId,
      content: failed.content ?? '',
      attachmentFileRef: failed.attachmentFileRef,
      attachmentFileName: failed.attachmentFileName,
      optimistic: failed.copyWith(sendState: MessageSendState.pending),
    );
  }

  Future<bool> _sendOverRest({
    required String receiverProfileId,
    required String clientMessageId,
    required String content,
    required Message optimistic,
    String? attachmentFileRef,
    String? attachmentFileName,
  }) async {
    // Drawn first so the thread reacts to the tap immediately; _upsert makes
    // this the same slot the server's copy lands in.
    state = AsyncData(_upsert(state.value ?? const [], optimistic));

    try {
      final sent = await ref
          .read(messagingRepositoryProvider)
          .sendMessage(
            receiverProfileId: receiverProfileId,
            content: content,
            attachmentFileRef: attachmentFileRef,
            attachmentFileName: attachmentFileName,
          );
      _conversationId ??= sent.conversationId;
      // The response's own correlation id is echoed back by the server, but
      // stamp ours on regardless so the upsert always finds the pending bubble
      // to replace.
      state = AsyncData(
        _upsert(
          state.value ?? const [],
          sent.copyWith(clientMessageId: clientMessageId),
        ),
      );
      // Keeps the conversations list's preview, ordering and unread counts
      // honest — and is what puts a brand new conversation into that list at
      // all, which is where re-opening this chat looks for its history.
      ref.invalidate(conversationsProvider);
      return true;
    } catch (_) {
      _markFailed(clientMessageId);
      return false;
    }
  }

  /// "Delete for everyone" — sender-only, server-enforced. Replaces the local
  /// copy with the server's response (content blanked, deleted:true) rather
  /// than removing it, so both sides render the same "message deleted"
  /// placeholder.
  Future<bool> deleteMessage(String messageId) async {
    try {
      final updated = await ref
          .read(messagingRepositoryProvider)
          .deleteMessage(messageId);
      final current = state.value ?? const <Message>[];
      state = AsyncData([
        for (final m in current)
          if (m.id == messageId) updated else m,
      ]);
      return true;
    } catch (_) {
      return false;
    }
  }

  /// Sets [emoji] as the member's reaction on a message, or removes it when
  /// the same emoji is chosen again. Applied locally first so the chip appears
  /// at once, then replaced by the server's copy; rolled back if the call fails.
  Future<bool> react(
    String messageId,
    String emoji,
    String? ownProfileId,
  ) async {
    final before = state.value ?? const <Message>[];
    final target = before.where((m) => m.id == messageId).firstOrNull;
    if (target == null || target.deleted) return false;
    final removing = target.reactionOf(ownProfileId) == emoji;
    state = AsyncData([
      for (final m in before)
        if (m.id == messageId)
          m.withReaction(ownProfileId, removing ? null : emoji)
        else
          m,
    ]);
    try {
      final repo = ref.read(messagingRepositoryProvider);
      final updated = removing
          ? await repo.removeReaction(messageId)
          : await repo.setReaction(messageId, emoji);
      state = AsyncData([
        for (final m in state.value ?? before)
          if (m.id == messageId) updated else m,
      ]);
      return true;
    } catch (_) {
      state = AsyncData(before);
      return false;
    }
  }

  /// No-op until a conversation actually exists (see class doc) — a chat that
  /// hasn't exchanged a first message has nothing to key the typing event on.
  void sendTyping(bool isTyping) {
    final conversationId = _conversationId;
    if (conversationId == null) return;
    ref
        .read(messagingSocketServiceProvider)
        .sendTyping(conversationId: conversationId, typing: isTyping);
  }
}
