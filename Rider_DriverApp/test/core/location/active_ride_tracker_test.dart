import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/location/active_ride_tracker.dart';

void main() {
  late DateTime now;
  late ActiveRideTracker tracker;

  setUp(() {
    now = DateTime(2026, 11, 2, 10);
    tracker = ActiveRideTracker(now: () => now);
  });

  test('unknown at start, so the task looks the ride up', () {
    expect(tracker.rideId, isNull);
    expect(tracker.needsLookup, isTrue);
  });

  test('a known active ride needs no lookup', () {
    tracker.handleMessage(ActiveRideMessages.started('r1'));

    expect(tracker.rideId, 'r1');
    expect(tracker.needsLookup, isFalse);
  });

  test('idle drivers are re-checked only once per idle window', () {
    tracker.lookupAnswered(null);
    expect(tracker.needsLookup, isFalse);

    now = now.add(const Duration(seconds: 59));
    expect(tracker.needsLookup, isFalse);

    now = now.add(const Duration(seconds: 1));
    expect(tracker.needsLookup, isTrue);
  });

  test('a lookup that finds a ride makes it the active ride', () {
    tracker.lookupAnswered('r9');

    expect(tracker.rideId, 'r9');
    expect(tracker.needsLookup, isFalse);
  });

  test('ride end from the app makes the driver idle', () {
    tracker.rideStarted('r1');
    tracker.handleMessage(ActiveRideMessages.ended('r1'));

    expect(tracker.rideId, isNull);
    expect(tracker.needsLookup, isFalse);
  });

  test('an end message for another ride is ignored', () {
    tracker.rideStarted('r2');
    tracker.handleMessage(ActiveRideMessages.ended('r1'));

    expect(tracker.rideId, 'r2');
  });

  test('a refused relay forgets the ride and looks it up again', () {
    tracker.rideStarted('r1');
    tracker.relayRejected();

    expect(tracker.rideId, isNull);
    expect(tracker.needsLookup, isTrue);
  });

  test('unknown or malformed messages change nothing', () {
    tracker.rideStarted('r1');
    tracker.handleMessage('not a map');
    tracker.handleMessage({'type': 'something.else', 'rideId': 'r5'});
    tracker.handleMessage({'type': ActiveRideMessages.rideActive});
    tracker.rideStarted('');

    expect(tracker.rideId, 'r1');
  });

  test('an empty lookup id counts as no ride', () {
    tracker.lookupAnswered('');

    expect(tracker.rideId, isNull);
    expect(tracker.needsLookup, isFalse);
  });
}
