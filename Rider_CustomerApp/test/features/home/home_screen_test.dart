import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:latlong2/latlong.dart';
import 'package:rider_customerapp/core/map/app_map.dart';
import 'package:rider_customerapp/core/map/map_provider.dart';
import 'package:rider_customerapp/core/storage/saved_places_provider.dart';
import 'package:rider_customerapp/core/storage/secure_storage.dart';
import 'package:rider_customerapp/core/storage/session_reset.dart';
import 'package:rider_customerapp/core/theme/app_theme.dart';
import 'package:rider_customerapp/features/cab_booking/data/booking_repository.dart';
import 'package:rider_customerapp/features/cab_booking/data/recent_places_store.dart';
import 'package:rider_customerapp/features/cab_booking/domain/map_models.dart';
import 'package:rider_customerapp/features/cab_booking/domain/vehicle_type_info.dart';
import 'package:rider_customerapp/features/cab_booking/place_search_constants.dart';
import 'package:rider_customerapp/features/cab_booking/providers/booking_flow_provider.dart';
import 'package:rider_customerapp/features/home/data/home_highlights_repository.dart';
import 'package:rider_customerapp/features/home/home_constants.dart';
import 'package:rider_customerapp/features/home/presentation/screens/home_screen.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../core/network/fake_secure_storage.dart';
import 'fake_highlights_repository.dart';

PlaceSuggestion _place(String name, double lat, double lng) =>
    PlaceSuggestion(name: name, label: '$name, Hyderabad', point: LatLng(lat, lng));

/// Location, pricing and saved places from memory (no Dio timers inside testWidgets' fake async zone).
class _FakeBookingRepository extends BookingRepository {
  _FakeBookingRepository({this.reverseName = 'Kondapur'})
      : super(locationDio: Dio(), pricingDio: Dio(), rideDio: Dio(), customerServiceDio: Dio());

  final String reverseName;
  final List<String> savedLabels = [];
  final List<String> deletedLabels = [];
  final List<LatLng> reverseLookups = [];

  @override
  Future<PlaceSuggestion> reverseGeocode(LatLng point) async {
    reverseLookups.add(point);
    return PlaceSuggestion(name: reverseName, label: '$reverseName, Hyderabad', point: point);
  }

  @override
  Future<List<PlaceSuggestion>> searchPlaces(String query, {LatLng? near}) async => const [];

  @override
  Future<RoutePlan> route(LatLng pickup, LatLng drop) async =>
      RoutePlan.fromJson({'distanceKm': 4.0, 'durationMinutes': 12.0, 'geometry': <Object>[]});

  @override
  Future<FareQuote> calculateFares(RoutePlan route,
          {String? promoCode, String? userId, LatLng? pickup, LatLng? drop}) async =>
      (fares: <String, double>{}, breakdowns: <String, FareBreakdown>{}, offered: const <VehicleTypeInfo>[]);

  @override
  Future<List<NearbyVehicle>> fetchNearbyVehicles(LatLng pickup, {String? vehicleType}) async => const [];

  @override
  Future<List<Map<String, dynamic>>> fetchSavedPlaces(String userId) async => const [];

  @override
  Future<void> savePlace(
      {required String userId,
      required String label,
      required String address,
      double? latitude,
      double? longitude}) async {
    savedLabels.add(label);
  }

  @override
  Future<void> deleteSavedPlace({required String userId, required String label}) async {
    deletedLabels.add(label);
  }
}

class _Harness {
  _Harness({List<HomeHighlight>? banners, String reverseName = 'Kondapur'})
      : repository = _FakeBookingRepository(reverseName: reverseName),
        highlights = FakeHighlightsRepository(banners: banners);

  final _FakeBookingRepository repository;
  final FakeHighlightsRepository highlights;
  late final BookingFlowNotifier flow =
      BookingFlowNotifier(repository, locate: () async => const LatLng(17.4401, 78.3489));
  late final ProviderContainer container;
}

