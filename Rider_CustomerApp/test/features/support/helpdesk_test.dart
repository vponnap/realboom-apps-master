import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:rider_customerapp/core/analytics/screen_keys.dart';
import 'package:rider_customerapp/core/network/dio_client.dart';
import 'package:rider_customerapp/core/platform/external_actions.dart';
import 'package:rider_customerapp/core/theme/app_theme.dart';
import 'package:rider_customerapp/features/profile/presentation/screens/contact_support_screen.dart';
import 'package:rider_customerapp/features/profile/presentation/screens/support_center_screen.dart';
import 'package:rider_customerapp/features/support/data/helpdesk_repository.dart';
import 'package:rider_customerapp/features/support/domain/support_models.dart';
import 'package:rider_customerapp/features/support/presentation/screens/my_tickets_screen.dart';
import 'package:rider_customerapp/features/support/presentation/support_contact_helpers.dart';
import 'package:rider_customerapp/features/support/presentation/screens/ticket_thread_screen.dart';
import 'package:rider_customerapp/features/support/providers/support_providers.dart';
import 'package:rider_customerapp/features/support/support_constants.dart';

import '../wallet_credits/fake_http_adapter.dart';

/// AdminAPI ResponseObject wrapper: {status, data, message, errorCode}.
Map<String, Object?> _ok(Object? data) => {'status': true, 'data': data};

Map<String, Object?> _ticketJson(String id, {String status = 'OPEN', String subject = 'Fare too high'}) => {
      'id': id,
      'subject': subject,
      'category': 'PAYMENT',
      'status': status,
      'rideId': 'r1',
      'createdAt': '2026-11-04T09:00:00Z',
      'updatedAt': '2026-11-04T09:30:00Z',
      'lastMessageAt': '2026-11-04T09:30:00Z',
      'unreadForRequester': true,
    };

/// Help desk + config fake.
class _Backend {
  Map<String, Object?> contacts = {'supportPhone': '+91 90000 00001', 'supportEmail': 'help@example.org', 'supportWhatsapp': null};
  int totalTickets = 1;
  String ticketStatus = 'OPEN';
  /// When set, the support-contacts read answers this instead (e.g. a failure).
  FakeReply? contactsReply;
  FakeReply? createReply;
  FakeReply? sendReply;
  final List<Map<String, Object?>> messages = [
    {'id': 'm1', 'sender': 'REQUESTER', 'body': 'I was overcharged', 'createdAt': '2026-11-04T09:00:00Z'},
    {'id': 'm2', 'sender': 'SUPPORT', 'senderName': 'Asha', 'body': 'Looking into it', 'createdAt': '2026-11-04T09:30:00Z'},
  ];

  late final FakeHttpAdapter adapter = FakeHttpAdapter((o) {
    final path = o.path;
    if (path.endsWith('/config/public/support-contacts')) {
      if (contactsReply != null) return contactsReply!;
      return FakeReply(200, {'success': true, 'message': 'ok', 'responseObject': contacts});
    }
    if (path.endsWith('/helpdesk/tickets') && o.method == 'POST') {
      return createReply ?? FakeReply(201, _ok({..._ticketJson('t-new', subject: (o.data as Map)['subject'] as String)}));
    }
    if (path.endsWith('/helpdesk/tickets') && o.method == 'GET') {
      final page = o.queryParameters['page'] as int;
      final size = o.queryParameters['size'] as int;
      final items = [
        for (var i = page * size; i < totalTickets && i < (page + 1) * size; i++) _ticketJson('t$i'),
      ];
      return FakeReply(200, _ok({'items': items, 'page': page, 'size': size, 'total': totalTickets}));
    }
    if (path.endsWith('/messages') && o.method == 'GET') return FakeReply(200, _ok(messages));
    if (path.endsWith('/messages') && o.method == 'POST') {
      return sendReply ??
          FakeReply(201, _ok({'id': 'm3', 'sender': 'REQUESTER', 'body': (o.data as Map)['body'], 'createdAt': '2026-11-04T10:00:00Z'}));
    }
    if (path.contains('/helpdesk/tickets/')) return FakeReply(200, _ok(_ticketJson('t0', status: ticketStatus)));
    return const FakeReply(404, {'status': false});
  });

