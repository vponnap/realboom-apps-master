import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/network/paged_result.dart';
import 'package:pasupu_kunkuma_matrimony/core/socket/messaging_socket_service.dart';
import 'package:pasupu_kunkuma_matrimony/features/messaging/data/messaging_repository.dart';
import 'package:pasupu_kunkuma_matrimony/features/messaging/domain/message_models.dart';
import 'package:pasupu_kunkuma_matrimony/features/messaging/providers/conversation_providers.dart';

const _me = 'me';
const _them = 'them';

Message _message({String? senderReaction, String? recipientReaction}) =>
    Message(
      id: 'm1',
      conversationId: 'c1',
      senderProfileId: _them,
      content: 'hello',
      sentAt: DateTime.utc(2026, 1, 1),
      senderReaction: senderReaction,
      recipientReaction: recipientReaction,
    );

PagedResult<T> _page<T>(List<T> items) => PagedResult<T>(
  items: items,
  page: 0,
  size: 20,
  totalElements: items.length,
  totalPages: 1,
  last: true,
  first: true,
);

/// Serves one conversation holding one message, and answers reaction calls the
/// way the server does: the message comes back with the member's side set.
class _FakeRepository implements MessagingRepository {
  _FakeRepository({this.failReactions = false});

  final bool failReactions;
  final List<String> calls = [];

  @override
  Future<PagedResult<Conversation>> getConversations({
    int? page,
    int? size,
  }) async => _page([
    Conversation(
      id: 'c1',
      otherProfileId: _them,
      otherProfileFullName: 'Them',
      lastMessagePreview: '',
      lastMessageAt: DateTime.utc(2026, 1, 1),
      createdAt: DateTime.utc(2026, 1, 1),
    ),
  ]);

  @override
  Future<PagedResult<Message>> getMessages(
    String conversationId, {
    required int page,
    required int size,
  }) async => _page([_message()]);

  @override
  Future<void> markRead(String conversationId) async {}

  @override
  Future<Message> setReaction(String messageId, String emoji) async {
    calls.add('set:$emoji');
    if (failReactions) throw Exception('boom');
    return _message().withReaction(_me, emoji);
  }

  @override
  Future<Message> removeReaction(String messageId) async {
    calls.add('remove');
    if (failReactions) throw Exception('boom');
    return _message();
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

class _FakeSocket implements MessagingSocketService {
  @override
  Stream<Map<String, dynamic>> get messages => const Stream.empty();
  @override
  Stream<Map<String, dynamic>> get errors => const Stream.empty();
  @override
  Stream<Map<String, dynamic>> get typing => const Stream.empty();
  @override
  Stream<Map<String, dynamic>> get deletedMessages => const Stream.empty();
  @override
  Future<void> connect() async {}

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

Future<(ProviderContainer, _FakeRepository)> _open({
  bool failReactions = false,
}) async {
  final repo = _FakeRepository(failReactions: failReactions);
  final container = ProviderContainer(
    overrides: [
      messagingRepositoryProvider.overrideWithValue(repo),
      messagingSocketServiceProvider.overrideWithValue(_FakeSocket()),
    ],
  );
  addTearDown(container.dispose);
  await container.read(conversationMessagesProvider(_them).future);
  return (container, repo);
}

String? _mine(ProviderContainer c) => c
    .read(conversationMessagesProvider(_them))
    .requireValue
    .single
    .reactionOf(_me);

void main() {
  test('reacting stores the emoji on the member\'s side', () async {
    final (container, repo) = await _open();
    final ok = await container
        .read(conversationMessagesProvider(_them).notifier)
        .react('m1', '❤️', _me);
    expect(ok, isTrue);
    expect(repo.calls, ['set:❤️']);
    expect(_mine(container), '❤️');
  });

  test('choosing the same emoji again removes the reaction', () async {
    final (container, repo) = await _open();
    final notifier = container.read(
      conversationMessagesProvider(_them).notifier,
    );
    await notifier.react('m1', '👍', _me);
    await notifier.react('m1', '👍', _me);
    expect(repo.calls, ['set:👍', 'remove']);
    expect(_mine(container), isNull);
  });

  test('a failed call rolls the chip back and reports false', () async {
    final (container, repo) = await _open(failReactions: true);
    final ok = await container
        .read(conversationMessagesProvider(_them).notifier)
        .react('m1', '😂', _me);
    expect(ok, isFalse);
    expect(repo.calls, ['set:😂']);
    expect(_mine(container), isNull);
  });

  test('an unknown message is ignored without calling the server', () async {
    final (container, repo) = await _open();
    final ok = await container
        .read(conversationMessagesProvider(_them).notifier)
        .react('nope', '👍', _me);
    expect(ok, isFalse);
    expect(repo.calls, isEmpty);
  });
}
