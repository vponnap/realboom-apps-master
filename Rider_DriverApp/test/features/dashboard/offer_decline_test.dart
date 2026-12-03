import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/network/trip_action_outbox.dart';
import 'package:rider_driverapp/features/dashboard/data/dashboard_repository.dart';
import 'package:rider_driverapp/features/dashboard/domain/ride_request_events.dart';

import '../../support/fake_http.dart';

DashboardRepository _repo(FakeHttpAdapter dispatch) {
  final other = fakeDio(FakeHttpAdapter((_) async => (500, null)));
  return DashboardRepository(
    rideDio: other,
    dispatchDio: fakeDio(dispatch, baseUrl: 'https://gateway.example/api'),
    earningsDio: other,
    locationDio: other,
    outbox: TripActionOutbox(other),
  );
}

void main() {
  test('a declined offer is handed back to dispatch with the driver and the reason', () async {
    final dispatch = FakeHttpAdapter((_) async => (200, {'status': true}));

    await _repo(dispatch).recordRideRequestEvent(
      driverId: 'd1',
      rideId: 'r1',
      eventType: RideRequestEvents.declined,
      reason: 'Driver declined from popup',
    );

    final request = dispatch.requests.single;
    expect(request.method, 'POST');
    expect(request.path, '/v1/dispatch/offers/r1/decline');
    expect(request.data, {'driverId': 'd1', 'reason': 'Driver declined from popup'});
  });

  test('an offer whose timer ran out is declined too, so it is re-dispatched at once', () async {
    final dispatch = FakeHttpAdapter((_) async => (200, {'status': true}));

    await _repo(dispatch).recordRideRequestEvent(driverId: 'd1', rideId: 'r2', eventType: RideRequestEvents.missed);

    expect(dispatch.requests.single.path, '/v1/dispatch/offers/r2/decline');
    expect(dispatch.requests.single.data, {'driverId': 'd1'});
  });

  test('a failed decline is logged, never thrown (fire-and-forget)', () async {
    final dispatch = FakeHttpAdapter((_) async => (409, {'errorMsg': 'offer expired'}));

    await expectLater(
      _repo(dispatch).recordRideRequestEvent(driverId: 'd1', rideId: 'r1', eventType: RideRequestEvents.declined),
      completes,
    );
    expect(dispatch.requests, hasLength(1));
  });

  test('other events are not sent', () async {
    final dispatch = FakeHttpAdapter((_) async => (200, null));

    await _repo(dispatch).recordRideRequestEvent(driverId: 'd1', rideId: 'r1', eventType: 'VIEWED');

    expect(dispatch.requests, isEmpty);
  });
}