Future<_Harness> _pumpHome(WidgetTester tester,
    {List<HomeHighlight>? banners, bool reducedMotion = false, PlaceSuggestion? pickup}) async {
  tester.view.physicalSize = const Size(1080, 2400);
  tester.view.devicePixelRatio = 1.5;
  addTearDown(tester.view.reset);
  final harness = _Harness(banners: banners);
  if (pickup != null) await harness.flow.setPickup(pickup);
  final router = GoRouter(initialLocation: '/home', routes: [
    GoRoute(path: '/home', builder: (_, __) => const HomeScreen(mapProvider: MapProvider.osm, loadProfile: false)),
    GoRoute(
        path: PlaceRoutes.placeSearch,
        builder: (_, s) => Scaffold(body: Text('search:${s.uri.queryParameters['mode']}'))),
    GoRoute(path: PlaceRoutes.vehicleSelect, builder: (_, __) => const Scaffold(body: Text('vehicle-select'))),
    GoRoute(path: HomeHighlightRoutes.wallet, builder: (_, __) => const Scaffold(body: Text('wallet-page'))),
    GoRoute(path: HomeHighlightRoutes.safety, builder: (_, __) => const Scaffold(body: Text('safety-page'))),
  ]);
  await tester.pumpWidget(UncontrolledProviderScope(
    container: harness.container = ProviderContainer(overrides: [
      bookingRepositoryProvider.overrideWithValue(harness.repository),
      bookingFlowProvider.overrideWith((ref) => harness.flow),
      homeHighlightsRepositoryProvider.overrideWithValue(harness.highlights),
      secureStorageProvider.overrideWithValue(FakeSecureStorage(userId: 'u1') as SecureStorageService),
    ]),
    child: MaterialApp.router(
      theme: AppTheme.light(AppThemeStyle.railConnect),
      routerConfig: router,
      builder: (context, child) => MediaQuery(
        data: MediaQuery.of(context).copyWith(disableAnimations: reducedMotion),
        child: child!,
      ),
    ),
  ));
  addTearDown(harness.container.dispose);
  await tester.pumpAndSettle();
  return harness;
}

Future<void> _seedDropRecents(List<String> oldestFirst) async {
  final store = RecentPlacesStore();
  for (var i = 0; i < oldestFirst.length; i++) {
    await store.add(PlaceMode.drop, _place(oldestFirst[i], 17.30 + i * 0.05, 78.40));
  }
  await store.add(PlaceMode.pickup, _place('Old pickup', 16.0, 77.0));
}

String _pillText(WidgetTester tester) => tester.widget<Text>(find.byKey(const ValueKey('home-pickup-text'))).data!;

