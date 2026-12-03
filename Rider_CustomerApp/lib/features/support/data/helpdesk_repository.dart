import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/network/dio_client.dart';
import '../domain/support_models.dart';
import '../support_constants.dart';

final helpdeskRepositoryProvider = Provider<HelpdeskRepository>((ref) {
  return HelpdeskRepository(ref.watch(adminApiDioProvider));
});

final supportContactsRepositoryProvider = Provider<SupportContactsRepository>((ref) {
  return SupportContactsRepository(ref.watch(configServiceDioProvider));
});

/// The payload of a response wrapper: Rider_AdminAPI's ResponseObject puts it
/// in `data`, Config's envelope in `responseObject`, the ride-style one in
/// `object`; a bare body is returned as it is.
Object? unwrapResponse(Object? body) {
  if (body is! Map) return body;
  for (final key in const ['data', 'responseObject', 'object']) {
    if (body.containsKey(key)) return body[key];
  }
  return body;
}

Map<String, dynamic> _asObject(Object? value) =>
    value is Map ? Map<String, dynamic>.from(value) : <String, dynamic>{};

/// The signed-in customer's own help-desk tickets on Rider_AdminAPI
/// (`/api/v1/helpdesk/tickets`, 7.5). The requester, its type and the
/// organization come from the token: no user id is ever sent. Failures are
/// left as [DioException]s (see ApiError for the code, e.g. TICKET_CLOSED).
class HelpdeskRepository {
  HelpdeskRepository(this._dio);

  final Dio _dio;

  /// POST /helpdesk/tickets -> 201 ticket.
  Future<SupportTicket> createTicket({
    required String subject,
    required String category,
    required String message,
    String? rideId,
  }) async {
    final response = await _dio.post(HelpdeskEndpoints.tickets(), data: {
      'subject': subject.trim(),
      'category': category,
      'message': message.trim(),
      if (rideId != null && rideId.trim().isNotEmpty) 'rideId': rideId.trim(),
    });
    return SupportTicket.fromJson(_asObject(unwrapResponse(response.data)));
  }

  /// GET /helpdesk/tickets?page=&size= -> one page, newest first.
  Future<TicketPage> listTickets({int page = 0, int size = SupportCodes.pageSize}) async {
    final response = await _dio.get(HelpdeskEndpoints.tickets(), queryParameters: {'page': page, 'size': size});
    return TicketPage.fromJson(_asObject(unwrapResponse(response.data)), requestedPage: page, requestedSize: size);
  }

  /// GET /helpdesk/tickets/{id} (404 when it is not the caller's).
  Future<SupportTicket> getTicket(String ticketId) async {
    final response = await _dio.get(HelpdeskEndpoints.ticket(ticketId));
    return SupportTicket.fromJson(_asObject(unwrapResponse(response.data)));
  }

  /// GET /helpdesk/tickets/{id}/messages, oldest first.
  Future<List<TicketMessage>> listMessages(String ticketId) async {
    final response = await _dio.get(HelpdeskEndpoints.messages(ticketId));
    final list = unwrapResponse(response.data);
    final messages = (list is List ? list : const [])
        .whereType<Map>()
        .map((e) => TicketMessage.fromJson(Map<String, dynamic>.from(e)))
        .toList();
    messages.sort((a, b) {
      final x = a.createdAt;
      final y = b.createdAt;
      if (x == null || y == null) return 0;
      return x.compareTo(y);
    });
    return messages;
  }

  /// POST /helpdesk/tickets/{id}/messages {body} -> 201 message; a closed
  /// ticket answers 409 TICKET_CLOSED.
  Future<TicketMessage> sendMessage(String ticketId, String body) async {
    final response = await _dio.post(HelpdeskEndpoints.messages(ticketId), data: {'body': body.trim()});
    return TicketMessage.fromJson(_asObject(unwrapResponse(response.data)));
  }
}

/// The organization's helpline from Rider_ConfigService public content (7.6).
class SupportContactsRepository {
  SupportContactsRepository(this._dio);

  final Dio _dio;

  Future<SupportContacts> fetch() async {
    final response = await _dio.get(ConfigServiceEndpoints.supportContacts());
    return SupportContacts.fromJson(_asObject(unwrapResponse(response.data)));
  }
}
