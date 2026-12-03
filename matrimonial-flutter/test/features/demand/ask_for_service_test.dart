import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/config/app_config.dart';
import 'package:pasupu_kunkuma_matrimony/core/theme/app_theme.dart';
import 'package:pasupu_kunkuma_matrimony/features/demand/data/demand_vote_repository.dart';
import 'package:pasupu_kunkuma_matrimony/features/demand/demand_constants.dart';
import 'package:pasupu_kunkuma_matrimony/features/demand/domain/demand_place.dart';
import 'package:pasupu_kunkuma_matrimony/features/demand/presentation/widgets/ask_for_service_card.dart';
import 'package:pasupu_kunkuma_matrimony/features/demand/providers/demand_vote_providers.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/domain/profile.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/domain/profile_enums.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/providers/my_profile_provider.dart';
import 'package:pasupu_kunkuma_matrimony/l10n/generated/app_localizations.dart';

import '../../support/fake_http.dart';

final AppLocalizations _en = lookupAppLocalizations(const Locale('en'));

MyProfile _profile({String id = 'p1', String? city = 'Nuzvid', String? state = 'Andhra Pradesh'}) =>
    MyProfile(
      id: id,
      fullName: 'Alice',
      gender: Gender.female,
      dateOfBirth: DateTime.utc(1996, 5, 20),
      maritalStatus: MaritalStatus.neverMarried,
      photoIds: const [],
      reviewStatus: ReviewStatus.approved,
      referralCode: 'ABC',
      completionPercentage: 50,
      city: city,
      state: state,
    );

MyProfile? _currentProfile;

class _FakeProfile extends MyProfileController {
  @override
  Future<MyProfile?> build() async => _currentProfile;
}

Map<String, Object?> _place({bool found = true, bool covered = false}) => {
  'success': true,
  'responseObject': {
    'found': found,
    'covered': covered,
    'locationId': found ? 'loc-1' : null,
    'name': found ? 'Nuzvid' : null,
  },
};

const Map<String, Object?> _recorded = {
  'success': true,
  'responseObject': {'recorded': true},
};

const DemandVoteKey _key = (profileId: 'p1', locationId: 'loc-1');

ProviderContainer _container(FakeAdapter adapter) {
  final container = ProviderContainer(
    retry: (_, _) => null,
    overrides: [
      demandVoteRepositoryProvider.overrideWithValue(
        DemandVoteRepository(fakeDio(adapter)),
      ),
      myProfileControllerProvider.overrideWith(_FakeProfile.new),
    ],
  );
  addTearDown(container.dispose);
  return container;
}

Iterable<RecordedRequest> _posts(FakeAdapter adapter) =>
    adapter.requests.where((r) => r.method == 'POST');

Future<void> _pumpCard(WidgetTester tester, ProviderContainer container) async {
  await tester.pumpWidget(
    UncontrolledProviderScope(
      container: container,
      child: MaterialApp(
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        // The palette without AppTheme's Google Fonts, which a test cannot download.
        theme: ThemeData(extensions: const [AppPalette.light]),
        home: const Scaffold(body: AskForServiceCard()),
      ),
    ),
  );
  // The fake network answers within the test clock, like the other screen tests.
  await tester.pumpAndSettle();
}

