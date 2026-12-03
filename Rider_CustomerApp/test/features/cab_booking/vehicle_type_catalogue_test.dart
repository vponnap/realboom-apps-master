import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:latlong2/latlong.dart';
import 'package:rider_customerapp/core/constants/app_constants.dart';
import 'package:rider_customerapp/core/map/map_provider.dart';
import 'package:rider_customerapp/core/theme/app_theme.dart';
import 'package:rider_customerapp/features/cab_booking/data/booking_repository.dart';
import 'package:rider_customerapp/features/cab_booking/data/vehicle_type_repository.dart';
import 'package:rider_customerapp/features/cab_booking/domain/map_models.dart';
import 'package:rider_customerapp/features/cab_booking/domain/vehicle_type_info.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/screens/vehicle_screen.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/widgets/vehicle_type_widgets.dart';
import 'package:rider_customerapp/features/cab_booking/providers/booking_flow_provider.dart';
import 'package:rider_customerapp/features/cab_booking/vehicle_type_constants.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../wallet_credits/fake_http_adapter.dart';

Map<String, Object?> _catalogue(List<Map<String, Object?>> types) => {'success': true, 'responseObject': types};

Map<String, Object?> _type(String code, String name, int seats, int order, {bool ac = false}) =>
    {'code': code, 'name': name, 'category': 'FOUR_WHEELER', 'passengerCapacity': seats, 'airConditioned': ac, 'icon': 'cab', 'sortOrder': order};

PlaceSuggestion _place(String name, double lat, double lng) =>
    PlaceSuggestion(name: name, label: '$name, Hyderabad', point: LatLng(lat, lng));

