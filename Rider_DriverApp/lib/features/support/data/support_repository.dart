import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/network/dio_client.dart';
import '../domain/support_models.dart';

final supportRepositoryProvider = Provider<SupportRepository>((ref) {
  return SupportRepository(
    configDio: ref.watch(configServiceDioProvider),
    helpdeskDio: ref.watch(adminApiDioProvider),
  );
});

/// Support contacts (Rider_ConfigService) and the driver's own help desk
/// tickets (Rider_AdminAPI `/api/v1/helpdesk/tickets`). The driver is taken
/// from the bearer token; no driver id is sent.
class SupportRepository {
  SupportRepository({required Dio configDio, required Dio helpdeskDio})
      : _configDio = configDio,
        _helpdeskDio = helpdeskDio;

  final Dio _configDio;
  final Dio _helpdeskDio;

  /// Envelope fields that wrap the payload: Config uses `responseObject`,
  /// AdminAPI `data`, the ride service `object`. A bare body is accepted too.
  static const List<String> _payloadFields = ['responseObject', 'data', 'object'];

  static dynamic _payload(dynamic body) {
    if (body is Map) {
      for (final field in _payloadFields) {
        if (body.containsKey(field)) return body[field];
      }
    }
    return body;
  }

  static Map<String, dynamic> _map(dynamic body) {
    final payload = _payload(body);
    return payload is Map ? Map<String, dynamic>.from(payload) : <String, dynamic>{};
  }

  Future<T> _call<T>(Future<T> Function() request) async {
    try {
      return await request();
    } on DioException catch (e) {
      throw HelpdeskException.fromDio(e);
    }
  }

  /// The helpline; every contact may be null (its button is then hidden).
  Future<SupportContacts> fetchContacts() => _call(() async {
        final response = await _configDio.get<dynamic>(ConfigServiceEndpoints.supportContacts());
        return SupportContacts.fromJson(_map(response.data));
      });

  Future<SupportTicket> createTicket({
    required String subject,
    required String category,
    required String message,
    String? rideId,
  }) =>
      _call(() async {
        final response = await _helpdeskDio.post<dynamic>(HelpdeskEndpoints.tickets(), data: {
          'subject': subject,
          'category': category,
          'message': message,
          if (rideId != null && rideId.isNotEmpty) 'rideId': rideId,
        });
        return SupportTicket.fromJson(_map(response.data));
      });

  /// One page of the driver's tickets, newest first.
  Future<TicketPage> fetchTickets({int page = 0, int size = HelpdeskLimits.pageSize}) => _call(() async {
        final response = await _helpdeskDio.get<dynamic>(
          HelpdeskEndpoints.tickets(),
          queryParameters: {'page': page, 'size': size},
        );
        return TicketPage.fromJson(_map(response.data));
      });

  Future<SupportTicket> fetchTicket(String ticketId) => _call(() async {
        final response = await _helpdeskDio.get<dynamic>(HelpdeskEndpoints.ticket(ticketId));
        return SupportTicket.fromJson(_map(response.data));
      });

  /// The thread, oldest first (internal staff notes are never returned).
  Future<List<TicketMessage>> fetchMessages(String ticketId) => _call(() async {
        final response = await _helpdeskDio.get<dynamic>(HelpdeskEndpoints.messages(ticketId));
        final payload = _payload(response.data);
        final list = payload is List ? payload : const [];
        final messages = list
            .whereType<Map>()
            .map((e) => TicketMessage.fromJson(Map<String, dynamic>.from(e)))
            .toList();
        messages.sort((a, b) {
          final at = a.createdAt, bt = b.createdAt;
          if (at == null || bt == null) return 0;
          return at.compareTo(bt);
        });
        return messages;
      });

  /// Posts a reply; a closed ticket throws a [HelpdeskException] with
  /// [HelpdeskException.isTicketClosed].
  Future<TicketMessage> sendMessage(String ticketId, String body) => _call(() async {
        final response = await _helpdeskDio.post<dynamic>(HelpdeskEndpoints.messages(ticketId), data: {'body': body});
        return TicketMessage.fromJson(_map(response.data));
      });
}
