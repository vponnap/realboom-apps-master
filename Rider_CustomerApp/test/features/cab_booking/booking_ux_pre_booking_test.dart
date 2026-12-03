import 'dart:async';
import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:latlong2/latlong.dart';
import 'package:rider_customerapp/core/constants/app_constants.dart';
import 'package:rider_customerapp/core/map/map_provider.dart';
import 'package:rider_customerapp/core/storage/secure_storage.dart';
import 'package:rider_customerapp/core/storage/session_reset.dart';
import 'package:rider_customerapp/core/theme/app_theme.dart';
import 'package:rider_customerapp/features/cab_booking/data/booking_repository.dart';
import 'package:rider_customerapp/features/cab_booking/data/recent_places_store.dart';
import 'package:rider_customerapp/features/cab_booking/domain/map_models.dart';
import 'package:rider_customerapp/features/cab_booking/domain/vehicle_type_info.dart';
import 'package:rider_customerapp/features/cab_booking/place_search_constants.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/screens/choose_on_map_screen.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/screens/place_search_screen.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/screens/vehicle_screen.dart';
import 'package:rider_customerapp/features/cab_booking/providers/booking_flow_provider.dart';
import 'package:rider_customerapp/features/cab_booking/providers/place_search_provider.dart';
import 'package:rider_customerapp/features/home/data/home_highlights_repository.dart';
import 'package:rider_customerapp/features/home/home_constants.dart';
import 'package:rider_customerapp/features/home/presentation/screens/home_screen.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../core/network/fake_secure_storage.dart';
import '../wallet_credits/fake_http_adapter.dart';
import '../home/fake_highlights_repository.dart';

PlaceSuggestion _place(String name, double lat, double lng, [String? label]) =>
    PlaceSuggestion(name: name, label: label ?? '$name, Hyderabad', point: LatLng(lat, lng));

Map<String, Object?> _envelope(Object? object) => {'status': true, 'object': object};

/// Answers the location/pricing/customer calls of the pre-booking flow.
class _Backend {
  _Backend({this.searchReply, this.fareTypes = kVehicleTypes, this.reverseName = 'Gachibowli'});

  final FakeReply Function(String query)? searchReply;
  final List<String> fareTypes;
  final String reverseName;
  late final FakeHttpAdapter adapter = FakeHttpAdapter(_handle);

  FakeReply _handle(RequestOptions o) {
    if (o.path.endsWith('/location/geocode')) {
      final query = o.queryParameters['query'].toString();
      return searchReply?.call(query) ??
          FakeReply(200, _envelope([
            {'name': 'Hitech City', 'label': 'Hitech City, Hyderabad', 'latitude': 17.44, 'longitude': 78.38},
          ]));
    }
    if (o.path.endsWith('/location/reverse-geocode')) {
      final body = o.data as Map;
      return FakeReply(200, _envelope({
        'name': reverseName,
        'label': '$reverseName, Hyderabad',
        'latitude': body['latitude'],
        'longitude': body['longitude'],
      }));
    }
    if (o.path.endsWith('/location/route')) {
      return FakeReply(200, _envelope({
        'distanceKm': 4.9,
        'durationMinutes': 14.0,
        'geometry': [
          {'latitude': 17.44, 'longitude': 78.35},
          {'latitude': 17.43, 'longitude': 78.37},
          {'latitude': 17.42, 'longitude': 78.38},
        ],
      }));
    }
    if (o.path.endsWith('/pricing/estimate')) {
      final type = (o.data as Map)['vehicleType'];
      if (!fareTypes.contains(type)) return const FakeReply(500, {'status': false});
      return FakeReply(200, _envelope({'vehicleType': type, 'distanceKm': 4.9, 'total': 100 + kVehicleTypes.indexOf(type)}));
    }
    if (o.path.endsWith('/drivers/nearby')) return FakeReply(200, _envelope(<Object>[]));
    if (o.path.contains('/saved-places')) return const FakeReply(200, <Object>[]);
    return const FakeReply(404, {'status': false});
  }