void main() {
  setUp(() => SharedPreferences.setMockInitialValues({}));

  group('VehicleTypeInfo', () {
    test('reads the public catalogue entry and skips one without a code', () {
      final info = VehicleTypeInfo.tryFromJson({
        'code': ' cab_xl ',
        'name': '',
        'passengerCapacity': 6,
        'airConditioned': true,
        'sortOrder': 80,
        'description': 'Room for six',
      })!;
      expect(info.code, 'CAB_XL');
      expect(info.name, 'CAB_XL');
      expect(info.passengerCapacity, 6);
      expect(info.airConditioned, isTrue);
      expect(info.description, 'Room for six');
      expect(VehicleTypeInfo.tryFromJson({'name': 'x'}), isNull);
      expect(VehicleTypeInfo.tryFromJson('BIKE'), isNull);
      expect(VehicleTypeInfo.tryFromJson({'code': 'BIKE', 'passengerCapacity': -2})!.passengerCapacity, 0);
      expect(VehicleTypeInfo.tryFromJson(info.toJson()), info);
      expect(info.hashCode, VehicleTypeInfo.tryFromJson(info.toJson())!.hashCode);
    });

    test('the seat text reads "1 seat" and "4 seats"', () {
      expect(VehicleTypeStrings.seats(1), '1 seat');
      expect(VehicleTypeStrings.seats(4), '4 seats');
      expect(VehicleTypeStrings.seats(0), '');
      expect(VehicleTypeStrings.upToPassengers(1), 'Up to 1 passenger');
      expect(VehicleTypeStrings.upToPassengers(6), 'Up to 6 passengers');
    });

    test('the built-in list is the old constants with their seats', () {
      expect(VehicleTypeCatalogConfig.fallback.map((t) => t.code), kVehicleTypes);
      expect(VehicleTypeCatalogConfig.fallback.first.passengerCapacity, 1);
    });
  });

  group('VehicleTypeRepository', () {
    late FakeReply reply;
    late FakeHttpAdapter adapter;
    late DateTime now;

    VehicleTypeRepository repository() =>
        VehicleTypeRepository(dio: fakeDio(adapter), now: () => now);

    setUp(() {
      now = DateTime(2026, 11, 10, 10);
      reply = FakeReply(200, _catalogue([_type('CAB_ECONOMY', 'Cab Economy', 4, 40), _type('BIKE', 'Bike', 1, 10)]));
      adapter = FakeHttpAdapter((_) => reply);
    });

    test('reads the organization catalogue in display order and keeps it on the device', () async {
      final types = await repository().load();

      expect(types.map((t) => t.code), ['BIKE', 'CAB_ECONOMY']);
      expect(adapter.requests.single.path, endsWith('/v1/config/public/vehicle-types'));
      final prefs = await SharedPreferences.getInstance();
      expect(jsonDecode(prefs.getString(VehicleTypeCatalogConfig.prefsKey)!), hasLength(2));
    });

    test('reuses the list while fresh and asks again afterwards', () async {
      final repo = repository();
      await repo.load();
      now = now.add(const Duration(minutes: 4));
      await repo.load();
      expect(adapter.requests, hasLength(1));

      now = now.add(const Duration(minutes: 2));
      reply = FakeReply(200, _catalogue([_type('AUTO', 'Auto', 3, 30)]));
      expect((await repo.load()).map((t) => t.code), ['AUTO']);
      expect(adapter.requests, hasLength(2));
    });

    test('Config down: the last list in memory, else the one on the device, else the built-in list', () async {
      final repo = repository();
      await repo.load();
      reply = const FakeReply(503, {'success': false});
      now = now.add(const Duration(hours: 1));
      expect((await repo.load()).map((t) => t.code), ['BIKE', 'CAB_ECONOMY']);

      final fresh = repository();
      expect((await fresh.load()).map((t) => t.code), ['BIKE', 'CAB_ECONOMY']);

      SharedPreferences.setMockInitialValues({});
      expect((await repository().load()).map((t) => t.code), kVehicleTypes);
    });

    test('a reply that is not a list counts as Config down', () async {
      reply = const FakeReply(200, {'responseObject': 'nope'});
      expect((await repository().load()).map((t) => t.code), kVehicleTypes);
    });

    test('a damaged copy on the device is ignored', () async {
      SharedPreferences.setMockInitialValues({VehicleTypeCatalogConfig.prefsKey: '{not json'});
      reply = const FakeReply(500, {});
      expect((await repository().load()).map((t) => t.code), kVehicleTypes);
    });
  });

  group('fares for the catalogue', () {
    test('every catalogue type is priced; one Pricing has no fare for is hidden, one that failed stays listed', () async {
      final configAdapter = FakeHttpAdapter((_) => FakeReply(200, _catalogue([
            _type('BIKE', 'Bike', 1, 10),
            _type('CAB_XL', 'Cab XL', 6, 80),
            _type('AUTO', 'Auto', 3, 30),
          ])));
      final pricingAdapter = FakeHttpAdapter((o) {
        final type = (o.data as Map)['vehicleType'];
        if (type == 'CAB_XL') return const FakeReply(400, {'status': false, 'errorMsg': 'Unknown vehicle type: CAB_XL'});
        if (type == 'AUTO') return const FakeReply(503, {'status': false});
        return FakeReply(200, {'status': true, 'object': {'vehicleType': type, 'distanceKm': 4.9, 'total': 55}});
      });
      final repository = BookingRepository(
        locationDio: Dio(),
        pricingDio: fakeDio(pricingAdapter),
        rideDio: Dio(),
        customerServiceDio: Dio(),
        vehicleTypes: VehicleTypeRepository(dio: fakeDio(configAdapter)),
      );

      final quote = await repository.calculateFares(
          RoutePlan.fromJson({'distanceKm': 4.9, 'durationMinutes': 14.0, 'geometry': <Object>[]}));

      expect(pricingAdapter.requests.map((r) => (r.data as Map)['vehicleType']), unorderedEquals(['BIKE', 'AUTO', 'CAB_XL']));
      expect(quote.fares, {'BIKE': 55.0});
      expect(quote.offered.map((t) => t.code), ['BIKE', 'AUTO']);
    });

    test('without a catalogue the built-in types are priced', () async {
      final pricingAdapter = FakeHttpAdapter((o) => FakeReply(200, {
            'status': true,
            'object': {'vehicleType': (o.data as Map)['vehicleType'], 'distanceKm': 2.0, 'total': 40}
          }));
      final repository = BookingRepository(
          locationDio: Dio(), pricingDio: fakeDio(pricingAdapter), rideDio: Dio(), customerServiceDio: Dio());

      final quote = await repository.calculateFares(
          RoutePlan.fromJson({'distanceKm': 2.0, 'durationMinutes': 6.0, 'geometry': <Object>[]}));

      expect(quote.fares.keys, kVehicleTypes);
      expect(quote.offered.map((t) => t.code), kVehicleTypes);
    });

    test('the options follow the offered list, else the built-in one', () {
      const offered = [VehicleTypeInfo(code: 'CAB_XL', name: 'Cab XL', passengerCapacity: 6)];
      final options = vehicleOptions({'CAB_XL': 300}, offered);
      expect(options.single.type, 'CAB_XL');
      expect(options.single.info.passengerCapacity, 6);
      expect(vehicleOptions({}).map((o) => o.type), kVehicleTypes);
    });
  });

  group('vehicle cards', () {
    Future<BookingFlowNotifier> pumpScreen(WidgetTester tester) async {
      tester.view.physicalSize = const Size(1080, 2400);
      tester.view.devicePixelRatio = 1.5;
      addTearDown(tester.view.reset);
      final flow = BookingFlowNotifier(_CatalogueRepository());
      await flow.setPickup(_place('Gachibowli', 17.44, 78.35));
      await flow.setDrop(_place('Hitech City', 17.44, 78.38));
      await tester.pumpWidget(ProviderScope(
        overrides: [bookingFlowProvider.overrideWith((ref) => flow)],
        child: MaterialApp(
          theme: AppTheme.light(AppThemeStyle.railConnect),
          home: const VehicleScreen(mapProvider: MapProvider.osm),
        ),
      ));
      await tester.pumpAndSettle();
      return flow;
    }

    testWidgets('each card shows its seats and the catalogue name; a type without a fare is not listed', (tester) async {
      await pumpScreen(tester);

      expect(find.byKey(const ValueKey('vehicle-BIKE')), findsOneWidget);
      expect(find.byKey(const ValueKey('vehicle-CAB_XL')), findsOneWidget);
      expect(find.byKey(const ValueKey('vehicle-SCOOTY')), findsNothing);
      expect(find.text('Cab XL'), findsOneWidget);
      expect(find.text('1 seat'), findsOneWidget);
      expect(find.text('6 seats'), findsOneWidget);
      expect(find.byIcon(Icons.person_rounded), findsNWidgets(2));
    });

    testWidgets('the info button and a second tap on the chosen ride open its details', (tester) async {
      await pumpScreen(tester);

      await tester.tap(find.byKey(const ValueKey('vehicle-info-CAB_XL')));
      await tester.pumpAndSettle();
      expect(find.byType(VehicleDetailsSheet), findsOneWidget);
      expect(find.text('${VehicleTypeStrings.capacityHeading}: Up to 6 passengers'), findsOneWidget);
      expect(find.text(VehicleTypeStrings.airConditioned), findsOneWidget);
      expect(find.text('Room for six'), findsOneWidget);
      await tester.tap(find.text(VehicleTypeStrings.close));
      await tester.pumpAndSettle();
      expect(find.byType(VehicleDetailsSheet), findsNothing);

      // BIKE is the cheapest, so it is pre-selected: one tap on it shows its details, CAB_XL is chosen by one tap.
      await tester.tap(find.byKey(const ValueKey('vehicle-BIKE')));
      await tester.pumpAndSettle();
      expect(find.byKey(const ValueKey('vehicle-details-BIKE')), findsOneWidget);
      expect(find.text(VehicleTypeStrings.airConditioned), findsNothing);
      await tester.tap(find.text(VehicleTypeStrings.close));
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const ValueKey('vehicle-CAB_XL')));
      await tester.pumpAndSettle();
      expect(find.byType(VehicleDetailsSheet), findsNothing);
    });
  });
}

