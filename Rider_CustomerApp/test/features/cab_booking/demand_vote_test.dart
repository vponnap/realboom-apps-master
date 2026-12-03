import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/core/theme/app_theme.dart';
import 'package:rider_customerapp/features/cab_booking/cab_booking_constants.dart';
import 'package:rider_customerapp/features/cab_booking/data/demand_vote_repository.dart';
import 'package:rider_customerapp/features/cab_booking/domain/service_area.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/widgets/service_area_widgets.dart';
import 'package:rider_customerapp/features/cab_booking/providers/demand_vote_provider.dart';

import '../wallet_credits/fake_http_adapter.dart';

const _place = AreaServiceRequest(locationId: 'loc-vjw', applicationCode: 'BESTRIDE_RIDER_APP');

({DemandVoteRepository repository, FakeHttpAdapter adapter}) _repository(int status) {
  final adapter = FakeHttpAdapter((_) => FakeReply(status, {'success': status < 300}));
  final dio = Dio(BaseOptions(baseUrl: 'https://gateway.test/api'))..httpClientAdapter = adapter;
  return (repository: DemandVoteRepository(dio), adapter: adapter);
}

/// The app theme the notice reads its colours from.
Widget _host(Widget child) => MaterialApp(
      theme: ThemeData(
        extensions: [AppTheme.paletteFor(AppThemeStyle.railConnect, Brightness.light)],
      ),
      home: Scaffold(body: child),
    );

void main() {
  group('DemandVoteRepository', () {
    test('posts the place, the application and the customer intent; no person in the body', () async {
      final r = _repository(201);

      await r.repository.askForService(_place);

      final sent = r.adapter.requests.single;
      expect(sent.method, 'POST');
      expect(sent.path, DemandVoteApi.votesPath);
      expect(sent.data, {
        'requestObject': {
          'applicationCode': 'BESTRIDE_RIDER_APP',
          'locationId': 'loc-vjw',
          'intent': 'CUSTOMER',
        },
      });
    });

    test('an already recorded request (200) is fine too', () async {
      await _repository(200).repository.askForService(_place);
    });
  });

  group('DemandVoteNotifier', () {
    test('goes from idle to sent and is not sent twice', () async {
      final r = _repository(201);
      final notifier = DemandVoteNotifier(r.repository);
      expect(notifier.statusOf(_place), DemandVoteStatus.idle);

      await notifier.ask(_place);
      await notifier.ask(_place);

      expect(notifier.statusOf(_place), DemandVoteStatus.sent);
      expect(r.adapter.requests, hasLength(1));
    });

    test('a refusal (not allowed, place or application not offered) is final', () async {
      for (final status in [400, 403, 404]) {
        final r = _repository(status);
        final notifier = DemandVoteNotifier(r.repository);

        await notifier.ask(_place);
        await notifier.ask(_place);

        expect(notifier.statusOf(_place), DemandVoteStatus.unavailable, reason: '$status');
        expect(r.adapter.requests, hasLength(1), reason: 'no retry after $status');
      }
    });

    test('a rate limit or timeout answer can be retried', () async {
      for (final status in [408, 429]) {
        final notifier = DemandVoteNotifier(_repository(status).repository);
        await notifier.ask(_place);
        expect(notifier.statusOf(_place), DemandVoteStatus.failed, reason: '$status');
      }
    });

    test('a failure can be retried', () async {
      final r = _repository(503);
      final notifier = DemandVoteNotifier(r.repository);

      await notifier.ask(_place);
      expect(notifier.statusOf(_place), DemandVoteStatus.failed);

      await notifier.ask(_place);
      expect(r.adapter.requests, hasLength(2));
    });
  });

  group('AskForServiceAction', () {
    Future<FakeHttpAdapter> pump(WidgetTester tester, int status) async {
      final r = _repository(status);
      await tester.pumpWidget(ProviderScope(
        overrides: [demandVoteRepositoryProvider.overrideWithValue(r.repository)],
        child: _host(const ServiceAreaNotice(issue: ServiceAreaIssue.notServiceable, serviceRequest: _place)),
      ));
      return r.adapter;
    }

    testWidgets('offers the request, then thanks the customer', (tester) async {
      final adapter = await pump(tester, 201);
      expect(find.text(ServiceAreaStrings.askForService), findsOneWidget);

      await tester.tap(find.text(ServiceAreaStrings.askForService));
      await tester.pumpAndSettle();

      expect(find.text(ServiceAreaStrings.askForServiceSent), findsOneWidget);
      expect(find.text(ServiceAreaStrings.askForService), findsNothing);
      expect(adapter.requests, hasLength(1));
    });

    testWidgets('shows the failure and keeps the button for a retry', (tester) async {
      await pump(tester, 500);

      await tester.tap(find.text(ServiceAreaStrings.askForService));
      await tester.pumpAndSettle();

      expect(find.text(ServiceAreaStrings.askForServiceFailed), findsOneWidget);
      expect(find.text(ServiceAreaStrings.askForService), findsOneWidget);
    });

    testWidgets('a refused request says so and offers no button', (tester) async {
      await pump(tester, 403);

      await tester.tap(find.text(ServiceAreaStrings.askForService));
      await tester.pumpAndSettle();

      expect(find.text(ServiceAreaStrings.askForServiceUnavailable), findsOneWidget);
      expect(find.text(ServiceAreaStrings.askForService), findsNothing);
    });

    testWidgets('a notice without a place offers no request', (tester) async {
      await tester.pumpWidget(_host(const ServiceAreaNotice(issue: ServiceAreaIssue.notServiceable)));

      expect(find.text(ServiceAreaStrings.askForService), findsNothing);
    });
  });
}