  /// Answers from memory (no Dio timers), so it also works inside testWidgets' fake async zone. Same data as the
  /// HTTP handler above.
  BookingRepository repository() => _MemoryRepository(this);
}

class _MemoryRepository extends BookingRepository {
  _MemoryRepository(this._backend)
      : super(locationDio: Dio(), pricingDio: Dio(), rideDio: Dio(), customerServiceDio: Dio());

  final _Backend _backend;

  Map<String, dynamic> _object(String path, Object? data, [Map<String, dynamic>? query]) {
    final reply = _backend._handle(RequestOptions(path: path, data: data, queryParameters: query ?? const {}));
    if (reply.status != 200) {
      throw DioException(requestOptions: RequestOptions(path: path), response: Response(
          requestOptions: RequestOptions(path: path), statusCode: reply.status));
    }
    return Map<String, dynamic>.from(reply.body as Map);
  }

  @override
  Future<List<PlaceSuggestion>> searchPlaces(String query, {LatLng? near}) async =>
      (_object('/location/geocode', null, {'query': query})['object'] as List)
          .map((e) => PlaceSuggestion.fromJson(Map<String, dynamic>.from(e as Map)))
          .toList();

  @override
  Future<PlaceSuggestion> reverseGeocode(LatLng point) async => PlaceSuggestion.fromJson(Map<String, dynamic>.from(
      _object('/location/reverse-geocode', {'latitude': point.latitude, 'longitude': point.longitude})['object'] as Map));

  @override
  Future<RoutePlan> route(LatLng pickup, LatLng drop) async =>
      RoutePlan.fromJson(Map<String, dynamic>.from(_object('/location/route', null)['object'] as Map));

  @override
  Future<FareQuote> calculateFares(RoutePlan route,
      {String? promoCode, String? userId, LatLng? pickup, LatLng? drop}) async {
    final fares = <String, double>{};
    final breakdowns = <String, FareBreakdown>{};
    for (final type in kVehicleTypes) {
      if (!_backend.fareTypes.contains(type)) continue;
      final json = Map<String, dynamic>.from(_object('/pricing/estimate', {'vehicleType': type})['object'] as Map);
      final breakdown = FareBreakdown.fromEstimateJson(json, fallbackDistanceKm: route.distanceKm);
      fares[type] = breakdown.total.doubleValue;
      breakdowns[type] = breakdown;
    }
    return (fares: fares, breakdowns: breakdowns, offered: const <VehicleTypeInfo>[]);
  }

  @override
  Future<List<NearbyVehicle>> fetchNearbyVehicles(LatLng pickup, {String? vehicleType}) async => const [];

  @override
  Future<List<Map<String, dynamic>>> fetchSavedPlaces(String userId) async => const [];
}

List<Override> _overrides(BookingFlowNotifier flow, _Backend backend) => [
      homeHighlightsRepositoryProvider.overrideWithValue(FakeHighlightsRepository()),
      bookingRepositoryProvider.overrideWithValue(backend.repository()),
      bookingFlowProvider.overrideWith((ref) => flow),
      secureStorageProvider.overrideWithValue(FakeSecureStorage(userId: 'u1') as SecureStorageService),
    ];

Future<void> _pumpRouter(WidgetTester tester, String initial, List<Override> overrides) async {
  final router = GoRouter(initialLocation: initial, routes: [
    GoRoute(path: '/home', builder: (_, __) => const HomeScreen(mapProvider: MapProvider.osm, loadProfile: false)),
    GoRoute(
        path: PlaceRoutes.placeSearch,
        builder: (_, s) => PlaceSearchScreen(
            mode: PlaceMode.fromQuery(s.uri.queryParameters['mode']),
            newTrip: s.uri.queryParameters.containsKey(PlaceRoutes.newTripParam))),
    GoRoute(
        path: PlaceRoutes.chooseOnMap,
        builder: (_, s) => ChooseOnMapScreen(
            mode: PlaceMode.fromQuery(s.uri.queryParameters['mode']), mapProvider: MapProvider.osm)),
    GoRoute(path: PlaceRoutes.vehicleSelect, builder: (_, __) => const VehicleScreen(mapProvider: MapProvider.osm)),
    GoRoute(path: '/confirm-details', builder: (_, __) => const Scaffold(body: Text('confirm'))),
  ]);
  await tester.pumpWidget(ProviderScope(overrides: overrides, child: MaterialApp.router(theme: AppTheme.light(AppThemeStyle.railConnect), routerConfig: router)));
}

