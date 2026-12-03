import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:geolocator/geolocator.dart';
import 'package:rider_driverapp/core/theme/app_theme.dart';
import 'package:rider_driverapp/features/demand/data/demand_repository.dart';
import 'package:rider_driverapp/features/demand/demand_constants.dart';
import 'package:rider_driverapp/features/demand/domain/demand_place.dart';
import 'package:rider_driverapp/features/demand/presentation/widgets/drive_here_card.dart';
import 'package:rider_driverapp/features/demand/providers/drive_here_provider.dart';
import 'package:rider_driverapp/features/trips/data/device_location_service.dart';
import 'package:rider_driverapp/features/trips/domain/location_fix.dart';
import 'package:rider_driverapp/features/trips/domain/trip_action_constants.dart';

import '../../support/fake_http.dart';

class _FakeLocation implements DeviceLocationService {
  _FakeLocation(this.result);

  final LocationFixResult result;

  @override
  Future<LocationFixResult> currentFix({Duration timeLimit = TripActionConfig.fixTimeout}) async => result;

  @override
  Future<bool> ensurePermission() async => result.hasFix;

  @override
  Stream<Position> positions() => const Stream.empty();
}

const _here = LocationFixResult.fix(LocationFix(lat: 16.5, lng: 80.6));

Map<String, Object> _place({bool found = true, bool covered = false}) => {
      'responseObject': {'found': found, 'covered': covered, 'locationId': found ? 'loc-1' : null, 'name': found ? 'Nuzvid' : null},
    };

void main() {
  group('DemandRepository', () {
    test('asks for the place at the point for the ride application and votes PROVIDER', () async {
      final adapter = FakeHttpAdapter((o) async => o.method == 'GET' ? (200, _place()) : (201, {'responseObject': {'recorded': true}}));
      final repository = DemandRepository(fakeDio(adapter));

      final place = await repository.placeAt(16.5, 80.6);
      await repository.askToDrive('loc-1');

      expect(place.worthAsking, isTrue);
      expect(place.name, 'Nuzvid');
      expect(adapter.requests[0].path, DemandApi.placePath);
      expect(adapter.requests[0].queryParameters,
          {'applicationCode': DemandApi.rideApplicationCode, 'lat': 16.5, 'lng': 80.6});
      expect(adapter.requests[1].path, DemandApi.votesPath);
      expect(adapter.requests[1].data, {
        'requestObject': {'applicationCode': 'BESTRIDE_RIDER_APP', 'locationId': 'loc-1', 'intent': 'PROVIDER'},
      });
    });

    test('a covered place or no place is not worth asking', () {
      expect(DemandPlace.fromJson(_place(covered: true)['responseObject'] as Map<String, dynamic>).worthAsking, isFalse);
      expect(DemandPlace.fromJson(_place(found: false)['responseObject'] as Map<String, dynamic>).worthAsking, isFalse);
    });
  });

  group('DrivePromptNotifier', () {
    DrivePromptNotifier notifier(FakeHttpAdapter adapter, LocationFixResult fix) =>
        DrivePromptNotifier(DemandRepository(fakeDio(adapter)), _FakeLocation(fix));

    test('shows the card only in a place no franchise covers, and looks it up once', () async {
      final adapter = FakeHttpAdapter((o) async => (200, _place()));
      final n = notifier(adapter, _here);

      await n.check();
      await n.check();

      expect(n.debugState.status, DrivePromptStatus.ready);
      expect(n.debugState.place?.name, 'Nuzvid');
      expect(adapter.requests, hasLength(1));
    });

    test('stays hidden when covered, without a location, or when the lookup fails', () async {
      final covered = notifier(FakeHttpAdapter((o) async => (200, _place(covered: true))), _here);
      await covered.check();
      expect(covered.debugState.status, DrivePromptStatus.hidden);

      final noFixAdapter = FakeHttpAdapter((o) async => (200, _place()));
      final noFix = notifier(noFixAdapter, const LocationFixResult.unavailable(LocationUnavailableReason.permissionDenied));
      await noFix.check();
      expect(noFix.debugState.status, DrivePromptStatus.hidden);
      expect(noFixAdapter.requests, isEmpty);

      final failing = notifier(FakeHttpAdapter((o) async => (503, null)), _here);
      await failing.check();
      expect(failing.debugState.status, DrivePromptStatus.hidden);
    });

    test('records the vote, and a failure can be tried again', () async {
      var voteStatus = 503;
      final adapter = FakeHttpAdapter((o) async => o.method == 'GET' ? (200, _place()) : (voteStatus, null));
      final n = notifier(adapter, _here);
      await n.check();

      await n.askToDrive();
      expect(n.debugState.status, DrivePromptStatus.failed);

      voteStatus = 201;
      await n.askToDrive();
      expect(n.debugState.status, DrivePromptStatus.sent);
      await n.askToDrive();
      expect(adapter.requests.where((r) => r.method == 'POST'), hasLength(2));
    });

    test('a refused vote withdraws the card instead of offering a retry', () async {
      for (final refusal in [400, 403, 404]) {
        final adapter = FakeHttpAdapter((o) async => o.method == 'GET' ? (200, _place()) : (refusal, null));
        final n = notifier(adapter, _here);
        await n.check();

        await n.askToDrive();
        await n.askToDrive();

        expect(n.debugState.status, DrivePromptStatus.hidden, reason: '$refusal');
        expect(adapter.requests.where((r) => r.method == 'POST'), hasLength(1), reason: '$refusal');
      }
    });

    test('a timeout or rate limit on the vote may be tried again', () async {
      for (final status in DemandApi.retryableClientStatuses) {
        final n = notifier(FakeHttpAdapter((o) async => o.method == 'GET' ? (200, _place()) : (status, null)), _here);
        await n.check();
        await n.askToDrive();
        expect(n.debugState.status, DrivePromptStatus.failed, reason: '$status');
      }
    });
  });

  testWidgets('the card asks the driver and thanks them after one tap', (tester) async {
    final adapter = FakeHttpAdapter((o) async => o.method == 'GET' ? (200, _place()) : (201, {'responseObject': {'recorded': true}}));
    final container = ProviderContainer(overrides: [
      demandRepositoryProvider.overrideWithValue(DemandRepository(fakeDio(adapter))),
      deviceLocationServiceProvider.overrideWithValue(_FakeLocation(_here)),
    ]);
    addTearDown(container.dispose);
    await tester.pumpWidget(UncontrolledProviderScope(
      container: container,
      // The app palette without AppTheme's Google Fonts, which a test cannot download.
      child: MaterialApp(
        theme: ThemeData(extensions: [AppTheme.paletteFor(AppThemeStyle.nextGen, Brightness.light)]),
        home: const Scaffold(body: DriveHereCard()),
      ),
    ));
    expect(find.text(DrivePromptStrings.title), findsNothing);

    await tester.runAsync(() => container.read(drivePromptProvider.notifier).check());
    await tester.pump();
    expect(find.text(DrivePromptStrings.title), findsOneWidget);
    expect(find.text(DrivePromptStrings.body('Nuzvid')), findsOneWidget);
    expect(find.byKey(const Key('drive-here-action')), findsOneWidget);

    // The vote goes over the (fake) network: let it finish outside the test's fake time.
    await tester.runAsync(() async {
      await container.read(drivePromptProvider.notifier).askToDrive();
    });
    await tester.pump();
    expect(find.text(DrivePromptStrings.sent('Nuzvid')), findsOneWidget);
    expect(find.byKey(const Key('drive-here-action')), findsNothing);
  });
}
