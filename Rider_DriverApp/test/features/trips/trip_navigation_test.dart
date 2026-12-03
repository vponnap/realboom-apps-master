import 'package:flutter_test/flutter_test.dart';
import 'package:latlong2/latlong.dart';
import 'package:rider_driverapp/features/trips/domain/trip_navigation.dart';

void main() {
  group('navTargetFor', () {
    test('the pickup until the customer is in the car', () {
      for (final status in ['DRIVER_ASSIGNED', 'DRIVER_ACCEPTED', 'DRIVER_ARRIVING', 'DRIVER_AT_PICKUP']) {
        expect(navTargetFor(status), NavTarget.pickup, reason: status);
      }
    });

    test('the drop once the trip has started', () {
      expect(navTargetFor('RIDE_STARTED'), NavTarget.drop);
      expect(navTargetFor('EARLY_DROP_REQUESTED'), NavTarget.drop);
    });

    test('nothing for finished, cancelled or unknown rides', () {
      for (final status in ['RIDE_COMPLETED', 'PAYMENT_PENDING', 'CLOSED', 'CANCELLED', 'SEARCHING', '', null]) {
        expect(navTargetFor(status), isNull, reason: '$status');
      }
    });
  });

  group('directions', () {
    const driver = LatLng(12.97, 77.59);
    const pickup = LatLng(12.93, 77.62);

    test('Google Maps directions from the driver to the target, driving', () {
      final uri = directionsUri(origin: driver, destination: pickup);

      expect(uri.host, 'www.google.com');
      expect(uri.path, '/maps/dir/');
      expect(uri.queryParameters, {
        'api': '1',
        'origin': '12.97,77.59',
        'destination': '12.93,77.62',
        'travelmode': 'driving',
      });
    });

    test('without a GPS fix the origin is left to the Maps app', () {
      expect(directionsUri(destination: pickup).queryParameters.containsKey('origin'), isFalse);
    });

    test('opens the directions link when it can', () async {
      final opened = <Uri>[];
      final ok = await openNavigation((uri) async {
        opened.add(uri);
        return true;
      }, origin: driver, destination: pickup);

      expect(ok, isTrue);
      expect(opened.single.host, 'www.google.com');
    });

    test('falls back to a geo: link when the directions link cannot be opened', () async {
      final opened = <Uri>[];
      final ok = await openNavigation((uri) async {
        opened.add(uri);
        return uri.scheme == 'geo';
      }, origin: driver, destination: pickup);

      expect(ok, isTrue);
      expect(opened.map((u) => u.scheme), ['https', 'geo']);
      expect(opened.last.toString(), 'geo:12.93,77.62?q=12.93,77.62');
    });

    test('answers false when nothing can open either link', () async {
      expect(await openNavigation((_) async => false, destination: pickup), isFalse);
    });
  });
}