void _tallView(WidgetTester tester) {
  tester.view.physicalSize = const Size(1080, 2400);
  tester.view.devicePixelRatio = 1.5;
  addTearDown(tester.view.reset);
}

TextField _field(WidgetTester tester, String key) => tester.widget<TextField>(find.byKey(ValueKey(key)));

String _fieldText(WidgetTester tester, String key) => _field(tester, key).controller!.text;

bool _hasFocus(WidgetTester tester, String key) => _field(tester, key).focusNode!.hasFocus;

bool _continueEnabled(WidgetTester tester) =>
    tester.widget<FilledButton>(find.byKey(const ValueKey('planner-continue'))).onPressed != null;

void main() {
  setUp(() {
    SharedPreferences.setMockInitialValues({});
    SessionResetHooks.clearForTest();
  });

  group('recent places (9.2)', () {
    test('keeps at most 3 per mode, newest first, without duplicates', () async {
      final store = RecentPlacesStore();
      for (final name in ['A', 'B', 'C', 'D']) {
        await store.add(PlaceMode.drop, _place(name, 17 + name.codeUnitAt(0) / 100, 78));
      }
      await store.add(PlaceMode.drop, _place('C', 17 + 'C'.codeUnitAt(0) / 100, 78)); // used again
      await store.add(PlaceMode.pickup, _place('Home', 10, 10));

      expect((await store.forMode(PlaceMode.drop)).map((p) => p.name), ['C', 'D', 'B']);
      expect((await store.forMode(PlaceMode.pickup)).map((p) => p.name), ['Home']);
    });

    test('a place within a few metres of a recent one replaces it', () async {
      final store = RecentPlacesStore();
      await store.add(PlaceMode.pickup, _place('Gate 1', 17.44000, 78.35000));
      await store.add(PlaceMode.pickup, _place('Main gate', 17.44010, 78.35010));

      expect((await store.forMode(PlaceMode.pickup)).map((p) => p.name), ['Main gate']);
    });

    test('a longer stored history is trimmed and written back on first read', () async {
      final stored = [
        for (var i = 0; i < 9; i++)
          {'mode': i.isEven ? 'drop' : 'pickup', 'name': 'P$i', 'label': 'P$i', 'lat': 17.0 + i, 'lng': 78.0},
        {'mode': 'drop', 'name': '', 'lat': 1.0, 'lng': 1.0}, // unreadable
      ];
      SharedPreferences.setMockInitialValues({PlaceSearchConfig.recentPrefsKey: jsonEncode(stored)});
      final store = RecentPlacesStore();

      final all = await store.load();

      expect(all.where((r) => r.mode == PlaceMode.drop).map((r) => r.place.name), ['P0', 'P2', 'P4']);
      expect(all.where((r) => r.mode == PlaceMode.pickup).map((r) => r.place.name), ['P1', 'P3', 'P5']);
      final prefs = await SharedPreferences.getInstance();
      expect((jsonDecode(prefs.getString(PlaceSearchConfig.recentPrefsKey)!) as List), hasLength(6));
    });

    test('sign-out clears the recents', () async {
      final container = ProviderContainer();
      addTearDown(container.dispose);
      await container.read(recentPlacesProvider.notifier).add(PlaceMode.drop, _place('Office', 17, 78));

      await SessionResetHooks.runAll();

      expect(container.read(recentPlacesProvider), isEmpty);
      expect(await RecentPlacesStore().load(), isEmpty);
    });
  });

  group('place search controller', () {
    test('moves through loading, results, empty and error, and retries', () async {
      var reply = <PlaceSuggestion>[_place('Hitech City', 17.44, 78.38)];
      Object? failure;
      final controller = PlaceSearchController((q) async {
        if (failure != null) throw failure;
        return reply;
      }, debounce: Duration.zero);

      controller.onQueryChanged('h');
      expect(controller.state.status, PlaceSearchStatus.idle);

      controller.onQueryChanged('hitech');
      expect(controller.state.status, PlaceSearchStatus.loading);
      await Future<void>.delayed(Duration.zero);
      expect(controller.state.status, PlaceSearchStatus.results);
      expect(controller.state.results.single.name, 'Hitech City');

      reply = [];
      controller.onQueryChanged('zzzz');
      await Future<void>.delayed(Duration.zero);
      expect(controller.state.status, PlaceSearchStatus.empty);

      failure = DioException(requestOptions: RequestOptions(path: '/geocode'));
      controller.onQueryChanged('hitech city');
      await Future<void>.delayed(Duration.zero);
      expect(controller.state.status, PlaceSearchStatus.error);

      failure = null;
      reply = [_place('Hitech City', 17.44, 78.38)];
      controller.retry();
      await Future<void>.delayed(Duration.zero);
      expect(controller.state.status, PlaceSearchStatus.results);
    });

    test('an answer for an older query is dropped', () async {
      final slow = Completer<List<PlaceSuggestion>>();
      final controller = PlaceSearchController(
        (q) => q == 'old' ? slow.future : Future.value([_place('New', 1, 1)]),
        debounce: Duration.zero,
      );

      controller.onQueryChanged('old');
      controller.onQueryChanged('new');
      await Future<void>.delayed(Duration.zero);
      slow.complete([_place('Old', 2, 2)]);
      await Future<void>.delayed(Duration.zero);

      expect(controller.state.results.single.name, 'New');
    });

    test('waits for the typing to pause before searching', () async {
      var calls = 0;
      final controller = PlaceSearchController((q) async {
        calls++;
        return const [];
      }, debounce: const Duration(milliseconds: 30));

      controller.onQueryChanged('hi');
      controller.onQueryChanged('hit');
      controller.onQueryChanged('hite');
      await Future<void>.delayed(const Duration(milliseconds: 80));

      expect(calls, 1);
      controller.dispose();
    });
  });

  group('place search screen', () {
    testWidgets('shows results with name and address, then the empty and error states', (tester) async {
      final backend = _Backend(searchReply: (q) {
        if (q == 'nowhere') return FakeReply(200, _envelope(<Object>[]));
        if (q == 'broken') return const FakeReply(503, {'status': false});
        return FakeReply(200, _envelope([
          {'name': 'Hitech City', 'label': 'Hitech City, Hyderabad, Telangana', 'latitude': 17.44, 'longitude': 78.38},
        ]));
      });
      final flow = BookingFlowNotifier(backend.repository());
      await _pumpRouter(tester, PlaceRoutes.search(PlaceMode.drop), _overrides(flow, backend));
      await tester.pumpAndSettle();

      expect(find.text(PlaceSearchStrings.chooseOnMap), findsOneWidget);
      expect(find.text(PlaceSearchStrings.useCurrentLocation), findsNothing); // pickup only

      await tester.enterText(find.byKey(const ValueKey('planner-drop-field')), 'hitech');
      await tester.pump(PlaceSearchConfig.debounce);
      await tester.pumpAndSettle();
      expect(find.text('Hitech City'), findsOneWidget);
      expect(find.text('Hitech City, Hyderabad, Telangana'), findsOneWidget);

      await tester.enterText(find.byKey(const ValueKey('planner-drop-field')), 'nowhere');
      await tester.pump(PlaceSearchConfig.debounce);
      await tester.pumpAndSettle();
      expect(find.byKey(const ValueKey('search-empty')), findsOneWidget);

      await tester.enterText(find.byKey(const ValueKey('planner-drop-field')), 'broken');
      await tester.pump(PlaceSearchConfig.debounce);
      await tester.pumpAndSettle();
      expect(find.byKey(const ValueKey('search-error')), findsOneWidget);
      expect(find.text(PlaceSearchStrings.retry), findsOneWidget);
    });

    testWidgets('pickup mode offers the current location and shows only the last 3 pickup recents', (tester) async {
      final backend = _Backend();
      final store = RecentPlacesStore();
      for (var i = 0; i < 5; i++) {
        await store.add(PlaceMode.pickup, _place('Pickup $i', 17 + i * 0.1, 78));
      }
      await store.add(PlaceMode.drop, _place('Some drop', 10, 10));
      final flow = BookingFlowNotifier(backend.repository());
      await _pumpRouter(tester, PlaceRoutes.search(PlaceMode.pickup), _overrides(flow, backend));
      await tester.pumpAndSettle();

      expect(find.text(PlaceSearchStrings.useCurrentLocation), findsOneWidget);
      expect(find.text('Pickup 4'), findsOneWidget);
      expect(find.text('Pickup 3'), findsOneWidget);
      expect(find.text('Pickup 2'), findsOneWidget);
      expect(find.text('Pickup 1'), findsNothing);
      expect(find.text('Some drop'), findsNothing);
    });

    testWidgets('choosing a drop stays on the planner; Continue opens vehicle selection with every vehicle type',
        (tester) async {
      // Pricing answers only for AUTO: the other types must still be listed (not hidden by a one-type cache).
      _tallView(tester);
      final backend = _Backend(fareTypes: const ['AUTO']);
      final flow = BookingFlowNotifier(backend.repository());
      await flow.setPickup(_place('Gachibowli', 17.44, 78.35));
      await _pumpRouter(tester, PlaceRoutes.search(PlaceMode.drop), _overrides(flow, backend));
      await tester.pumpAndSettle();

      await tester.enterText(find.byKey(const ValueKey('planner-drop-field')), 'hitech');
      await tester.pump(PlaceSearchConfig.debounce);
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey('result-Hitech City-17.44')));
      await tester.pumpAndSettle();

      expect(find.text(VehicleSelectStrings.title), findsNothing);
      expect(_fieldText(tester, 'planner-drop-field'), 'Hitech City');
      expect(_fieldText(tester, 'planner-pickup-field'), 'Gachibowli');

      await tester.tap(find.byKey(const ValueKey('planner-continue')));
      await tester.pumpAndSettle();

      expect(find.text(VehicleSelectStrings.title), findsOneWidget);
      for (final type in kVehicleTypes) {
        expect(find.byKey(ValueKey('vehicle-$type')), findsOneWidget);
      }
      expect(find.text(VehicleSelectStrings.fareUnavailable), findsNWidgets(kVehicleTypes.length - 1));
      expect(find.textContaining('14 ${VehicleSelectStrings.tripMinutes}'), findsWidgets);
      expect(flow.state.drop?.name, 'Hitech City');
    });
  });

  group('trip planner (both ends before vehicles)', () {
    testWidgets('the home pickup pill opens the planner on the pickup with the drop field shown', (tester) async {
      _tallView(tester);
      final backend = _Backend();
      final flow = BookingFlowNotifier(backend.repository());
      await flow.setPickup(_place('Gachibowli', 17.44, 78.35));
      await _pumpRouter(tester, '/home', _overrides(flow, backend));
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const ValueKey('home-pickup')));
      await tester.pumpAndSettle();

      expect(_fieldText(tester, 'planner-pickup-field'), 'Gachibowli');
      expect(_hasFocus(tester, 'planner-pickup-field'), isTrue);
      expect(find.byKey(const ValueKey('planner-drop-field')), findsOneWidget);
      expect(_fieldText(tester, 'planner-drop-field'), isEmpty);
      expect(find.text(PlaceSearchStrings.useCurrentLocation), findsOneWidget);
      expect(_continueEnabled(tester), isFalse);
    });

    testWidgets('"Where do you want to go?" opens the planner on the drop with the pickup filled', (tester) async {
      _tallView(tester);
      final backend = _Backend();
      final flow = BookingFlowNotifier(backend.repository());
      await flow.setPickup(_place('Gachibowli', 17.44, 78.35));
      await _pumpRouter(tester, '/home', _overrides(flow, backend));
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const ValueKey('home-where-to')));
      await tester.pumpAndSettle();

      expect(_hasFocus(tester, 'planner-drop-field'), isTrue);
      expect(_fieldText(tester, 'planner-pickup-field'), 'Gachibowli');
      expect(find.text(PlaceSearchStrings.useCurrentLocation), findsNothing);

      // Back returns to Home with the pickup kept.
      await tester.tap(find.byIcon(Icons.arrow_back_rounded));
      await tester.pumpAndSettle();
      expect(find.text(HomeStrings.whereToGo), findsOneWidget);
      expect(flow.state.pickup?.name, 'Gachibowli');
    });

    testWidgets('choosing the pickup moves the focus to the empty drop and does not navigate', (tester) async {
      _tallView(tester);
      final backend = _Backend();
      final flow = BookingFlowNotifier(backend.repository());
      await flow.setPickup(_place('Gachibowli', 17.44, 78.35));
      await _pumpRouter(tester, PlaceRoutes.search(PlaceMode.pickup), _overrides(flow, backend));
      await tester.pumpAndSettle();

      await tester.enterText(find.byKey(const ValueKey('planner-pickup-field')), 'hitech');
      await tester.pump(PlaceSearchConfig.debounce);
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey('result-Hitech City-17.44')));
      await tester.pumpAndSettle();

      expect(flow.state.pickup?.name, 'Hitech City');
      expect(_fieldText(tester, 'planner-pickup-field'), 'Hitech City');
      expect(_hasFocus(tester, 'planner-drop-field'), isTrue);
      expect(find.text(VehicleSelectStrings.title), findsNothing);
      expect(find.byKey(const ValueKey('planner-continue')), findsOneWidget);
      expect(_continueEnabled(tester), isFalse);
    });

    testWidgets('Continue stays disabled until both ends are set', (tester) async {
      _tallView(tester);
      final backend = _Backend();
      final flow = BookingFlowNotifier(backend.repository());
      await _pumpRouter(tester, PlaceRoutes.search(PlaceMode.drop), _overrides(flow, backend));
      await tester.pumpAndSettle();
      expect(_continueEnabled(tester), isFalse);

      await tester.enterText(find.byKey(const ValueKey('planner-drop-field')), 'hitech');
      await tester.pump(PlaceSearchConfig.debounce);
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey('result-Hitech City-17.44')));
      await tester.pumpAndSettle();

      // Drop set, pickup still empty: the focus moves to the pickup and Continue stays off.
      expect(_continueEnabled(tester), isFalse);
      expect(_hasFocus(tester, 'planner-pickup-field'), isTrue);

      await flow.setPickup(_place('Gachibowli', 17.44, 78.35));
      await tester.pumpAndSettle();
      expect(_fieldText(tester, 'planner-pickup-field'), 'Gachibowli');
      expect(_continueEnabled(tester), isTrue);
    });

    testWidgets('a recent drop on Home fills the drop and opens the planner ready to continue', (tester) async {
      _tallView(tester);
      final store = RecentPlacesStore();
      await store.add(PlaceMode.drop, _place('Inorbit Mall', 17.43, 78.38));
      final backend = _Backend();
      final flow = BookingFlowNotifier(backend.repository());
      await flow.setPickup(_place('Gachibowli', 17.44, 78.35));
      await _pumpRouter(tester, '/home', _overrides(flow, backend));
      await tester.pumpAndSettle();

      await tester.tap(find.text('Inorbit Mall'));
      await tester.pumpAndSettle();

      expect(find.text(VehicleSelectStrings.title), findsNothing);
      expect(_fieldText(tester, 'planner-pickup-field'), 'Gachibowli');
      expect(_fieldText(tester, 'planner-drop-field'), 'Inorbit Mall');
      expect(_continueEnabled(tester), isTrue);
    });

    testWidgets('a drop from an earlier trip is not carried into a new trip', (tester) async {
      _tallView(tester);
      final backend = _Backend();
      final flow = BookingFlowNotifier(backend.repository());
      await flow.setPickup(_place('Gachibowli', 17.44, 78.35));
      await flow.setDrop(_place('Old drop', 17.30, 78.40));
      await _pumpRouter(tester, PlaceRoutes.search(PlaceMode.drop, newTrip: true), _overrides(flow, backend));
      await tester.pumpAndSettle();

      expect(flow.state.drop, isNull);
      expect(flow.state.pickup?.name, 'Gachibowli');
      expect(_fieldText(tester, 'planner-drop-field'), isEmpty);
      expect(_continueEnabled(tester), isFalse);
    });

    testWidgets('pickup and drop at the same place show a hint and do not continue', (tester) async {
      _tallView(tester);
      final backend = _Backend();
      final flow = BookingFlowNotifier(backend.repository());
      await flow.setPickup(_place('Gachibowli', 17.44, 78.35));
      await flow.setDrop(_place('Gachibowli gate', 17.4401, 78.3501));
      await _pumpRouter(tester, PlaceRoutes.search(PlaceMode.drop), _overrides(flow, backend));
      await tester.pumpAndSettle();

      expect(find.text(PlaceSearchStrings.samePlace), findsOneWidget);
      expect(_continueEnabled(tester), isFalse);
    });

    testWidgets('swap exchanges the pickup and the drop', (tester) async {
      _tallView(tester);
      final backend = _Backend();
      final flow = BookingFlowNotifier(backend.repository());
      await flow.setPickup(_place('Gachibowli', 17.44, 78.35));
      await flow.setDrop(_place('Hitech City', 17.44, 78.38));
      await _pumpRouter(tester, PlaceRoutes.search(PlaceMode.drop), _overrides(flow, backend));
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const ValueKey('planner-swap')));
      await tester.pumpAndSettle();

      expect(flow.state.pickup?.name, 'Hitech City');
      expect(flow.state.drop?.name, 'Gachibowli');
      expect(_fieldText(tester, 'planner-pickup-field'), 'Hitech City');
      expect(_fieldText(tester, 'planner-drop-field'), 'Gachibowli');
    });
  });

  group('vehicle selection (9.6)', () {
    test('lists every vehicle type and pre-selects the last choice only when it has a fare', () {
      final options = vehicleOptions({'AUTO': 80});
      expect(options.map((o) => o.type), kVehicleTypes);
      expect(options.firstWhere((o) => o.type == 'AUTO').fare, 80);
      expect(options.where((o) => o.fare == null), hasLength(kVehicleTypes.length - 1));

      expect(preselectedVehicle({'AUTO': 80, 'BIKE': 40}, 'AUTO'), 'AUTO');
      expect(preselectedVehicle({'AUTO': 80, 'BIKE': 40}, 'CAB_PREMIUM'), 'BIKE');
      expect(preselectedVehicle({}, 'AUTO'), isNull);
    });

    test('a new trip forgets the old drop, route and fares but keeps the pickup and the vehicle preference', () async {
      final backend = _Backend();
      final flow = BookingFlowNotifier(backend.repository());
      await flow.setPickup(_place('Gachibowli', 17.44, 78.35));
      await flow.setDrop(_place('Hitech City', 17.44, 78.38));
      flow.selectVehicle('AUTO');
      expect(flow.state.fares, hasLength(kVehicleTypes.length));

      flow.startNewTrip();

      expect(flow.state.drop, isNull);
      expect(flow.state.route, isNull);
      expect(flow.state.fares, isEmpty);
      expect(flow.state.pickup?.name, 'Gachibowli');
      expect(flow.state.vehicleType, 'AUTO');
    });

    test('a failed route refresh leaves no stale route or fares behind', () async {
      var failRoute = false;
      final adapter = FakeHttpAdapter((o) {
        if (o.path.endsWith('/location/route')) {
          return failRoute
              ? const FakeReply(503, {'status': false})
              : FakeReply(200, _envelope({'distanceKm': 3.0, 'durationMinutes': 9.0, 'geometry': []}));
        }
        if (o.path.endsWith('/pricing/estimate')) {
          return FakeReply(200, _envelope({'total': 90}));
        }
        return FakeReply(200, _envelope(<Object>[]));
      });
      final dio = fakeDio(adapter);
      final flow = BookingFlowNotifier(
          BookingRepository(locationDio: dio, pricingDio: dio, rideDio: dio, customerServiceDio: dio));
      await flow.setPickup(_place('A', 17.0, 78.0));
      await flow.setDrop(_place('B', 17.1, 78.1));
      expect(flow.state.route, isNotNull);

      failRoute = true;
      await flow.setDrop(_place('C', 17.2, 78.2));

      expect(flow.state.route, isNull);
      expect(flow.state.fares, isEmpty);
      expect(flow.state.error, isNotNull);
    });

    test('sign-out resets the booking draft', () async {
      final backend = _Backend();
      final container = ProviderContainer(overrides: [bookingRepositoryProvider.overrideWithValue(backend.repository())]);
      addTearDown(container.dispose);
      final flow = container.read(bookingFlowProvider.notifier);
      await flow.setPickup(_place('Gachibowli', 17.44, 78.35));

      await SessionResetHooks.runAll();

      expect(container.read(bookingFlowProvider).pickup, isNull);
    });
  });

  group('home and choose on map', () {
    testWidgets('home fills the pickup from the current location by name, never coordinates', (tester) async {
      final backend = _Backend(reverseName: 'Gachibowli Stadium');
      final located = Completer<LatLng>();
      final flow = BookingFlowNotifier(backend.repository(), locate: () => located.future);
      await _pumpRouter(tester, '/home', _overrides(flow, backend));
      await tester.pump();
      await tester.pump();

      expect(find.text(HomeBookingStrings.locating), findsOneWidget);

      located.complete(const LatLng(17.4401, 78.3489));
      await tester.pumpAndSettle();

      expect(find.text('Gachibowli Stadium'), findsOneWidget);
      expect(find.textContaining('17.44'), findsNothing);
      expect(find.text(HomeStrings.whereToGo), findsOneWidget);
    });

    test('home falls back to a short label when the name lookup fails', () async {
      final adapter = FakeHttpAdapter((o) => const FakeReply(503, {'status': false}));
      final dio = fakeDio(adapter);
      final repo = BookingRepository(locationDio: dio, pricingDio: dio, rideDio: dio, customerServiceDio: dio);
      final flow = BookingFlowNotifier(repo, locate: () async => const LatLng(17.4401, 78.3489));

      await flow.useCurrentLocationAsPickup();

      expect(flow.state.pickup?.name, HomeBookingStrings.currentLocationName);
      expect(flow.state.pickup?.label, 'Near 17.4401, 78.3489');
    });

    testWidgets('choose on map names the point under the pin and confirms it', (tester) async {
      final backend = _Backend(reverseName: 'Road No. 36');
      final flow = BookingFlowNotifier(backend.repository());
      await flow.setPickup(_place('Gachibowli', 17.44, 78.35));
      PlaceSuggestion? confirmed;
      final router = GoRouter(initialLocation: '/start', routes: [
        GoRoute(
          path: '/start',
          builder: (context, _) => Scaffold(
            body: TextButton(
              onPressed: () async =>
                  confirmed = await context.push<PlaceSuggestion>(PlaceRoutes.chooseOnMapFor(PlaceMode.drop)),
              child: const Text('open'),
            ),
          ),
        ),
        GoRoute(
            path: PlaceRoutes.chooseOnMap,
            builder: (_, __) => const ChooseOnMapScreen(mode: PlaceMode.drop, mapProvider: MapProvider.osm)),
      ]);
      await tester.pumpWidget(ProviderScope(
        overrides: _overrides(flow, backend),
        child: MaterialApp.router(theme: AppTheme.light(AppThemeStyle.railConnect), routerConfig: router),
      ));
      await tester.tap(find.text('open'));
      await tester.pumpAndSettle();

      expect(find.byKey(const ValueKey('center-pin')), findsOneWidget);
      expect(find.text('Road No. 36'), findsOneWidget);

      await tester.tap(find.byKey(const ValueKey('confirm-pin')));
      await tester.pumpAndSettle();

      expect(confirmed?.name, 'Road No. 36');
      expect(confirmed?.point, const LatLng(17.44, 78.35));
    });
  });
}
