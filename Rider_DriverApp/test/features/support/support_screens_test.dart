import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:rider_driverapp/core/launch/external_launcher.dart';
import 'package:rider_driverapp/core/theme/app_theme.dart';
import 'package:rider_driverapp/features/more/presentation/screens/support_screen.dart';
import 'package:rider_driverapp/features/support/data/support_repository.dart';
import 'package:rider_driverapp/features/support/data/ticket_ride_options.dart';
import 'package:rider_driverapp/features/support/domain/support_models.dart';
import 'package:rider_driverapp/features/support/presentation/screens/my_tickets_screen.dart';
import 'package:rider_driverapp/features/support/presentation/screens/raise_ticket_screen.dart';
import 'package:rider_driverapp/features/support/presentation/screens/ticket_thread_screen.dart';
import 'package:rider_driverapp/features/support/presentation/support_strings.dart';

SupportTicket _ticket(String id, {String status = TicketStatuses.open}) =>
    SupportTicket(id: id, subject: 'Subject $id', category: TicketCategories.payment, status: status);

class _FakeSupportRepo extends Fake implements SupportRepository {
  SupportContacts contacts = const SupportContacts();
  bool contactsFail = false;
  final Map<int, TicketPage> pages = {};
  final List<int> pagesAsked = [];
  final List<Map<String, String?>> created = [];
  SupportTicket ticket = _ticket('t1');
  List<TicketMessage> messages = const [];
  int messageReads = 0;
  final List<String> sent = [];
  Object? sendError;

  @override
  Future<SupportContacts> fetchContacts() async {
    if (contactsFail) throw const HelpdeskException(isNetwork: true);
    return contacts;
  }

  @override
  Future<TicketPage> fetchTickets({int page = 0, int size = HelpdeskLimits.pageSize}) async {
    pagesAsked.add(page);
    return pages[page] ?? TicketPage(items: const [], page: page, size: size, total: 0);
  }

  @override
  Future<SupportTicket> createTicket({
    required String subject,
    required String category,
    required String message,
    String? rideId,
  }) async {
    created.add({'subject': subject, 'category': category, 'message': message, 'rideId': rideId});
    return ticket;
  }

  @override
  Future<SupportTicket> fetchTicket(String ticketId) async => ticket;

  @override
  Future<List<TicketMessage>> fetchMessages(String ticketId) async {
    messageReads++;
    return messages;
  }

  @override
  Future<TicketMessage> sendMessage(String ticketId, String body) async {
    if (sendError != null) throw sendError!;
    sent.add(body);
    return TicketMessage(id: 'm${sent.length + 10}', sender: TicketSenders.requester, body: body);
  }
}

Future<void> _pump(
  WidgetTester tester,
  Widget home, {
  required _FakeSupportRepo repo,
  List<Uri>? launched,
  bool launchOk = true,
}) async {
  await tester.binding.setSurfaceSize(const Size(800, 1600));
  addTearDown(() => tester.binding.setSurfaceSize(null));
  await tester.pumpWidget(ProviderScope(
    overrides: [
      supportRepositoryProvider.overrideWithValue(repo),
      externalLauncherProvider.overrideWithValue((uri) async {
        launched?.add(uri);
        return launchOk;
      }),
      ticketRideOptionsProvider.overrideWith((ref) async => const [
            TicketRideOption(rideId: 'r7', label: 'Station → Airport'),
          ]),
    ],
    child: MaterialApp(theme: AppTheme.light(), home: home),
  ));
  await tester.pump();
}

