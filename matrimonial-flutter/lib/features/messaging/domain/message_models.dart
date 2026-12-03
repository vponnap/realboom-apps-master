
/// `ConversationResponse` — only ever exists once an Interest reaches
/// ACCEPTED.
class Conversation {
  const Conversation({
    required this.id,
    required this.otherProfileId,
    required this.otherProfileFullName,
    this.otherProfilePhotoId,
    required this.lastMessagePreview,
    required this.lastMessageAt,
    required this.createdAt,
    this.otherProfileOnline = false,
  });

  final String id;
  final String otherProfileId;
  final String otherProfileFullName;

  /// The other party's main photo. Null when they have none — the avatar falls
  /// back to a placeholder rather than a broken image.
  final String? otherProfilePhotoId;
  final String lastMessagePreview;
  final DateTime lastMessageAt;
  final DateTime createdAt;

  /// A snapshot at the time this list was fetched, not a live push — see
  /// `PresenceService.isOnline` on the backend. Refetch (e.g. on chat-screen
  /// open) rather than expecting this to update on its own.
  final bool otherProfileOnline;

  /// Every nullable field the server can actually send is treated as nullable
  /// here. `ConversationResponse` returns a null `lastMessageAt`/
  /// `lastMessagePreview` for a conversation with no messages in it, and a null
  /// `otherProfileFullName` when the other account is gone — and a bare
  /// `as String` on any of those throws a TypeError, which `guardApi` does not
  /// catch (it only wraps DioException). One such row anywhere in the page took
  /// down the whole conversations list, and with it the chat history, which
  /// resolves its conversation from that same list.
  factory Conversation.fromJson(Map<String, dynamic> json) {
    final createdAt =
        _parseTimestamp(json['createdAt']) ?? DateTime.now().toUtc();
    return Conversation(
      id: json['id'] as String,
      otherProfileId: json['otherProfileId'] as String,
      otherProfileFullName:
          json['otherProfileFullName'] as String? ?? 'Unknown',
      otherProfilePhotoId: json['otherProfilePhotoId'] as String?,
      lastMessagePreview: json['lastMessagePreview'] as String? ?? '',
      // Falls back to when the conversation started: nothing has been said in
      // it yet, so that is the only meaningful time it has.
      lastMessageAt: _parseTimestamp(json['lastMessageAt']) ?? createdAt,
      createdAt: createdAt,
      otherProfileOnline: json['otherProfileOnline'] as bool? ?? false,
    );
  }
}

/// `MessageResponse` — identical shape whether it arrived via the REST
/// `POST /api/messages` response or a live STOMP `/user/queue/messages` push.
/// [content] is null once [deleted] is true — the server blanks it server-side
/// rather than the client hiding already-received text.
class Message {
  const Message({
    required this.id,
    required this.conversationId,
    required this.senderProfileId,
    required this.content,
    required this.sentAt,
    this.readAt,
    this.deleted = false,
    this.attachmentFileRef,
    this.attachmentContentType,
    this.attachmentFileName,
    this.attachmentSizeBytes,
    this.clientMessageId,
    this.sendState = MessageSendState.sent,
    this.senderReaction,
    this.recipientReaction,
  });

  final String id;
  final String conversationId;
  final String senderProfileId;
  final String? content;
  final DateTime sentAt;
  final DateTime? readAt;
  final bool deleted;

  /// Attachment metadata; all null for a plain text message, and cleared by the
  /// server when a message is deleted for everyone.
  final String? attachmentFileRef;
  final String? attachmentContentType;
  final String? attachmentFileName;
  final int? attachmentSizeBytes;

  /// Set by this client on an optimistic copy and echoed back by the server,
  /// which is how the echo is matched to the copy already on screen. Null on
  /// anything this device did not send.
  final String? clientMessageId;

  /// Client-only. A socket send has no reply frame, so a message is `pending`
  /// from the moment it is drawn until its echo arrives, and `failed` if the
  /// server pushes an error carrying its [clientMessageId].
  final MessageSendState sendState;

  /// The emoji each side reacted with; one reaction per member, so a member
  /// changing their mind replaces theirs rather than adding another.
  final String? senderReaction;
  final String? recipientReaction;

  bool get hasAttachment => attachmentFileRef != null;

  /// The signed-in member's own reaction on this message, if any.
  String? reactionOf(String? ownProfileId) =>
      senderProfileId == ownProfileId ? senderReaction : recipientReaction;

