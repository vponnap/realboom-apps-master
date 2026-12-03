import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/features/messaging/domain/message_models.dart';
import 'package:pasupu_kunkuma_matrimony/features/messaging/presentation/widgets/message_attachment_view.dart';

Message _message(Map<String, dynamic> extra) => Message.fromJson({
  'id': 'm1',
  'conversationId': 'c1',
  'senderProfileId': 'p1',
  'sentAt': '2026-09-03T10:00:00Z',
  ...extra,
});

void main() {
  group('Message attachments', () {
    test('a plain text message carries no attachment', () {
      final m = _message({'content': 'hello'});
      expect(m.hasAttachment, isFalse);
      expect(m.isImageAttachment, isFalse);
    });

    test('an image attachment is recognised', () {
      final m = _message({
        'content': null,
        'attachmentFileRef': 'f1',
        'attachmentContentType': 'image/jpeg',
        'attachmentFileName': 'holiday.jpg',
        'attachmentSizeBytes': 2048,
      });
      expect(m.hasAttachment, isTrue);
      expect(m.isImageAttachment, isTrue);
      expect(m.attachmentFileName, 'holiday.jpg');
    });

    /// A PDF must not be rendered as an inline image.
    test('a document is an attachment but not an image', () {
      final m = _message({
        'attachmentFileRef': 'f2',
        'attachmentContentType': 'application/pdf',
      });
      expect(m.hasAttachment, isTrue);
      expect(m.isImageAttachment, isFalse);
    });

    /// The server blanks attachment fields on "delete for everyone"; the
    /// client must not resurrect them from a stale payload.
    test('a deleted message parses with no attachment', () {
      final m = _message({'content': null, 'deleted': true});
      expect(m.hasAttachment, isFalse);
    });
  });

  group('attachment size formatting', () {
    test('scales the unit to the size', () {
      expect(MessageAttachmentView.formatBytes(512), '512 B');
      expect(MessageAttachmentView.formatBytes(2048), '2 KB');
      expect(MessageAttachmentView.formatBytes(3 * 1024 * 1024), '3.0 MB');
    });

    /// An unknown size renders as nothing rather than "0 B".
    test('an absent or zero size renders empty', () {
      expect(MessageAttachmentView.formatBytes(null), '');
      expect(MessageAttachmentView.formatBytes(0), '');
    });
  });

  _sendState();
}

void _sendState() {
  group('optimistic send state', () {
    Message pending() => Message(
      id: 'local-1',
      conversationId: 'c1',
      senderProfileId: 'me',
      content: 'hi',
      sentAt: DateTime(2026, 9, 3),
      clientMessageId: '1',
      sendState: MessageSendState.pending,
    );

    test('a message defaults to sent', () {
      expect(
        Message(
          id: 'm1',
          conversationId: 'c1',
          senderProfileId: 'me',
          content: 'hi',
          sentAt: DateTime(2026, 9, 3),
        ).sendState,
        MessageSendState.sent,
      );
    });

    test('a server echo carries the correlation id back', () {
      final echo = Message.fromJson({
        'id': 'm1',
        'conversationId': 'c1',
        'senderProfileId': 'me',
        'content': 'hi',
        'sentAt': '2026-09-03T10:00:00Z',
        'clientMessageId': '1',
      });
      expect(echo.clientMessageId, '1');
      // The echo is authoritative and already acknowledged.
      expect(echo.sendState, MessageSendState.sent);
    });

    test('failure is recorded without losing the message', () {
      final failed = pending().copyWith(sendState: MessageSendState.failed);
      expect(failed.sendState, MessageSendState.failed);
      expect(failed.content, 'hi');
      expect(failed.clientMessageId, '1');
    });

    /// copyWith used to drop attachments entirely, which would have silently
    /// erased a photo when a message changed state.
    test('copyWith keeps an attachment', () {
      final withFile = Message(
        id: 'm1',
        conversationId: 'c1',
        senderProfileId: 'me',
        content: null,
        sentAt: DateTime(2026, 9, 3),
        attachmentFileRef: 'f1',
        attachmentContentType: 'image/png',
        attachmentFileName: 'a.png',
        attachmentSizeBytes: 10,
      );
      expect(
        withFile.copyWith(sendState: MessageSendState.sent).hasAttachment,
        isTrue,
      );
    });

    /// Delete-for-everyone must take the file with it, matching the server.
    test('deleting clears the attachment', () {
      final withFile = Message(
        id: 'm1',
        conversationId: 'c1',
        senderProfileId: 'me',
        content: 'caption',
        sentAt: DateTime(2026, 9, 3),
        attachmentFileRef: 'f1',
        attachmentContentType: 'image/png',
      );
      final deleted = withFile.copyWith(deleted: true);
      expect(deleted.hasAttachment, isFalse);
      expect(deleted.content, isNull);
    });
  });
}