  Dio dio() => fakeDio(adapter);

  List<RequestOptions> calls(String method, String pathEnd) =>
      adapter.requests.where((r) => r.method == method && r.path.endsWith(pathEnd)).toList();
}

class _FakeOpener extends UrlOpener {
  _FakeOpener({this.result = true});

  final bool result;
  final List<Uri> opened = [];

  @override
  Future<bool> open(Uri uri) async {
    opened.add(uri);
    return result;
  }
}

List<Override> _overrides(_Backend backend, {UrlOpener? opener}) => [
      adminApiDioProvider.overrideWithValue(backend.dio()),
      configServiceDioProvider.overrideWithValue(backend.dio()),
      if (opener != null) urlOpenerProvider.overrideWithValue(opener),
    ];

ThemeData _theme() => ThemeData(extensions: [AppTheme.paletteFor(AppThemeStyle.railConnect, Brightness.light)]);

/// A router with the screen under test at '/' and a stub thread route, so
/// context.push works.
Widget _routed(List<Override> overrides, Widget screen) => ProviderScope(
      overrides: overrides,
      child: MaterialApp.router(
        theme: _theme(),
        routerConfig: GoRouter(routes: [
          GoRoute(path: '/', builder: (_, __) => screen),
          GoRoute(path: SupportRoutes.myTickets, builder: (_, __) => const Scaffold(body: Text('my-tickets-route'))),
          GoRoute(
            path: SupportRoutes.ticketThreadTemplate,
            builder: (_, s) => Scaffold(body: Text('thread ${s.pathParameters[SupportRoutes.ticketIdParam]}')),
          ),
        ]),
      ),
    );

/// A tall phone-sized view, so whole screens are built without scrolling.
void _tallView(WidgetTester tester) {
  tester.view.physicalSize = const Size(1080, 3200);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(tester.view.reset);
}

Future<void> _fillTicketForm(WidgetTester tester, {String subject = 'Fare too high', String message = 'Charged twice'}) async {
  await tester.enterText(find.byKey(const ValueKey('ticket-subject')), subject);
  await tester.enterText(find.byKey(const ValueKey('ticket-message')), message);
}