void main() {
  setUp(() {
    SharedPreferences.setMockInitialValues({});
    SessionResetHooks.clearForTest();
  });

  group('home layout', () {
    testWidgets('shows the map, centre pin, pickup pill, search field and the last 3 drop recents', (tester) async {
      await _seedDropRecents(['Airport', 'Charminar', 'Hitech City', 'Inorbit Mall']);
      await _pumpHome(tester, pickup: _place('Gachibowli', 17.44, 78.35));

      expect(find.byType(AppMap), findsOneWidget);
      expect(find.byKey(const ValueKey('home-center-pin')), findsOneWidget);
      expect(find.text(HomeStrings.pickupPoint), findsOneWidget);
      expect(_pillText(tester), 'Gachibowli');
      expect(find.text(HomeStrings.whereToGo), findsOneWidget);
      // Newest first, at most 3, drops only.
      expect(find.text('Inorbit Mall'), findsOneWidget);
      expect(find.text('Hitech City'), findsOneWidget);
      expect(find.text('Charminar'), findsOneWidget);
      expect(find.text('Airport'), findsNothing);
      expect(find.text('Old pickup'), findsNothing);
      final first = tester.getTopLeft(find.text('Inorbit Mall')).dy;
      expect(first, lessThan(tester.getTopLeft(find.text('Charminar')).dy));
      expect(find.text('Inorbit Mall, Hyderabad'), findsOneWidget);
    });

    testWidgets('tapping the pickup pill opens the pickup search', (tester) async {
      await _pumpHome(tester, pickup: _place('Gachibowli', 17.44, 78.35));

      await tester.tap(find.byKey(const ValueKey('home-pickup')));
      await tester.pumpAndSettle();
      expect(find.text('search:pickup'), findsOneWidget);
    });

    testWidgets('the search field opens the drop search', (tester) async {
      await _pumpHome(tester, pickup: _place('Gachibowli', 17.44, 78.35));

      await tester.tap(find.byKey(const ValueKey('home-where-to')));
      await tester.pumpAndSettle();
      expect(find.text('search:drop'), findsOneWidget);
    });
  });

  group('recent drops', () {
    testWidgets('tapping a recent sets it as the drop and opens the trip planner, not vehicle selection',
        (tester) async {
      await _seedDropRecents(['Airport', 'Hitech City']);
      final harness = await _pumpHome(tester, pickup: _place('Gachibowli', 17.44, 78.35));

      await tester.tap(find.text('Hitech City'));
      await tester.pumpAndSettle();

      expect(find.text('search:drop'), findsOneWidget);
      expect(find.text('vehicle-select'), findsNothing);
      expect(harness.flow.state.drop?.name, 'Hitech City');
      expect(harness.flow.state.pickup?.name, 'Gachibowli');
    });

    testWidgets('a drop left from an earlier trip is cleared when Home opens', (tester) async {
      tester.view.physicalSize = const Size(1080, 2400);
      final harness = _Harness();
      await harness.flow.setPickup(_place('Gachibowli', 17.44, 78.35));
      await harness.flow.setDrop(_place('Old drop', 17.30, 78.40));
      final router = GoRouter(initialLocation: '/home', routes: [
        GoRoute(path: '/home', builder: (_, __) => const HomeScreen(mapProvider: MapProvider.osm, loadProfile: false)),
      ]);
      await tester.pumpWidget(UncontrolledProviderScope(
        container: harness.container = ProviderContainer(overrides: [
          bookingRepositoryProvider.overrideWithValue(harness.repository),
          bookingFlowProvider.overrideWith((ref) => harness.flow),
          homeHighlightsRepositoryProvider.overrideWithValue(harness.highlights),
          secureStorageProvider.overrideWithValue(FakeSecureStorage(userId: 'u1') as SecureStorageService),
        ]),
        child: MaterialApp.router(theme: AppTheme.light(AppThemeStyle.railConnect), routerConfig: router),
      ));
      addTearDown(harness.container.dispose);
      addTearDown(tester.view.reset);
      await tester.pumpAndSettle();

      expect(harness.flow.state.drop, isNull);
      expect(harness.flow.state.pickup?.name, 'Gachibowli');
    });

    testWidgets('the heart saves the recent as a favorite and removes it again', (tester) async {
      await _seedDropRecents(['Hitech City']);
      final harness = await _pumpHome(tester, pickup: _place('Gachibowli', 17.44, 78.35));
      final heart = find.byKey(const ValueKey('home-recent-favorite-0'));

      expect(find.descendant(of: heart, matching: find.byIcon(Icons.favorite_border_rounded)), findsOneWidget);
      await tester.tap(heart);
      await tester.pumpAndSettle();

      final saved = harness.container.read(savedPlacesProvider);
      expect(saved.single.label, 'Hitech City');
      expect(saved.single.address, 'Hitech City, Hyderabad');
      expect(harness.repository.savedLabels, ['Hitech City']);
      expect(find.descendant(of: heart, matching: find.byIcon(Icons.favorite_rounded)), findsOneWidget);
      expect(find.text(HomeStrings.favoriteSaved), findsOneWidget);

      await tester.tap(heart);
      await tester.pumpAndSettle();

      expect(harness.container.read(savedPlacesProvider), isEmpty);
      expect(harness.repository.deletedLabels, ['Hitech City']);
      expect(find.descendant(of: heart, matching: find.byIcon(Icons.favorite_border_rounded)), findsOneWidget);
    });
  });

  group('pickup pin', () {
    testWidgets('when the map stops elsewhere the point under the pin becomes the pickup, named', (tester) async {
      final harness = await _pumpHome(tester, pickup: _place('Gachibowli', 17.44, 78.35));
      final map = tester.widget<AppMap>(find.byType(AppMap));

      map.onCameraIdle!(const LatLng(17.4600, 78.3700));
      await tester.pump();
      expect(_pillText(tester), HomeBookingStrings.locating);

      await tester.pump(BookingMapConfig.pinSettle);
      await tester.pumpAndSettle();

      expect(_pillText(tester), 'Kondapur');
      expect(harness.flow.state.pickup?.point, const LatLng(17.4600, 78.3700));
      expect(find.textContaining('17.46'), findsNothing);
    });

    testWidgets('a quick second drag cancels the first lookup; re-centring on the pickup is ignored', (tester) async {
      final harness = await _pumpHome(tester, pickup: _place('Gachibowli', 17.44, 78.35));
      final map = tester.widget<AppMap>(find.byType(AppMap));
      harness.repository.reverseLookups.clear();

      map.onCameraIdle!(const LatLng(17.44, 78.35)); // the map only re-centred on the pickup
      await tester.pump(BookingMapConfig.pinSettle);
      expect(harness.repository.reverseLookups, isEmpty);
      expect(_pillText(tester), 'Gachibowli');

      map.onCameraIdle!(const LatLng(17.50, 78.40));
      await tester.pump(const Duration(milliseconds: 100));
      map.onCameraIdle!(const LatLng(17.52, 78.42));
      await tester.pump(BookingMapConfig.pinSettle);
      await tester.pumpAndSettle();

      expect(harness.repository.reverseLookups, [const LatLng(17.52, 78.42)]);
      expect(harness.flow.state.pickup?.point, const LatLng(17.52, 78.42));
    });
  });

  group('highlights', () {
    testWidgets('fall back to the built-in cards when the banners call fails', (tester) async {
      final harness = await _pumpHome(tester, pickup: _place('Gachibowli', 17.44, 78.35));

      expect(harness.highlights.calls, 1);
      expect(find.text(HomeStrings.highlights), findsOneWidget);
      expect(find.text(kHomeBuiltInHighlights.first.title), findsOneWidget);
    });

    testWidgets('show the server banners when there are some', (tester) async {
      await _pumpHome(tester,
          pickup: _place('Gachibowli', 17.44, 78.35),
          banners: const [HomeHighlight(title: 'Monsoon offer', route: HomeHighlightRoutes.offers)]);

      expect(find.text('Monsoon offer'), findsOneWidget);
      expect(find.text(kHomeBuiltInHighlights.first.title), findsNothing);
    });

    testWidgets('move on by themselves and a card with an in-app route opens it', (tester) async {
      await _pumpHome(tester, pickup: _place('Gachibowli', 17.44, 78.35));

      await tester.pump(HomeHighlightConfig.autoScrollInterval);
      await tester.pumpAndSettle();
      // The wallet card (second) is now the first visible one.
      final strip = tester.getRect(find.byKey(const ValueKey('home-highlights')));
      expect(tester.getRect(find.byKey(const ValueKey('home-highlight-1'))).left, closeTo(strip.left, 1));

      await tester.tap(find.byKey(const ValueKey('home-highlight-1')));
      await tester.pumpAndSettle();
      expect(find.text('wallet-page'), findsOneWidget);
    });

    testWidgets('stay still when the system asks for reduced motion', (tester) async {
      await _pumpHome(tester, pickup: _place('Gachibowli', 17.44, 78.35), reducedMotion: true);

      await tester.pump(HomeHighlightConfig.autoScrollInterval * 2);
      await tester.pumpAndSettle();

      final strip = tester.getRect(find.byKey(const ValueKey('home-highlights')));
      expect(tester.getRect(find.byKey(const ValueKey('home-highlight-0'))).left, closeTo(strip.left, 1));
    });

    test('banner JSON maps title, image and only known in-app links, in display order', () {
      final highlights = HomeHighlightsRepository.bannersFromJson([
        {
          'id': 2,
          'title': 'Second',
          'imageUrl': 'https://cdn.test/b.png',
          'linkUrl': 'https://evil.test',
          'displayOrder': 2
        },
        {'id': 1, 'title': 'First', 'imageUrl': 'not a url', 'linkUrl': '/wallet?from=banner', 'displayOrder': 1},
        {'id': 3, 'title': '  ', 'displayOrder': 0},
      ]);

      expect(highlights.map((h) => h.title), ['First', 'Second']);
      expect(highlights.first.route, HomeHighlightRoutes.wallet);
      expect(highlights.first.imageUrl, isNull);
      expect(highlights.last.route, isNull);
      expect(highlights.last.imageUrl, 'https://cdn.test/b.png');
      expect(HomeHighlightsRepository.bannersFromJson({'not': 'a list'}), isEmpty);
    });

    test('the provider uses the built-in cards when the server has no banners', () async {
      final container = ProviderContainer(overrides: [
        homeHighlightsRepositoryProvider.overrideWithValue(FakeHighlightsRepository(banners: const [])),
      ]);
      addTearDown(container.dispose);

      final subscription = container.listen(homeHighlightsProvider.future, (_, __) {});

      expect(await subscription.read(), kHomeBuiltInHighlights);
    });
  });
}