/// Answers the trip from memory: two priced catalogue types (SCOOTY had no fare, so it is not offered).
class _CatalogueRepository extends BookingRepository {
  _CatalogueRepository() : super(locationDio: Dio(), pricingDio: Dio(), rideDio: Dio(), customerServiceDio: Dio());

  @override
  Future<PlaceSuggestion> reverseGeocode(LatLng point) async =>
      PlaceSuggestion(name: 'Here', label: 'Here, Hyderabad', point: point);

  @override
  Future<List<PlaceSuggestion>> searchPlaces(String query, {LatLng? near}) async => const [];

  @override
  Future<RoutePlan> route(LatLng pickup, LatLng drop) async =>
      RoutePlan.fromJson({'distanceKm': 4.0, 'durationMinutes': 12.0, 'geometry': <Object>[]});

  @override
  Future<FareQuote> calculateFares(RoutePlan route,
      {String? promoCode, String? userId, LatLng? pickup, LatLng? drop}) async {
    final bike = FareBreakdown.fromEstimateJson({'vehicleType': 'BIKE', 'total': 40}, fallbackDistanceKm: 4);
    final xl = FareBreakdown.fromEstimateJson({'vehicleType': 'CAB_XL', 'total': 300}, fallbackDistanceKm: 4);
    return (
      fares: {'BIKE': 40.0, 'CAB_XL': 300.0},
      breakdowns: {'BIKE': bike, 'CAB_XL': xl},
      offered: const [
        VehicleTypeInfo(code: 'BIKE', name: 'Bike', passengerCapacity: 1, sortOrder: 10),
        VehicleTypeInfo(
            code: 'CAB_XL', name: 'Cab XL', passengerCapacity: 6, airConditioned: true, sortOrder: 80,
            description: 'Room for six'),
      ],
    );
  }

  @override
  Future<List<NearbyVehicle>> fetchNearbyVehicles(LatLng pickup, {String? vehicleType}) async => const [];

  @override
  Future<List<Map<String, dynamic>>> fetchSavedPlaces(String userId) async => const [];
}