void main() {
  setUp(() => _currentProfile = _profile());

  group('DemandVoteRepository', () {
    test('looks the profile city and state up for the matrimony app', () async {
      final adapter = FakeAdapter((_) => (200, _place()));
      final place = await DemandVoteRepository(
        fakeDio(adapter),
      ).placeOf((city: ' Nuzvid ', state: ' Andhra Pradesh '));

      expect(place.worthAsking, isTrue);
      expect(place.locationId, 'loc-1');
      expect(place.name, 'Nuzvid');
      expect(adapter.requests.single.method, 'GET');
      expect(adapter.requests.single.path, DemandVoteApi.placePath);
      expect(adapter.requests.single.queryParameters, {
        'applicationCode': AppConfig.applicationCode,
        'city': 'Nuzvid',
        'state': 'Andhra Pradesh',
      });
    });

    test('leaves a blank state out, and reads an empty answer as no place', () async {
      final adapter = FakeAdapter((_) => (200, {'success': true}));
      final place = await DemandVoteRepository(
        fakeDio(adapter),
      ).placeOf((city: 'Nuzvid', state: '  '));

      expect(place.found, isFalse);
      expect(place.worthAsking, isFalse);
      expect(adapter.requests.single.queryParameters, {
        'applicationCode': AppConfig.applicationCode,
        'city': 'Nuzvid',
      });
    });

    test('votes CUSTOMER for the place and the matrimony app', () async {
      final adapter = FakeAdapter((_) => (201, _recorded));
      await DemandVoteRepository(fakeDio(adapter)).askForService('loc-1');

      expect(adapter.requests.single.method, 'POST');
      expect(adapter.requests.single.path, DemandVoteApi.votesPath);
      expect(adapter.requests.single.body, {
        'requestObject': {
          'applicationCode': 'PASUPU_KUMKUMA_MATRIMONY_APP',
          'locationId': 'loc-1',
          'intent': 'CUSTOMER',
        },
      });
    });
  });

  group('DemandPlace', () {
    test('only a found, uncovered, named place is worth asking', () {
      DemandPlace parse(Map<String, Object?> body) => DemandPlace.fromJson(
        Map<String, dynamic>.from(body['responseObject'] as Map),
      );
      expect(parse(_place()).worthAsking, isTrue);
      expect(parse(_place(covered: true)).worthAsking, isFalse);
      expect(parse(_place(found: false)).worthAsking, isFalse);
      expect(
        const DemandPlace(found: true, covered: false, locationId: 'loc-1', name: ' ').worthAsking,
        isFalse,
      );
      expect(DemandPlace.none.worthAsking, isFalse);
    });
  });

  group('demandPlaceProvider', () {
    test('a failed lookup reads as no place instead of an error', () async {
      final container = _container(FakeAdapter((_) => (503, null)));
      const DemandPlaceQuery query = (city: 'Nuzvid', state: null);
      // Keep the auto-disposed lookup alive while it is read.
      container.listen(demandPlaceProvider(query), (_, _) {});
      final place = await container.read(
        demandPlaceProvider(query).future,
      );
      expect(place.worthAsking, isFalse);
    });
  });

  group('DemandVoteNotifier', () {
    test('records the vote once; a repeat is not sent again', () async {
      final adapter = FakeAdapter((_) => (201, _recorded));
      final container = _container(adapter);
      final notifier = container.read(demandVoteProvider.notifier);

      await notifier.ask(_key);
      await notifier.ask(_key);

      expect(notifier.statusOf(_key), DemandVoteStatus.sent);
      expect(_posts(adapter), hasLength(1));
    });

    test('a server error or no answer may be tried again', () async {
      var status = 503;
      final adapter = FakeAdapter((_) => (status, status == 201 ? _recorded : null));
      final container = _container(adapter);
      final notifier = container.read(demandVoteProvider.notifier);

      await notifier.ask(_key);
      expect(notifier.statusOf(_key), DemandVoteStatus.failed);

      status = 201;
      await notifier.ask(_key);
      expect(notifier.statusOf(_key), DemandVoteStatus.sent);
      expect(_posts(adapter), hasLength(2));
    });

    test('a timeout or rate limit is also retryable', () async {
      for (final status in DemandVoteApi.retryableClientStatuses) {
        final container = _container(FakeAdapter((_) => (status, null)));
        final notifier = container.read(demandVoteProvider.notifier);
        await notifier.ask(_key);
        expect(notifier.statusOf(_key), DemandVoteStatus.failed, reason: '$status');
      }
    });

    test('a refusal is final and never sent again', () async {
      for (final refusal in [400, 403, 404]) {
        final adapter = FakeAdapter((_) => (refusal, {'success': false}));
        final container = _container(adapter);
        final notifier = container.read(demandVoteProvider.notifier);

        await notifier.ask(_key);
        await notifier.ask(_key);

        expect(notifier.statusOf(_key), DemandVoteStatus.unavailable, reason: '$refusal');
        expect(_posts(adapter), hasLength(1), reason: '$refusal');
      }
    });

    test('votes are kept per member', () async {
      final adapter = FakeAdapter((_) => (201, _recorded));
      final container = _container(adapter);
      final notifier = container.read(demandVoteProvider.notifier);

      await notifier.ask(_key);

      const other = (profileId: 'p2', locationId: 'loc-1');
      expect(notifier.statusOf(other), DemandVoteStatus.idle);
    });
  });

  group('AskForServiceCard', () {
    testWidgets('asks the member for an uncovered place and thanks them after one tap', (
      tester,
    ) async {
      final adapter = FakeAdapter(
        (r) => r.method == 'GET' ? (200, _place()) : (201, _recorded),
      );
      final container = _container(adapter);
      await _pumpCard(tester, container);

      expect(find.text(_en.demandPromptTitle), findsOneWidget);
      expect(find.text(_en.demandPromptBody('Nuzvid')), findsOneWidget);
      expect(find.text(_en.demandPromptAction), findsOneWidget);

      await tester.tap(find.byKey(AskForServiceCard.actionKey));
      await tester.pumpAndSettle();

      expect(find.text(_en.demandPromptSent('Nuzvid')), findsOneWidget);
      expect(find.byKey(AskForServiceCard.actionKey), findsNothing);
      expect(_posts(adapter), hasLength(1));
    });

    testWidgets('a failed vote shows the error and keeps the button to retry', (tester) async {
      final adapter = FakeAdapter((r) => r.method == 'GET' ? (200, _place()) : (503, null));
      final container = _container(adapter);
      await _pumpCard(tester, container);

      await tester.tap(find.byKey(AskForServiceCard.actionKey));
      await tester.pumpAndSettle();

      expect(find.text(_en.demandPromptFailed), findsOneWidget);
      expect(find.byKey(AskForServiceCard.actionKey), findsOneWidget);
    });

    testWidgets('a refused vote withdraws the card', (tester) async {
      final adapter = FakeAdapter((r) => r.method == 'GET' ? (200, _place()) : (400, {'success': false}));
      final container = _container(adapter);
      await _pumpCard(tester, container);

      await tester.tap(find.byKey(AskForServiceCard.actionKey));
      await tester.pumpAndSettle();

      expect(find.text(_en.demandPromptTitle), findsNothing);
    });

    testWidgets('stays hidden when a franchise covers the place', (tester) async {
      await _pumpCard(tester, _container(FakeAdapter((_) => (200, _place(covered: true)))));
      expect(find.text(_en.demandPromptTitle), findsNothing);
    });

    testWidgets('stays hidden when the lookup fails', (tester) async {
      await _pumpCard(tester, _container(FakeAdapter((_) => (500, null))));
      expect(find.text(_en.demandPromptTitle), findsNothing);
    });

    testWidgets('stays hidden, without a lookup, when the profile has no city', (tester) async {
      _currentProfile = _profile(city: '  ');
      final adapter = FakeAdapter((_) => (200, _place()));
      await _pumpCard(tester, _container(adapter));

      expect(find.text(_en.demandPromptTitle), findsNothing);
      expect(adapter.requests, isEmpty);
    });

    testWidgets('stays hidden, without a lookup, before a profile exists', (tester) async {
      _currentProfile = null;
      final adapter = FakeAdapter((_) => (200, _place()));
      await _pumpCard(tester, _container(adapter));

      expect(find.text(_en.demandPromptTitle), findsNothing);
      expect(adapter.requests, isEmpty);
    });
  });
}