  /// This message with the signed-in member's reaction set, or cleared with
  /// null. The other member's reaction is left as it is.
  Message withReaction(String? ownProfileId, String? emoji) {
    final mine = senderProfileId == ownProfileId;
    return Message(
      id: id,
      conversationId: conversationId,
      senderProfileId: senderProfileId,
      content: content,
      sentAt: sentAt,
      readAt: readAt,
      deleted: deleted,
      attachmentFileRef: attachmentFileRef,
      attachmentContentType: attachmentContentType,
      attachmentFileName: attachmentFileName,
      attachmentSizeBytes: attachmentSizeBytes,
      clientMessageId: clientMessageId,
      sendState: sendState,
      senderReaction: mine ? emoji : senderReaction,
      recipientReaction: mine ? recipientReaction : emoji,
    );
  }

  /// Images render inline; anything else shows as a file row.
  bool get isImageAttachment =>
      attachmentContentType?.startsWith('image/') ?? false;

  factory Message.fromJson(Map<String, dynamic> json) => Message(
    id: json['id'] as String,
    conversationId: json['conversationId'] as String,
    senderProfileId: json['senderProfileId'] as String,
    content: json['content'] as String?,
    attachmentFileRef: json['attachmentFileRef'] as String?,
    attachmentContentType: json['attachmentContentType'] as String?,
    attachmentFileName: json['attachmentFileName'] as String?,
    attachmentSizeBytes: (json['attachmentSizeBytes'] as num?)?.toInt(),
    clientMessageId: json['clientMessageId'] as String?,
    sentAt: _parseTimestamp(json['sentAt']) ?? DateTime.now().toUtc(),
    readAt: _parseTimestamp(json['readAt']),
    deleted: json['deleted'] as bool? ?? false,
    senderReaction: json['senderReaction'] as String?,
    recipientReaction: json['recipientReaction'] as String?,
  );

  Message copyWith({
    String? content,
    bool? deleted,
    MessageSendState? sendState,

    /// Only ever set on the server's answer to one of our own sends: the id is
    /// wire-only, so a REST response comes back without the one this device
    /// generated, and stamping it on is what lets the thread find the pending
    /// bubble this message replaces.
    String? clientMessageId,
  }) => Message(
    id: id,
    conversationId: conversationId,
    senderProfileId: senderProfileId,
    content: deleted == true ? null : (content ?? this.content),
    // Deleting for everyone clears the attachment too, matching the server;
    // every other copy keeps it, which the old copyWith silently dropped.
    attachmentFileRef: deleted == true ? null : attachmentFileRef,
    attachmentContentType: deleted == true ? null : attachmentContentType,
    attachmentFileName: deleted == true ? null : attachmentFileName,
    attachmentSizeBytes: deleted == true ? null : attachmentSizeBytes,
    clientMessageId: clientMessageId ?? this.clientMessageId,
    sendState: sendState ?? this.sendState,
    sentAt: sentAt,
    readAt: readAt,
    deleted: deleted ?? this.deleted,
    senderReaction: senderReaction,
    recipientReaction: recipientReaction,
  );
}

/// Reads an `Instant` however the server happened to encode it.
///
/// The same DTO reaches this app down two channels, and they have historically
/// disagreed: REST answers with an ISO-8601 string, while the STOMP broker
/// serializes its own way. A number here is epoch *seconds* with a fractional
/// part (Jackson's `WRITE_DATES_AS_TIMESTAMPS`), not milliseconds - reading it
/// as milliseconds would silently date every message to 1970.
DateTime? _parseTimestamp(Object? value) {
  if (value == null) return null;
  // Kept as parsed (UTC for a `Z` string): the display facade converts it to the
  // effective timezone, which is the device zone unless the user chose another.
  if (value is String) return DateTime.tryParse(value);
  if (value is num) {
    return DateTime.fromMicrosecondsSinceEpoch(
      (value * Duration.microsecondsPerSecond).round(),
      isUtc: true,
    );
  }
  return null;
}

/// Whether a message this device sent has been acknowledged by the server.
/// Purely local — the server has no concept of it.
enum MessageSendState { sent, pending, failed }

/// `MessageAttachmentResponse` — what an upload returns, before the message
/// that carries it is sent.
class MessageAttachment {
  const MessageAttachment({
    required this.fileRef,
    required this.contentType,
    required this.fileName,
    required this.sizeBytes,
  });

  final String fileRef;
  final String contentType;
  final String fileName;
  final int sizeBytes;

  bool get isImage => contentType.startsWith('image/');

  factory MessageAttachment.fromJson(Map<String, dynamic> json) =>
      MessageAttachment(
        fileRef: json['fileRef'] as String,
        contentType:
            json['contentType'] as String? ?? 'application/octet-stream',
        fileName: json['fileName'] as String? ?? 'attachment',
        sizeBytes: (json['sizeBytes'] as num?)?.toInt() ?? 0,
      );
}
