import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/features/support/data/support_repository.dart';
import 'package:rider_driverapp/features/support/domain/support_models.dart';

/// Answers each request with the next queued (status, body); remembers requests.
class _QueueAdapter implements HttpClientAdapter {
  final List<(int, Object?)> answers = [];
  final List<RequestOptions> requests = [];

  @override
  Future<ResponseBody> fetch(RequestOptions options, Stream<Uint8List>? requestStream, Future<void>? cancelFuture) async {
    requests.add(options);
    final (status, body) = answers.removeAt(0);
    return ResponseBody.fromString(jsonEncode(body), status, headers: {
      Headers.contentTypeHeader: [Headers.jsonContentType],
    });
  }

  @override
  void close({bool force = false}) {}
}

const _ticket = {
  'id': 't1',
  'subject': 'Fare wrong',
  'category': 'PAYMENT',
  'status': 'OPEN',
  'rideId': 'r9',
  'createdAt': '2026-11-04T10:00:00Z',
  'unreadForRequester': true,
};

void main() {
  late _QueueAdapter adapter;
  late SupportRepository repo;

  setUp(() {
    adapter = _QueueAdapter();
    final dio = Dio(BaseOptions(baseUrl: 'https://gateway.example/api'))..httpClientAdapter = adapter;
    repo = SupportRepository(configDio: dio, helpdeskDio: dio);
  });

  test('support contacts are read from responseObject; null stays null', () async {
    adapter.answers.add((200, {
      'success': true,
      'message': 'ok',
      'responseObject': {'supportPhone': '+91 80 1234 5678', 'supportEmail': null, 'supportWhatsapp': '+91 98450 00000'},
    }));
    final contacts = await repo.fetchContacts();

    expect(adapter.requests.single.path, '/v1/config/public/support-contacts');
    expect(contacts.phoneUri.toString(), 'tel:+918012345678');
    expect(contacts.email, isNull);
    expect(contacts.emailUri, isNull);
    expect(contacts.whatsappUri.toString(), 'https://wa.me/919845000000');
  });

  test('create ticket posts the form and reads the AdminAPI wrapper', () async {
    adapter.answers.add((201, {'status': true, 'data': _ticket}));
    final ticket = await repo.createTicket(subject: 'Fare wrong', category: 'PAYMENT', message: 'Charged twice', rideId: 'r9');

    final request = adapter.requests.single;
    expect(request.method, 'POST');
    expect(request.path, '/v1/helpdesk/tickets');
    expect(request.data, {'subject': 'Fare wrong', 'category': 'PAYMENT', 'message': 'Charged twice', 'rideId': 'r9'});
    expect(ticket.id, 't1');
    expect(ticket.unreadForRequester, isTrue);
  });

  test('create ticket without a ride leaves rideId out', () async {
    adapter.answers.add((201, {'status': true, 'data': _ticket}));
    await repo.createTicket(subject: 's', category: 'OTHER', message: 'm');
    expect((adapter.requests.single.data as Map).containsKey('rideId'), isFalse);
  });

  test('ticket list asks for a page and reads items and total', () async {
    adapter.answers.add((200, {
      'status': true,
      'data': {'items': [_ticket], 'page': 1, 'size': 20, 'total': 21},
    }));
    final page = await repo.fetchTickets(page: 1);

    expect(adapter.requests.single.queryParameters, {'page': 1, 'size': 20});
    expect(page.items.single.subject, 'Fare wrong');
    expect(page.page, 1);
    expect(page.total, 21);
  });

  test('messages come back oldest first', () async {
    adapter.answers.add((200, {
      'status': true,
      'data': [
        {'id': 'm2', 'sender': 'SUPPORT', 'senderName': 'Asha', 'body': 'Looking', 'createdAt': '2026-11-04T10:05:00Z'},
        {'id': 'm1', 'sender': 'REQUESTER', 'body': 'Help', 'createdAt': '2026-11-04T10:00:00Z'},
      ],
    }));
    final messages = await repo.fetchMessages('t1');

    expect(adapter.requests.single.path, '/v1/helpdesk/tickets/t1/messages');
    expect(messages.map((m) => m.id), ['m1', 'm2']);
    expect(messages.first.fromMe, isTrue);
  });

  test('send message posts the body', () async {
    adapter.answers.add((201, {'status': true, 'data': {'id': 'm3', 'sender': 'REQUESTER', 'body': 'Thanks'}}));
    final sent = await repo.sendMessage('t1', 'Thanks');

    expect(adapter.requests.single.data, {'body': 'Thanks'});
    expect(sent.id, 'm3');
  });

  test('closed ticket: 409 TICKET_CLOSED becomes a typed error', () async {
    adapter.answers.add((409, {'status': false, 'message': 'Ticket is closed', 'errorCode': 'TICKET_CLOSED'}));
    await expectLater(
      repo.sendMessage('t1', 'Hello?'),
      throwsA(isA<HelpdeskException>().having((e) => e.isTicketClosed, 'isTicketClosed', isTrue)),
    );
  });

  test('a not-own ticket is a 404 error', () async {
    adapter.answers.add((404, {'status': false, 'message': 'Not found'}));
    await expectLater(
      repo.fetchTicket('x'),
      throwsA(isA<HelpdeskException>().having((e) => e.statusCode, 'statusCode', 404)),
    );
  });
}
