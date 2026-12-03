import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_call.dart';
import '../../../core/network/dio_client.dart';
import '../../../core/network/paged_result.dart';
import '../domain/message_models.dart';

final messagingRepositoryProvider = Provider<MessagingRepository>((ref) {
  return MessagingRepository(ref.watch(dioProvider));
});

class MessagingRepository {
  MessagingRepository(this._dio);

  final Dio _dio;

  /// Same persistence+push code path as the STOMP `/app/messages.send`
  /// destination — use this for a simple "send and forget" action; use the
  /// socket for a screen that's already live-connected to a chat.
  Future<Message> sendMessage({
    required String receiverProfileId,
    String? content,
    String? attachmentFileRef,
    String? attachmentFileName,
  }) {
    return guardApi(() async {
      final response = await _dio.post(
        '/messages',
        data: {
          'receiverProfileId': receiverProfileId,
          // Omitted rather than sent empty: the server accepts text, an
          // attachment, or both, and rejects neither.
          if (content != null && content.isNotEmpty) 'content': content,
          'attachmentFileRef': ?attachmentFileRef,
          'attachmentFileName': ?attachmentFileName,
        },
      );
      return Message.fromJson(response.data as Map<String, dynamic>);
    });
  }

  /// Stores the bytes and returns the ref to hand back on [sendMessage].
  ///
  /// Two steps on purpose: the send payload stays small JSON, so the realtime
  /// STOMP path never has to carry a file and text messaging is untouched.
  Future<MessageAttachment> uploadAttachment({
    required List<int> bytes,
    required String filename,
  }) {
    return guardApi(() async {
      final form = FormData.fromMap({
        'file': MultipartFile.fromBytes(bytes, filename: filename),
      });
      final response = await _dio.post('/messages/attachments', data: form);
      return MessageAttachment.fromJson(response.data as Map<String, dynamic>);
    });
  }

  /// Bytes are fetched with the same Bearer header as any other request — see
  /// `authHeadersProvider`, the same mechanism profile photos use.
  String attachmentUrl(String fileRef) =>
      '${_dio.options.baseUrl}/messages/attachments/$fileRef';

  Future<PagedResult<Conversation>> getConversations({int? page, int? size}) {
    return guardApi(() async {
      final response = await _dio.get(
        '/conversations',
        queryParameters: {'page': page ?? 0, 'size': size ?? 20},
      );
      return PagedResult.fromJson(
        response.data as Map<String, dynamic>,
        Conversation.fromJson,
      );
    });
  }

  Future<PagedResult<Message>> getMessages(
    String conversationId, {
    required int page,
    required int size,
  }) {
    return guardApi(() async {
      final response = await _dio.get(
        '/conversations/$conversationId/messages',
        queryParameters: {'page': page, 'size': size},
      );
      return PagedResult.fromJson(
        response.data as Map<String, dynamic>,
        Message.fromJson,
      );
    });
  }

  Future<void> markRead(String conversationId) {
    return guardApi(() => _dio.post('/conversations/$conversationId/read'));
  }

  /// Sender-only — "delete for everyone." Server blanks the content and sets
  /// `deleted: true`; the other party is pushed `/user/queue/messages.deleted`.
  Future<Message> deleteMessage(String messageId) {
    return guardApi(() async {
      final response = await _dio.delete('/messages/$messageId');
      return Message.fromJson(response.data as Map<String, dynamic>);
    });
  }

  /// Sets the signed-in member's emoji on a message, replacing an earlier one.
  Future<Message> setReaction(String messageId, String emoji) {
    return guardApi(() async {
      final response = await _dio.put(
        '/messages/$messageId/reaction',
        data: {'emoji': emoji},
      );
      return Message.fromJson(response.data as Map<String, dynamic>);
    });
  }

  /// Removes the signed-in member's reaction from a message.
  Future<Message> removeReaction(String messageId) {
    return guardApi(() async {
      final response = await _dio.delete('/messages/$messageId/reaction');
      return Message.fromJson(response.data as Map<String, dynamic>);
    });
  }
}