void main() {
  group('support screen', () {
    testWidgets('contacts not set: no call/email/WhatsApp buttons, tickets and FAQ stay', (tester) async {
      await _pump(tester, const SupportScreen(), repo: _FakeSupportRepo());

      expect(find.byKey(const ValueKey('support-call')), findsNothing);
      expect(find.byKey(const ValueKey('support-email')), findsNothing);
      expect(find.byKey(const ValueKey('support-whatsapp')), findsNothing);
      expect(find.text(SupportStrings.contactsNone), findsOneWidget);
      expect(find.text(SupportStrings.raiseTicket), findsOneWidget);
      expect(find.text(SupportStrings.myTickets), findsOneWidget);
      expect(find.text(SupportStrings.faqTitle), findsOneWidget);
      // The old placeholder number is gone.
      expect(find.textContaining('98765'), findsNothing);
    });

    testWidgets('only the contacts that are set get a button', (tester) async {
      final repo = _FakeSupportRepo()..contacts = const SupportContacts(email: 'help@example.org');
      await _pump(tester, const SupportScreen(), repo: repo);

      expect(find.byKey(const ValueKey('support-call')), findsNothing);
      expect(find.byKey(const ValueKey('support-email')), findsOneWidget);
      expect(find.byKey(const ValueKey('support-whatsapp')), findsNothing);
    });

    testWidgets('call / WhatsApp open externally', (tester) async {
      final launched = <Uri>[];
      final repo = _FakeSupportRepo()
        ..contacts = const SupportContacts(phone: '+918012345678', whatsapp: '+91 98450 00000');
      await _pump(tester, const SupportScreen(), repo: repo, launched: launched);

      await tester.tap(find.byKey(const ValueKey('support-call')));
      await tester.pump();
      await tester.tap(find.byKey(const ValueKey('support-whatsapp')));
      await tester.pump();

      expect(launched.map((u) => u.toString()), ['tel:+918012345678', 'https://wa.me/919845000000']);
      expect(find.text(SupportStrings.launchFailed), findsNothing);
    });

    testWidgets('a launch failure shows a snackbar', (tester) async {
      final repo = _FakeSupportRepo()..contacts = const SupportContacts(phone: '+918012345678');
      await _pump(tester, const SupportScreen(), repo: repo, launchOk: false);

      await tester.tap(find.byKey(const ValueKey('support-call')));
      await tester.pump();
      expect(find.text(SupportStrings.launchFailed), findsOneWidget);
    });

    testWidgets('contacts that fail to load offer a retry', (tester) async {
      final repo = _FakeSupportRepo()..contactsFail = true;
      await _pump(tester, const SupportScreen(), repo: repo);
      expect(find.text(SupportStrings.contactsUnavailable), findsOneWidget);

      repo
        ..contactsFail = false
        ..contacts = const SupportContacts(phone: '123');
      await tester.tap(find.text(SupportStrings.retry));
      await tester.pump();
      expect(find.byKey(const ValueKey('support-call')), findsOneWidget);
    });
  });

  group('my tickets', () {
    testWidgets('pages: first page, then load more', (tester) async {
      final repo = _FakeSupportRepo();
      repo.pages[0] = TicketPage(items: [for (var i = 0; i < 2; i++) _ticket('a$i')], page: 0, size: 2, total: 3);
      repo.pages[1] = TicketPage(items: [_ticket('b0')], page: 1, size: 2, total: 3);
      await _pump(tester, const MyTicketsScreen(), repo: repo);

      expect(find.text('Subject a0'), findsOneWidget);
      expect(find.text('Subject b0'), findsNothing);
      expect(find.text(SupportStrings.statusLabel(TicketStatuses.open)), findsNWidgets(2));

      await tester.tap(find.byKey(const ValueKey('tickets-load-more')));
      await tester.pump();

      expect(repo.pagesAsked, [0, 1]);
      expect(find.text('Subject b0'), findsOneWidget);
      expect(find.byKey(const ValueKey('tickets-load-more')), findsNothing);
    });

    testWidgets('no tickets: empty state with a raise button', (tester) async {
      await _pump(tester, const MyTicketsScreen(), repo: _FakeSupportRepo());
      expect(find.text(SupportStrings.ticketsEmpty), findsOneWidget);
    });
  });

  group('raise a ticket', () {
    Future<GoRouter> pumpRouter(WidgetTester tester, _FakeSupportRepo repo) async {
      final router = GoRouter(
        initialLocation: SupportRoutes.newTicket,
        routes: [
          GoRoute(path: SupportRoutes.newTicket, builder: (_, __) => const RaiseTicketScreen(initialRideId: 'r7')),
          GoRoute(
            path: SupportRoutes.ticketTemplate,
            builder: (_, state) => TicketThreadScreen(
              ticketId: state.pathParameters[SupportRoutes.ticketIdParam]!,
              initialTicket: state.extra as SupportTicket?,
            ),
          ),
        ],
      );
      await tester.binding.setSurfaceSize(const Size(800, 1600));
      addTearDown(() => tester.binding.setSurfaceSize(null));
      await tester.pumpWidget(ProviderScope(
        overrides: [
          supportRepositoryProvider.overrideWithValue(repo),
          ticketRideOptionsProvider.overrideWith((ref) async => const [
                TicketRideOption(rideId: 'r7', label: 'Station → Airport'),
              ]),
        ],
        child: MaterialApp.router(theme: AppTheme.light(), routerConfig: router),
      ));
      await tester.pump();
      return router;
    }

    testWidgets('validates, creates, then opens the thread', (tester) async {
      final repo = _FakeSupportRepo()..ticket = _ticket('t9');
      await pumpRouter(tester, repo);

      await tester.tap(find.byKey(const ValueKey('ticket-submit')));
      await tester.pump();
      expect(find.text(SupportStrings.subjectRequired), findsOneWidget);
      expect(find.text(SupportStrings.messageRequired), findsOneWidget);
      expect(repo.created, isEmpty);

      await tester.enterText(find.byKey(const ValueKey('ticket-subject')), 'Cash not recorded');
      await tester.enterText(find.byKey(const ValueKey('ticket-message')), 'Customer paid cash');
      await tester.tap(find.byKey(const ValueKey('ticket-submit')));
      await tester.pumpAndSettle();

      expect(repo.created.single, {
        'subject': 'Cash not recorded',
        'category': TicketCategories.ride,
        'message': 'Customer paid cash',
        'rideId': 'r7',
      });
      expect(find.byType(TicketThreadScreen), findsOneWidget);
      expect(find.text('Subject t9'), findsOneWidget);

      await tester.pumpWidget(const SizedBox()); // stop the thread's poll timer
    });
  });

  group('ticket thread', () {
    testWidgets('shows messages, sends a reply, re-reads every 10 s', (tester) async {
      final repo = _FakeSupportRepo()
        ..messages = const [
          TicketMessage(id: 'm1', sender: TicketSenders.requester, body: 'My payout is late'),
          TicketMessage(id: 'm2', sender: TicketSenders.support, senderName: 'Asha', body: 'Checking now'),
        ];
      await _pump(tester, const TicketThreadScreen(ticketId: 't1'), repo: repo);
      await tester.pump();

      expect(find.text('My payout is late'), findsOneWidget);
      expect(find.text('Checking now'), findsOneWidget);
      expect(find.textContaining('Asha'), findsOneWidget);
      expect(repo.messageReads, 1);

      await tester.enterText(find.byKey(const ValueKey('thread-reply')), 'Thanks');
      await tester.tap(find.byKey(const ValueKey('thread-send')));
      await tester.pump();
      expect(repo.sent, ['Thanks']);
      expect(find.text('Thanks'), findsOneWidget);

      await tester.pump(HelpdeskLimits.threadPollInterval);
      expect(repo.messageReads, 2);

      await tester.pumpWidget(const SizedBox());
      await tester.pump(HelpdeskLimits.threadPollInterval);
      expect(repo.messageReads, 2, reason: 'polling stops when the screen closes');
    });

    testWidgets('TICKET_CLOSED on send closes the reply box with a message', (tester) async {
      final repo = _FakeSupportRepo()
        ..sendError = const HelpdeskException(code: HelpdeskErrorCodes.ticketClosed, statusCode: 409);
      await _pump(tester, const TicketThreadScreen(ticketId: 't1'), repo: repo);
      await tester.pump();

      await tester.enterText(find.byKey(const ValueKey('thread-reply')), 'Hello?');
      await tester.tap(find.byKey(const ValueKey('thread-send')));
      await tester.pump();

      expect(find.byKey(const ValueKey('thread-closed')), findsOneWidget);
      expect(find.byKey(const ValueKey('thread-reply')), findsNothing);
      expect(find.text(SupportStrings.ticketClosed), findsWidgets);

      await tester.pumpWidget(const SizedBox());
    });

    testWidgets('a CLOSED ticket opens without a reply box', (tester) async {
      final repo = _FakeSupportRepo()..ticket = _ticket('t1', status: TicketStatuses.closed);
      await _pump(tester, const TicketThreadScreen(ticketId: 't1'), repo: repo);
      await tester.pump();

      expect(find.byKey(const ValueKey('thread-reply')), findsNothing);
      expect(find.byKey(const ValueKey('thread-closed')), findsOneWidget);
      await tester.pumpWidget(const SizedBox());
    });

    testWidgets('a failed send keeps the box and says so', (tester) async {
      final repo = _FakeSupportRepo()..sendError = const HelpdeskException(statusCode: 500);
      await _pump(tester, const TicketThreadScreen(ticketId: 't1'), repo: repo);
      await tester.pump();
      await tester.enterText(find.byKey(const ValueKey('thread-reply')), 'Hi');
      await tester.tap(find.byKey(const ValueKey('thread-send')));
      await tester.pump();

      expect(find.text(SupportStrings.sendFailed), findsOneWidget);
      expect(find.byKey(const ValueKey('thread-reply')), findsOneWidget);
      await tester.pumpWidget(const SizedBox());
    });
  });
}
