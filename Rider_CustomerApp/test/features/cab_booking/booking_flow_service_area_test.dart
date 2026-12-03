import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:latlong2/latlong.dart';
import 'package:rider_customerapp/features/cab_booking/cab_booking_constants.dart';
import 'package:rider_customerapp/features/cab_booking/data/booking_repository.dart';
import 'package:rider_customerapp/features/cab_booking/data/ride_area_error_mapper.dart';
import 'package:rider_customerapp/features/cab_booking/domain/booking_details.dart';
import 'package:rider_customerapp/features/cab_booking/domain/map_models.dart';
import 'package:rider_customerapp/features/cab_booking/domain/service_area.dart';
import 'package:rider_customerapp/features/cab_booking/providers/booking_flow_provider.dart';

import '../wallet_credits/fake_http_adapter.dart';

const _pickup =
    PlaceSuggestion(name: 'Home', label: 'Home', point: LatLng(12.97, 77.59));
const _drop = PlaceSuggestion(
    name: 'Office', label: 'Office', point: LatLng(12.93, 77.62));

Map<String, Object?> _envelope(Object? object) =>
    {'status': true, 'object': object};

/// Answers the booking calls: route, one estimate per vehicle type (merged
/// with [areaFields]), nearby drivers, and ride creation ([rideReply]).
class _Backend {
  _Backend({this.areaFields = const {}, this.rideReply});

  final Map<String, Object?> areaFields;
  final FakeReply? rideReply;
  late final FakeHttpAdapter adapter = FakeHttpAdapter(_handle);

  List<RequestOptions> get estimateRequests => adapter.requests
      .where((r) => r.path.endsWith('/pricing/estimate'))
      .toList();

  List<RequestOptions> get rideRequests =>
      adapter.requests.where((r) => r.path.endsWith('/ride/rides')).toList();

  FakeReply _handle(RequestOptions o) {
    if (o.path.endsWith('/location/route')) {
      return FakeReply(
          200,
          _envelope(
              {'distanceKm': 10.0, 'durationMinutes': 20.0, 'geometry': []}));
    }
    if (o.path.endsWith('/pricing/estimate')) {
      final type = (o.data as Map)['vehicleType'];
      return FakeReply(
          200,
          _envelope({
            'vehicleType': type,
            'distanceKm': 10.0,
            'baseFare': 40,
            'distanceCharge': 100,
            'surgeMultiplier': 1.0,
            'minimumFare': 60,
            'total': 140,
            ...areaFields,
          }));
    }
    if (o.path.endsWith('/drivers/nearby')) {
      return FakeReply(200, _envelope(<Object>[]));
    }
    if (o.path.endsWith('/ride/rides')) {
      return rideReply ?? FakeReply(200, _envelope({'id': 'ride-1'}));
    }
    return const FakeReply(404, {'status': false});
  }

  BookingRepository repository() {
    final dio = fakeDio(adapter);
    return BookingRepository(
      locationDio: dio,
      pricingDio: dio,
      rideDio: dio,
      customerServiceDio: dio,
    );
  }
}

Future<BookingFlowNotifier> _flowWith(_Backend backend) async {
  final notifier = BookingFlowNotifier(backend.repository());
  await notifier.setPickup(_pickup);
  await notifier.setDrop(_drop);
  notifier.selectVehicle('CAB_ECONOMY');
  return notifier;
}

FakeReply _refusal(String code) => FakeReply(422, {
      'status': false,
      'object': null,
      'errorCode': code,
      'errorMsg': 'refused',
    });

