import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/features/dashboard/domain/ride_offer_window.dart';
import 'package:rider_driverapp/features/dashboard/presentation/ride_offer_strings.dart';
import 'package:rider_driverapp/features/trips/domain/ride_request.dart';

void main() {
  final received = DateTime.utc(2026, 11, 8, 10);

  test('without a server window the offer closes 20 s after it arrived', () {
    expect(RideOfferWindow.closesAt(const RideRequest(rideId: 'r1'), received),
        received.add(const Duration(seconds: 20)));
  });

  test('the server expiry wins when the phone clock agrees with it', () {
    final ride = RideRequest(rideId: 'r1', offerTtlSeconds: 20, offerExpiresAt: received.add(const Duration(seconds: 12)));
    expect(RideOfferWindow.closesAt(ride, received), received.add(const Duration(seconds: 12)));
  });

  test('a phone clock far off the server falls back to the time-to-live from arrival', () {
    final past = RideRequest(rideId: 'r1', offerTtlSeconds: 15, offerExpiresAt: received.subtract(const Duration(minutes: 2)));
    final future = RideRequest(rideId: 'r1', offerTtlSeconds: 15, offerExpiresAt: received.add(const Duration(minutes: 5)));
    expect(RideOfferWindow.closesAt(past, received), received.add(const Duration(seconds: 15)));
    expect(RideOfferWindow.closesAt(future, received), received.add(const Duration(seconds: 15)));
  });

  test('stamping fixes the closing instant and the time-to-live on the offer', () {
    final stamped = RideOfferWindow.stamp(const RideRequest(rideId: 'r1', offerTtlSeconds: 0), received);
    expect(stamped.offerTtlSeconds, 20);
    expect(stamped.offerExpiresAt, received.add(const Duration(seconds: 20)));
    expect(stamped.rideId, 'r1');
  });

  test('seconds left round up and never go negative', () {
    final closes = received.add(const Duration(seconds: 20));
    expect(RideOfferWindow.secondsLeft(closes, received), 20);
    expect(RideOfferWindow.secondsLeft(closes, received.add(const Duration(milliseconds: 19100))), 1);
    expect(RideOfferWindow.secondsLeft(closes, received.add(const Duration(seconds: 25))), 0);
  });

  test('the live offer and the pending-offer answer carry the window', () {
    final ride = RideRequest.fromJson({
      'id': 'r1',
      'offerTtlSeconds': 20,
      'expiresAt': '2026-11-08T10:00:20Z',
    });
    expect(ride.offerTtlSeconds, 20);
    expect(ride.offerExpiresAt, DateTime.utc(2026, 11, 8, 10, 0, 20));
    expect(RideRequest.fromJson({'id': 'r2'}).offerExpiresAt, isNull);
  });

  test('a withdrawn offer says why without blaming the customer for a search that ended', () {
    expect(RideOfferStrings.withdrawnBody('NO_DRIVER'), RideOfferStrings.noLongerAvailableBody);
    expect(RideOfferStrings.withdrawnBody('CANCELLED'), RideOfferStrings.cancelledBody);
    expect(RideOfferStrings.withdrawnBody(null), RideOfferStrings.cancelledBody);
    expect(RideOfferStrings.withdrawnBody('Changed plans'), '${RideOfferStrings.cancelledBody} Reason: Changed plans');
  });
}
