import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/core/money/money.dart';
import 'package:rider_customerapp/features/cab_booking/domain/booking_details.dart';
import 'package:rider_customerapp/features/cab_booking/domain/json_readers.dart';
import 'package:rider_customerapp/features/cab_booking/domain/map_models.dart';

Map<String, dynamic> _oldEstimate() => {
      'vehicleType': 'CAB_ECONOMY',
      'distanceKm': 10.0,
      'durationMinutes': 25.0,
      'baseFare': 50,
      'distanceCharge': 120,
      'surgeMultiplier': 1.0,
      'minimumFare': 80,
      'total': 170,
      'quoteToken': 'q-1',
    };

void main() {
  group('FareBreakdown.fromEstimateJson', () {
    test('old response without area fields still parses, all area fields null', () {
      final fare = FareBreakdown.fromEstimateJson(_oldEstimate(), fallbackDistanceKm: 9);
      expect(fare.total.value, 170);
      expect(fare.baseFare.value, 50);
      expect(fare.perKmRate, 12);
      expect(fare.quoteToken, 'q-1');
      final a = fare.area;
      expect(a.serviceable, isNull);
      expect(a.pickupAllowed, isNull);
      expect(a.dropInsideArea, isNull);
      expect(a.cityCode, isNull);
      expect(a.zonePickupFee, isNull);
      expect(a.longPickupFeeMax, isNull);
      expect(a.hasZonePickupFee, isFalse);
      expect(a.hasZoneDropFee, isFalse);
      expect(a.hasOutsideAreaFee, isFalse);
      expect(a.hasLongPickupFee, isFalse);
    });

    test('new fields are read, BigDecimal as number or string', () {
      final fare = FareBreakdown.fromEstimateJson({
        ..._oldEstimate(),
        'cityCode': 'BLR',
        'serviceable': true,
        'pickupAllowed': true,
        'dropInsideArea': false,
        'pickupZoneId': 'z1',
        'pickupZoneName': 'Airport',
        'pickupZoneType': 'AIRPORT',
        'dropZoneId': 'z2',
        'dropZoneName': 'City Mall',
        'dropZoneType': 'MALL',
        'zonePickupFee': '75.00',
        'zoneDropFee': 20,
        'outsideAreaKm': 3.25,
        'outsideAreaFee': '48.75',
        'longPickupFeeMax': 60,
        'fareConfigCityCode': 'BLR',
      }, fallbackDistanceKm: 9);
      final a = fare.area;
      expect(a.cityCode, 'BLR');
      expect(a.serviceable, isTrue);
      expect(a.pickupAllowed, isTrue);
      expect(a.dropInsideArea, isFalse);
      expect(a.pickupZoneId, 'z1');
      expect(a.pickupZoneName, 'Airport');
      expect(a.pickupZoneType, 'AIRPORT');
      expect(a.dropZoneId, 'z2');
      expect(a.dropZoneName, 'City Mall');
      expect(a.dropZoneType, 'MALL');
      expect(a.zonePickupFee?.value, 75);
      expect(a.zoneDropFee?.value, 20);
      expect(a.outsideAreaKm, 3.25);
      expect(a.outsideAreaFee?.value, 48.75);
      expect(a.longPickupFeeMax?.value, 60);
      expect(a.fareConfigCityCode, 'BLR');
      expect(a.hasZonePickupFee, isTrue);
      expect(a.hasZoneDropFee, isTrue);
      expect(a.hasOutsideAreaFee, isTrue);
      expect(a.hasLongPickupFee, isTrue);
    });

    test('zero fees are not "has" fees', () {
      final a = FareBreakdown.fromEstimateJson({
        ..._oldEstimate(),
        'zonePickupFee': 0,
        'zoneDropFee': 0,
        'outsideAreaFee': 0,
        'longPickupFeeMax': 0,
      }, fallbackDistanceKm: 9).area;
      expect(a.hasZonePickupFee, isFalse);
      expect(a.hasZoneDropFee, isFalse);
      expect(a.hasOutsideAreaFee, isFalse);
      expect(a.hasLongPickupFee, isFalse);
    });

    test('missing distance falls back to the routed distance', () {
      final json = _oldEstimate()..remove('distanceKm');
      final fare = FareBreakdown.fromEstimateJson(json, fallbackDistanceKm: 8);
      expect(fare.distanceKm, 8);
      expect(fare.perKmRate, 15);
    });

    test('zero distance gives a zero per-km rate', () {
      final fare = FareBreakdown.fromEstimateJson(
          {..._oldEstimate(), 'distanceKm': 0}, fallbackDistanceKm: 0);
      expect(fare.perKmRate, 0);
    });

    test('amounts in the {code, value} shape are read', () {
      final fare = FareBreakdown.fromEstimateJson({
        ..._oldEstimate(),
        'baseFare': {'code': 'INR', 'value': 50},
        'distanceCharge': {'code': 'INR', 'value': 120.0},
        'minimumFare': {'code': 'INR', 'value': 80},
        'total': {'code': 'INR', 'value': 170.0},
        'zonePickupFee': {'code': 'INR', 'value': 75.0},
      }, fallbackDistanceKm: 9);
      expect(fare.total, const Money('INR', 170));
      expect(fare.baseFare.value, 50);
      expect(fare.perKmRate, 12);
      expect(fare.area.zonePickupFee, const Money('INR', 75));
    });

    test('missing total is rejected', () {
      final json = _oldEstimate()..remove('total');
      expect(() => FareBreakdown.fromEstimateJson(json, fallbackDistanceKm: 1),
          throwsFormatException);
    });
  });

  test('FareBreakdown.fromJson also reads area fields', () {
    final fare = FareBreakdown.fromJson({..._oldEstimate(), 'serviceable': false});
    expect(fare.total.value, 170);
    expect(fare.area.serviceable, isFalse);
  });

  group('BookingDetails new ride fields', () {
    test('cityCode and longPickupFee are read', () {
      final b = BookingDetails.fromJson({
        'id': 'r1',
        'status': 'DRIVER_ASSIGNED',
        'cityCode': 'HYD',
        'longPickupFee': '35.00',
        'estimatedFare': 235,
      });
      expect(b.cityCode, 'HYD');
      expect(b.longPickupFee, Money('INR', 35));
      expect(b.hasLongPickupFee, isTrue);
      expect(b.fareAmount, Money('INR', 235));
    });

    test('absent on older rides', () {
      final b = BookingDetails.fromJson({'id': 'r1', 'status': 'CREATED'});
      expect(b.cityCode, isNull);
      expect(b.longPickupFee, isNull);
      expect(b.hasLongPickupFee, isFalse);
    });

    test('amounts in the {code, value} shape are read', () {
      final b = BookingDetails.fromJson({
        'id': 'r1',
        'status': 'PAYMENT_PENDING',
        'estimatedFare': {'code': 'INR', 'value': 235.0},
        'finalFare': {'code': 'INR', 'value': 250.5},
        'longPickupFee': {'code': 'INR', 'value': 35},
        'waitingCharge': {'code': 'INR', 'value': 4},
      });
      expect(b.fareAmount, const Money('INR', 235));
      expect(b.totalAmount, const Money('INR', 250.5));
      expect(b.longPickupFee?.value, 35);
      expect(b.hasWaitingCharge, isTrue);
    });

    test('zero fee is not shown', () {
      final b = BookingDetails.fromJson({'id': 'r1', 'status': 'CREATED', 'longPickupFee': 0});
      expect(b.hasLongPickupFee, isFalse);
    });
  });

  group('json readers', () {
    test('readDouble', () {
      expect(readDouble(3), 3.0);
      expect(readDouble(' 2.5 '), 2.5);
      expect(readDouble('x'), isNull);
      expect(readDouble(null), isNull);
      expect(readDouble(true), isNull);
    });

    test('readMoney and readAmount take the object or the legacy shape', () {
      expect(readMoney({'code': 'USD', 'value': 12.5}), const Money('USD', 12.5));
      expect(readMoney('40.00'), const Money('INR', 40));
      expect(readMoney(null), isNull);
      expect(readAmount({'code': 'INR', 'value': 2}), 2.0);
      expect(readAmount(3), 3.0);
      expect(readAmount('x'), isNull);
    });

    test('readBool', () {
      expect(readBool(true), isTrue);
      expect(readBool(false), isFalse);
      expect(readBool('TRUE'), isTrue);
      expect(readBool('false'), isFalse);
      expect(readBool('maybe'), isNull);
      expect(readBool(null), isNull);
      expect(readBool(1), isNull);
    });

    test('readString', () {
      expect(readString('a'), 'a');
      expect(readString('  '), isNull);
      expect(readString(null), isNull);
      expect(readString(5), '5');
    });
  });
}