void main() {
  group('estimate request', () {
    test('sends pickup and drop so Pricing can locate the city', () async {
      final backend = _Backend();
      await _flowWith(backend);
      final body = backend.estimateRequests.last.data as Map;
      expect(body['pickupLat'], 12.97);
      expect(body['pickupLng'], 77.59);
      expect(body['dropLat'], 12.93);
      expect(body['dropLng'], 77.62);
    });

    test('calculateFares without points sends no coordinates (old behaviour)',
        () async {
      final backend = _Backend();
      await backend.repository().calculateFares(
          const RoutePlan(distanceKm: 5, durationMinutes: 10, geometry: []));
      final body = backend.estimateRequests.first.data as Map;
      expect(body.containsKey('pickupLat'), isFalse);
      expect(body.containsKey('dropLat'), isFalse);
    });
  });

  group('state from the estimate', () {
    test('serviceable null (old backend) does not block', () async {
      final flow = await _flowWith(_Backend());
      expect(flow.state.fares, isNotEmpty);
      expect(flow.state.serviceAreaIssue, isNull);
      expect(flow.state.canBook, isTrue);
    });

    test('serviceable true does not block', () async {
      final flow = await _flowWith(
          _Backend(areaFields: {'serviceable': true, 'pickupAllowed': true}));
      expect(flow.state.canBook, isTrue);
    });

    test('serviceable false blocks booking with notServiceable', () async {
      final flow =
          await _flowWith(_Backend(areaFields: {'serviceable': false}));
      expect(flow.state.serviceAreaIssue, ServiceAreaIssue.notServiceable);
      expect(flow.state.canBook, isFalse);
    });

    test('notServiceable wins over a restricted pickup', () async {
      final flow = await _flowWith(_Backend(
          areaFields: {'serviceable': false, 'pickupAllowed': false}));
      expect(flow.state.serviceAreaIssue, ServiceAreaIssue.notServiceable);
    });

    test('pickupAllowed false blocks booking with pickupRestricted', () async {
      final flow = await _flowWith(
          _Backend(areaFields: {'serviceable': true, 'pickupAllowed': false}));
      expect(flow.state.serviceAreaIssue, ServiceAreaIssue.pickupRestricted);
      expect(flow.state.canBook, isFalse);
    });

    test('drop outside the area with a fee does not block; fee is on the estimate',
        () async {
      final flow = await _flowWith(_Backend(areaFields: {
        'serviceable': true,
        'dropInsideArea': false,
        'outsideAreaFee': 45,
      }));
      expect(flow.state.canBook, isTrue);
      expect(flow.state.selectedBreakdown?.area.outsideAreaFee?.value, 45);
    });

    test('drop outside the area without a fee does not block before booking',
        () async {
      final flow = await _flowWith(_Backend(
          areaFields: {'serviceable': true, 'dropInsideArea': false}));
      expect(flow.state.canBook, isTrue);
    });

    test('requestRide refuses locally while an issue stands, no ride call sent',
        () async {
      final backend = _Backend(areaFields: {'serviceable': false});
      final flow = await _flowWith(backend);
      await expectLater(flow.requestRide('u1'), throwsStateError);
      expect(backend.rideRequests, isEmpty);
    });
  });

  group('422 refusals from ride creation', () {
    const cases = {
      RideAreaErrorCodes.notServiceable: ServiceAreaIssue.notServiceable,
      RideAreaErrorCodes.dropOutsideArea: ServiceAreaIssue.dropOutsideArea,
      RideAreaErrorCodes.pickupRestricted: ServiceAreaIssue.pickupRestricted,
      RideAreaErrorCodes.areaNotServed: ServiceAreaIssue.notServiceable,
    };
    for (final entry in cases.entries) {
      test('${entry.key} becomes ${entry.value.name} and blocks booking',
          () async {
        final backend = _Backend(rideReply: _refusal(entry.key));
        final flow = await _flowWith(backend);
        await expectLater(
            flow.requestRide('u1'), throwsA(isA<DioException>()));
        expect(backend.rideRequests, hasLength(1));
        expect(flow.state.bookingRefusal, entry.value);
        expect(flow.state.serviceAreaIssue, entry.value);
        expect(flow.state.canBook, isFalse);
        expect(flow.state.error, isNull,
            reason: 'shown as the area notice, not as a raw error');
        expect(flow.state.isLoading, isFalse);
      });
    }

    test('changing the drop clears the refusal', () async {
      final backend =
          _Backend(rideReply: _refusal(RideAreaErrorCodes.dropOutsideArea));
      final flow = await _flowWith(backend);
      await expectLater(flow.requestRide('u1'), throwsA(isA<DioException>()));
      await flow.setDrop(_pickup);
      expect(flow.state.bookingRefusal, isNull);
      expect(flow.state.canBook, isTrue);
    });

    test('changing the pickup clears the refusal', () async {
      final backend =
          _Backend(rideReply: _refusal(RideAreaErrorCodes.notServiceable));
      final flow = await _flowWith(backend);
      await expectLater(flow.requestRide('u1'), throwsA(isA<DioException>()));
      await flow.setPickup(_drop);
      expect(flow.state.bookingRefusal, isNull);
    });

    test('an area no franchise serves keeps its place for "Ask for service here"', () async {
      final backend = _Backend(
          rideReply: const FakeReply(422, {
        'status': false,
        'errorCode': RideAreaErrorCodes.areaNotServed,
        'errorMsg': 'Rides are not offered in this area yet.',
        'object': {
          'locationId': 'loc-vjw',
          'applicationCode': 'BESTRIDE_RIDER_APP',
          'cityCode': 'VJW',
        },
      }));
      final flow = await _flowWith(backend);
      await expectLater(flow.requestRide('u1'), throwsA(isA<DioException>()));

      expect(flow.state.serviceAreaIssue, ServiceAreaIssue.notServiceable);
      expect(
          flow.state.areaServiceRequest,
          const AreaServiceRequest(
              locationId: 'loc-vjw', applicationCode: 'BESTRIDE_RIDER_APP'));

      await flow.setPickup(_drop);
      expect(flow.state.areaServiceRequest, isNull,
          reason: 'cleared with the refusal when the pickup changes');
    });

    test('another refusal carries no place to ask for', () async {
      final backend =
          _Backend(rideReply: _refusal(RideAreaErrorCodes.notServiceable));
      final flow = await _flowWith(backend);
      await expectLater(flow.requestRide('u1'), throwsA(isA<DioException>()));
      expect(flow.state.areaServiceRequest, isNull);
    });

    test('another failure keeps the existing error handling', () async {
      final backend = _Backend(
          rideReply: const FakeReply(
              409, {'status': false, 'errorMsg': 'A ride is already in progress'}));
      final flow = await _flowWith(backend);
      await expectLater(flow.requestRide('u1'), throwsA(isA<DioException>()));
      expect(flow.state.bookingRefusal, isNull);
      expect(flow.state.error, isNotNull);
      expect(flow.state.canBook, isTrue);
    });

    test('success still returns the ride id', () async {
      final flow = await _flowWith(_Backend());
      expect(await flow.requestRide('u1'), 'ride-1');
    });
  });

  group('serviceAreaIssueFromError', () {
    DioException err(int status, Object? data) {
      final req = RequestOptions(path: '/v1/ride/rides');
      return DioException(
        requestOptions: req,
        type: DioExceptionType.badResponse,
        response: Response(requestOptions: req, statusCode: status, data: data),
      );
    }

    test('reads the code from the code / error fields', () {
      expect(
          serviceAreaIssueFromError(
              err(422, {'code': RideAreaErrorCodes.pickupRestricted})),
          ServiceAreaIssue.pickupRestricted);
      expect(
          serviceAreaIssueFromError(
              err(422, {'error': RideAreaErrorCodes.notServiceable})),
          ServiceAreaIssue.notServiceable);
    });

    test('areaServiceRequestFromError reads the place only from an area-not-served refusal', () {
      const place = {'locationId': ' loc-1 ', 'applicationCode': 'APP'};
      expect(
          areaServiceRequestFromError(err(422, {
            'errorCode': RideAreaErrorCodes.areaNotServed,
            'object': place,
          })),
          const AreaServiceRequest(locationId: 'loc-1', applicationCode: 'APP'));
      expect(
          areaServiceRequestFromError(err(422, {
            'errorCode': RideAreaErrorCodes.notServiceable,
            'object': place,
          })),
          isNull);
      expect(
          areaServiceRequestFromError(err(422, {
            'errorCode': RideAreaErrorCodes.areaNotServed,
            'object': {'locationId': null, 'applicationCode': 'APP'},
          })),
          isNull,
          reason: 'a city not linked to a place offers no vote');
      expect(
          areaServiceRequestFromError(err(422, {
            'errorCode': RideAreaErrorCodes.areaNotServed,
            'object': null,
          })),
          isNull);
      expect(
          areaServiceRequestFromError(err(400, {
            'errorCode': RideAreaErrorCodes.areaNotServed,
            'object': place,
          })),
          isNull);
      expect(areaServiceRequestFromError(StateError('x')), isNull);
    });

    test('reads the code embedded in errorMsg or message', () {
      expect(
          serviceAreaIssueFromError(err(422,
              {'errorMsg': 'RIDE_DROP_OUTSIDE_AREA: drop is outside the area'})),
          ServiceAreaIssue.dropOutsideArea);
      expect(
          serviceAreaIssueFromError(
              err(422, {'message': RideAreaErrorCodes.notServiceable})),
          ServiceAreaIssue.notServiceable);
    });

    test('ignores other statuses, unknown codes, odd bodies and non-Dio errors',
        () {
      expect(
          serviceAreaIssueFromError(
              err(400, {'errorCode': RideAreaErrorCodes.notServiceable})),
          isNull);
      expect(
          serviceAreaIssueFromError(
              err(422, {'errorCode': 'SOMETHING_ELSE', 'errorMsg': 'x'})),
          isNull);
      expect(
          serviceAreaIssueFromError(
              err(422, RideAreaErrorCodes.notServiceable)),
          isNull);
      expect(serviceAreaIssueFromError(err(422, {'errorMsg': null})), isNull);
      expect(serviceAreaIssueFromError(StateError('x')), isNull);
      expect(
          serviceAreaIssueFromError(
              DioException(requestOptions: RequestOptions(path: '/x'))),
          isNull);
    });
  });

  group('long pickup fee on the ride', () {
    test('restore and reconcile carry it; a new ride clears it', () {
      final flow = BookingFlowNotifier(_Backend().repository());
      flow.restoreBooking(BookingDetails.fromJson(
          {'id': 'r1', 'status': 'DRIVER_ASSIGNED', 'longPickupFee': 30}));
      expect(flow.state.longPickupFee, 30);

      flow.reconcileRideStatus(BookingDetails.fromJson(
          {'id': 'r1', 'status': 'RIDE_COMPLETED', 'longPickupFee': 40}));
      expect(flow.state.longPickupFee, 40);

      // An update from an older backend (no field) keeps the known fee.
      flow.reconcileRideStatus(
          BookingDetails.fromJson({'id': 'r1', 'status': 'RIDE_COMPLETED'}));
      expect(flow.state.longPickupFee, 40);

      expect(flow.state.copyWith(clearRide: true).longPickupFee, isNull);
    });
  });
}
