import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/features/messaging/domain/message_models.dart';

Message _message({String? senderReaction, String? recipientReaction}) =>
    Message.fromJson({
      'id': 'm1',
      'conversationId': 'c1',
      'senderProfileId': 'me',
      'content': 'hi',
      'sentAt': '2026-01-01T10:00:00Z',
      'senderReaction': senderReaction,
      'recipientReaction': recipientReaction,
    });

void main() {
  test('fromJson reads both reactions and tolerates their absence', () {
    final m = _message(senderReaction: '👍', recipientReaction: '❤️');
    expect(m.senderReaction, '👍');
    expect(m.recipientReaction, '❤️');
    final bare = _message();
    expect(bare.senderReaction, isNull);
    expect(bare.recipientReaction, isNull);
  });

  test('reactionOf returns the reaction for the member asking', () {
    final m = _message(senderReaction: '👍', recipientReaction: '❤️');
    expect(m.reactionOf('me'), '👍');
    expect(m.reactionOf('them'), '❤️');
  });

  test('withReaction changes only the own side and can clear it', () {
    final m = _message(senderReaction: '👍', recipientReaction: '❤️');
    final mine = m.withReaction('me', '😂');
    expect(mine.senderReaction, '😂');
    expect(mine.recipientReaction, '❤️');
    final theirs = m.withReaction('them', null);
    expect(theirs.senderReaction, '👍');
    expect(theirs.recipientReaction, isNull);
  });

  test('copyWith keeps reactions', () {
    final m = _message(senderReaction: '👍').copyWith(clientMessageId: 'x');
    expect(m.senderReaction, '👍');
  });
}