void main() {
  test('the new screens have named routes with audit screen keys', () {
    expect(screenKeyByRoute[SupportRoutes.myTickets], ScreenKeys.myTickets);
    expect(screenKeyByRoute[SupportRoutes.ticketThreadTemplate], ScreenKeys.ticketThread);
    expect(SupportRoutes.ticketThread('t 1'), '/support/tickets/t%201');
  });

  group('HelpdeskRepository', () {
    test('creates a ticket without any user id and unwraps the ResponseObject', () async {
      final backend = _Backend();
      final ticket = await HelpdeskRepository(backend.dio())
          .createTicket(subject: ' Fare too high ', category: 'PAYMENT', message: ' Charged twice ', rideId: ' r1 ');
      final call = backend.calls('POST', '/v1/helpdesk/tickets').single;
      expect(call.data, {'subject': 'Fare too high', 'category': 'PAYMENT', 'message': 'Charged twice', 'rideId': 'r1'});
      expect((call.data as Map).containsKey('customerId'), isFalse, reason: 'the requester comes from the token');
      expect(ticket.id, 't-new');
      expect(ticket.status, 'OPEN');
    });

    test('lists a page and knows whether there is more', () async {
      final backend = _Backend()..totalTickets = 25;
      final page = await HelpdeskRepository(backend.dio()).listTickets(page: 0, size: 20);
      expect(page.items, hasLength(20));
      expect(page.hasMore, isTrue);
      expect(page.items.first.unreadForRequester, isTrue);
      expect(backend.adapter.requests.single.queryParameters, {'page': 0, 'size': 20});
      final last = await HelpdeskRepository(backend.dio()).listTickets(page: 1, size: 20);
      expect(last.items, hasLength(5));
      expect(last.hasMore, isFalse);
    });

    test('reads the thread oldest first and sends a message', () async {
      final backend = _Backend();
      final repo = HelpdeskRepository(backend.dio());
      final messages = await repo.listMessages('t0');
      expect(messages.map((m) => m.id), ['m1', 'm2']);
      expect(messages.first.fromRequester, isTrue);
      expect(messages.last.senderName, 'Asha');
      final sent = await repo.sendMessage('t0', ' Thanks ');
      expect(backend.calls('POST', '/v1/helpdesk/tickets/t0/messages').single.data, {'body': 'Thanks'});
      expect(sent.body, 'Thanks');
    });

    test('reads the support contacts from the Config envelope; nulls stay null', () async {
      final contacts = await SupportContactsRepository(_Backend().dio()).fetch();
      expect(contacts.phone, '+91 90000 00001');
      expect(contacts.email, 'help@example.org');
      expect(contacts.whatsapp, isNull);
    });
  });

  group('supportContactActions', () {
    test('only configured contacts get a button, with the right URIs', () {
      final actions = supportContactActions(
        const SupportContacts(phone: '+91 90000 00001', email: 'help@example.org', whatsapp: '+91-90000-00002'),
      );
      expect(actions.map((a) => a.kind), [SupportContactKind.phone, SupportContactKind.email, SupportContactKind.whatsapp]);
      expect(actions[0].uri.toString(), 'tel:+919000000001');
      expect(actions[1].uri.toString(), 'mailto:help@example.org');
      expect(actions[2].uri.toString(), 'https://wa.me/919000000002');
      expect(supportContactActions(SupportContacts.none), isEmpty);
      expect(supportContactActions(const SupportContacts(email: 'a@b.c')).single.kind, SupportContactKind.email);
    });
  });

  group('controllers', () {
    test('ticket list pages and prepends a new ticket', () async {
      final backend = _Backend()..totalTickets = 25;
      final controller = TicketListController(HelpdeskRepository(backend.dio()));
      await controller.refresh();
      expect(controller.state.items, hasLength(20));
      expect(controller.state.hasMore, isTrue);
      await controller.loadMore();
      expect(controller.state.items, hasLength(25));
      expect(controller.state.hasMore, isFalse);
      controller.prepend(SupportTicket.fromJson(_ticketJson('t-new')));
      expect(controller.state.items.first.id, 't-new');
    });

    test('a failed list load is flagged', () async {
      final controller = TicketListController(HelpdeskRepository(fakeDio(FakeHttpAdapter((_) => const FakeReply(500, {})))));
      await controller.refresh();
      expect(controller.state.error, isTrue);
      expect(controller.state.loading, isFalse);
    });

    test('thread: send appends the message; TICKET_CLOSED closes the thread', () async {
      final backend = _Backend();
      final controller = TicketThreadController(HelpdeskRepository(backend.dio()), 't0');
      await controller.refresh();
      expect(controller.state.messages, hasLength(2));
      expect(controller.state.closed, isFalse);

      expect(await controller.send('Any update?'), TicketSendResult.sent);
      expect(controller.state.messages.last.body, 'Any update?');
      expect(await controller.send('   '), TicketSendResult.invalid);
      expect(await controller.send('x' * (SupportCodes.maxMessageLength + 1)), TicketSendResult.invalid);

      backend.sendReply = FakeReply(409, failEnvelope(SupportCodes.ticketClosed));
      expect(await controller.send('Hello?'), TicketSendResult.closed);
      expect(controller.state.closed, isTrue);
      expect(controller.state.ticket?.isClosed, isTrue);
      expect(await controller.send('Again'), TicketSendResult.closed, reason: 'nothing is sent to a closed ticket');
      expect(backend.calls('POST', '/messages'), hasLength(2));
    });

    test('thread: a CLOSED ticket is closed from its status', () async {
      final backend = _Backend()..ticketStatus = 'CLOSED';
      final controller = TicketThreadController(HelpdeskRepository(backend.dio()), 't0');
      await controller.refresh();
      expect(controller.state.closed, isTrue);
    });

    test('thread: other send failures are reported as failed', () async {
      final backend = _Backend()..sendReply = const FakeReply(500, {'status': false});
      final controller = TicketThreadController(HelpdeskRepository(backend.dio()), 't0');
      await controller.refresh();
      expect(await controller.send('Hi'), TicketSendResult.failed);
      expect(controller.state.closed, isFalse);
    });

    test('contacts provider keeps a failed read as an error (not "nothing configured")', () async {
      final container = ProviderContainer(overrides: [
        configServiceDioProvider.overrideWithValue(fakeDio(FakeHttpAdapter((_) => const FakeReply(500, {})))),
      ]);
      addTearDown(container.dispose);
      await expectLater(container.read(supportContactsProvider.future), throwsA(anything));
      expect(supportContactsStateOf(container.read(supportContactsProvider)), SupportContactsState.unavailable);
    });
  });

  group('Support tab', () {
    testWidgets('Raise Ticket creates a real help-desk ticket', (tester) async {
      _tallView(tester);
      final backend = _Backend();
      await tester.pumpWidget(_routed(_overrides(backend), const SupportCenterScreen()));
      await tester.pumpAndSettle();

      await tester.tap(find.text(SupportStrings.raiseTicket));
      await tester.pumpAndSettle();
      await _fillTicketForm(tester);
      await tester.tap(find.byKey(const ValueKey('ticket-submit')));
      await tester.pumpAndSettle();

      final call = backend.calls('POST', '/v1/helpdesk/tickets').single;
      expect((call.data as Map)['subject'], 'Fare too high');
      expect((call.data as Map)['category'], TicketCategories.ride);
      expect(find.text(SupportStrings.raiseTicketTitle), findsNothing, reason: 'the sheet closes once created');
      expect(find.text(SupportStrings.created), findsOneWidget);

      await tester.tap(find.text(SupportStrings.view));
      await tester.pumpAndSettle();
      expect(find.text('thread t-new'), findsOneWidget);
    });

    testWidgets('an empty form is not sent; a failed create stays open with an error', (tester) async {
      _tallView(tester);
      final backend = _Backend()..createReply = const FakeReply(500, {'status': false});
      await tester.pumpWidget(_routed(_overrides(backend), const SupportCenterScreen()));
      await tester.pumpAndSettle();
      await tester.tap(find.text(SupportStrings.raiseTicket));
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const ValueKey('ticket-submit')));
      await tester.pumpAndSettle();
      expect(find.text(SupportStrings.subjectRequired), findsOneWidget);
      expect(backend.calls('POST', '/v1/helpdesk/tickets'), isEmpty);

      await _fillTicketForm(tester);
      await tester.tap(find.byKey(const ValueKey('ticket-submit')));
      await tester.pumpAndSettle();
      expect(find.text(SupportStrings.createFailed), findsOneWidget);
      expect(find.text(SupportStrings.raiseTicketTitle), findsOneWidget);
    });

    testWidgets('Track Ticket opens My tickets', (tester) async {
      _tallView(tester);
      await tester.pumpWidget(_routed(_overrides(_Backend()), const SupportCenterScreen()));
      await tester.pumpAndSettle();
      await tester.tap(find.text(SupportStrings.trackTicket));
      await tester.pumpAndSettle();
      expect(find.text('my-tickets-route'), findsOneWidget);
    });

    testWidgets('contacts come from config; a null one has no button and nothing is hardcoded', (tester) async {
      _tallView(tester);
      await tester.pumpWidget(_routed(_overrides(_Backend()), const SupportCenterScreen()));
      await tester.pumpAndSettle();
      expect(find.text(SupportStrings.callSupport), findsOneWidget);
      expect(find.text('+91 90000 00001'), findsOneWidget);
      expect(find.text(SupportStrings.emailUs), findsOneWidget);
      expect(find.text(SupportStrings.whatsapp), findsNothing);
      expect(find.textContaining('9133038993'), findsNothing);
      expect(find.textContaining('bestride'), findsNothing);
    });

    testWidgets('no contacts configured: says so and points to tickets (no contact buttons)', (tester) async {
      _tallView(tester);
      final backend = _Backend()..contacts = {'supportPhone': null, 'supportEmail': null, 'supportWhatsapp': null};
      await tester.pumpWidget(_routed(_overrides(backend), const SupportCenterScreen()));
      await tester.pumpAndSettle();
      expect(find.text('CONTACT US'), findsNothing);
      expect(find.text(SupportStrings.callSupport), findsNothing);
      expect(find.text(SupportContactStrings.notConfigured), findsOneWidget);
      expect(find.text(SupportContactStrings.unavailable), findsNothing);
    });

    testWidgets('contacts that fail to load say unavailable; Retry reads them again', (tester) async {
      _tallView(tester);
      final backend = _Backend()..contactsReply = const FakeReply(500, {'success': false});
      await tester.pumpWidget(_routed(_overrides(backend), const SupportCenterScreen()));
      await tester.pumpAndSettle();
      expect(find.text(SupportContactStrings.unavailable), findsOneWidget);
      expect(find.text(SupportContactStrings.notConfigured), findsNothing);
      backend.contactsReply = null;
      await tester.tap(find.text(SupportContactStrings.retry));
      await tester.pumpAndSettle();
      expect(find.text(SupportContactStrings.unavailable), findsNothing);
      expect(find.text(SupportStrings.callSupport), findsOneWidget);
    });

    testWidgets('a contact that cannot be opened shows a snackbar', (tester) async {
      _tallView(tester);
      final opener = _FakeOpener(result: false);
      await tester.pumpWidget(_routed(_overrides(_Backend(), opener: opener), const SupportCenterScreen()));
      await tester.pumpAndSettle();
      await tester.tap(find.text(SupportStrings.callSupport));
      await tester.pumpAndSettle();
      expect(opener.opened.single.toString(), 'tel:+919000000001');
      expect(find.text(SupportStrings.launchFailed), findsOneWidget);
    });
  });

  group('Profile Contact us', () {
    testWidgets('the form creates a help-desk ticket with the ride id', (tester) async {
      _tallView(tester);
      final backend = _Backend();
      final opener = _FakeOpener();
      await tester.pumpWidget(_routed(_overrides(backend, opener: opener), const ContactSupportScreen()));
      await tester.pumpAndSettle();
      expect(find.textContaining('9133038993'), findsNothing);

      await _fillTicketForm(tester, subject: 'Lost item');
      await tester.enterText(find.byKey(const ValueKey('ticket-ride-id')), 'r42');
      await tester.tap(find.byKey(const ValueKey('ticket-submit')));
      await tester.pumpAndSettle();

      final call = backend.calls('POST', '/v1/helpdesk/tickets').single;
      expect(call.data, containsPair('rideId', 'r42'));
      expect(call.data, containsPair('subject', 'Lost item'));
      expect(find.text(SupportStrings.created), findsOneWidget);
      expect(backend.adapter.requests.where((r) => r.path.contains('/customer/support/')), isEmpty);
    });
  });

  group('My tickets', () {
    testWidgets('lists the tickets with their labels and pages on demand', (tester) async {
      _tallView(tester);
      final backend = _Backend()..totalTickets = SupportCodes.pageSize + 1;
      await tester.pumpWidget(_routed(_overrides(backend), const MyTicketsScreen()));
      await tester.pumpAndSettle();
      expect(find.byType(TicketTile), findsWidgets);
      expect(find.textContaining('Payment'), findsWidgets);
      expect(find.text(SupportStrings.unread), findsWidgets);

      await tester.tap(find.text(SupportStrings.loadMore));
      await tester.pumpAndSettle();
      expect(backend.calls('GET', '/v1/helpdesk/tickets').map((r) => r.queryParameters['page']), [0, 1]);
    });

    testWidgets('empty list says so', (tester) async {
      _tallView(tester);
      final backend = _Backend()..totalTickets = 0;
      await tester.pumpWidget(_routed(_overrides(backend), const MyTicketsScreen()));
      await tester.pumpAndSettle();
      expect(find.text(SupportStrings.noTickets), findsOneWidget);
    });

    testWidgets('a ticket opens its thread', (tester) async {
      _tallView(tester);
      await tester.pumpWidget(_routed(_overrides(_Backend()), const MyTicketsScreen()));
      await tester.pumpAndSettle();
      await tester.tap(find.byType(TicketTile).first);
      await tester.pumpAndSettle();
      expect(find.text('thread t0'), findsOneWidget);
    });

    testWidgets('New ticket creates one from My tickets too', (tester) async {
      _tallView(tester);
      final backend = _Backend();
      await tester.pumpWidget(_routed(_overrides(backend), const MyTicketsScreen()));
      await tester.pumpAndSettle();
      await tester.tap(find.text(SupportStrings.newTicket));
      await tester.pumpAndSettle();
      await _fillTicketForm(tester);
      await tester.tap(find.byKey(const ValueKey('ticket-submit')));
      await tester.pumpAndSettle();
      expect(backend.calls('POST', '/v1/helpdesk/tickets'), hasLength(1));
      expect(find.text('thread t-new'), findsOneWidget);
    });
  });

  group('Ticket thread', () {
    Future<void> pumpThread(WidgetTester tester, _Backend backend) async {
      await tester.pumpWidget(ProviderScope(
        overrides: _overrides(backend),
        child: MaterialApp(theme: _theme(), home: const TicketThreadScreen(ticketId: 't0')),
      ));
      await tester.pumpAndSettle();
    }

    Future<void> unmount(WidgetTester tester) async {
      await tester.pumpWidget(const SizedBox());
      await tester.pump();
    }

    testWidgets('shows the messages and sends a reply', (tester) async {
      _tallView(tester);
      final backend = _Backend();
      await pumpThread(tester, backend);
      expect(find.text('I was overcharged'), findsOneWidget);
      expect(find.textContaining('Asha'), findsOneWidget);

      await tester.enterText(find.byKey(const ValueKey('ticket-reply')), 'Any update?');
      await tester.tap(find.byKey(const ValueKey('ticket-send')));
      await tester.pumpAndSettle();
      expect(find.text('Any update?'), findsOneWidget);
      expect(backend.calls('POST', '/messages').single.data, {'body': 'Any update?'});
      await unmount(tester);
    });

    testWidgets('re-reads the thread every 10 seconds while open', (tester) async {
      _tallView(tester);
      final backend = _Backend();
      await pumpThread(tester, backend);
      final before = backend.calls('GET', '/messages').length;
      backend.messages.add({'id': 'm9', 'sender': 'SUPPORT', 'body': 'Refund issued', 'createdAt': '2026-11-04T11:00:00Z'});
      await tester.pump(SupportCodes.threadPollInterval);
      await tester.pumpAndSettle();
      expect(backend.calls('GET', '/messages').length, before + 1);
      expect(find.text('Refund issued'), findsOneWidget);
      await unmount(tester);
    });

    testWidgets('TICKET_CLOSED hides the send box and says the ticket is closed', (tester) async {
      _tallView(tester);
      final backend = _Backend()..sendReply = FakeReply(409, failEnvelope(SupportCodes.ticketClosed));
      await pumpThread(tester, backend);
      await tester.enterText(find.byKey(const ValueKey('ticket-reply')), 'Hello?');
      await tester.tap(find.byKey(const ValueKey('ticket-send')));
      await tester.pumpAndSettle();
      expect(find.byKey(const ValueKey('ticket-reply')), findsNothing);
      expect(find.text(SupportStrings.closedNotice), findsWidgets);
      await unmount(tester);
    });

    testWidgets('a closed ticket opens without a send box', (tester) async {
      _tallView(tester);
      final backend = _Backend()..ticketStatus = 'CLOSED';
      await pumpThread(tester, backend);
      expect(find.byKey(const ValueKey('ticket-send')), findsNothing);
      expect(find.text(SupportStrings.closedNotice), findsOneWidget);
      await unmount(tester);
    });
  });
}
