import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/utils/single_flight.dart';
import 'package:rider_driverapp/core/validation/person_name.dart';

void main() {
  group('PersonNameRule (item 1)', () {
    test('rejects digits and symbols', () {
      for (final bad in ['Ravi2', '12345', 'R@vi', 'Ravi_K', '-Ravi', '.A']) {
        expect(PersonNameRule.validate(bad), PersonNameRule.invalidMessage, reason: bad);
      }
    });

    test('accepts letters of any script, spaces, dot, apostrophe and hyphen', () {
      for (final good in ['Ravi Kumar', 'A. Kumar', "O'Brien", 'O’Brien', 'Jean-Luc', 'रवि कुमार', 'முருகன்', 'ಶಿವಕುಮಾರ್', 'José']) {
        expect(PersonNameRule.validate(good), isNull, reason: good);
      }
    });

    test('length and required', () {
      expect(PersonNameRule.validate('  '), PersonNameRule.requiredMessage);
      expect(PersonNameRule.validate('', required: false), isNull);
      expect(PersonNameRule.validate('A'), PersonNameRule.lengthMessage);
      expect(PersonNameRule.validate('A' * 81), PersonNameRule.lengthMessage);
    });
  });

  group('DriverAgeRule (item 8)', () {
    final today = DateTime(2026, 11, 8);

    test('exactly 18 today is allowed, one day short is not', () {
      expect(DriverAgeRule.latestBirthDate(today), DateTime(2008, 11, 8));
      expect(DriverAgeRule.isOldEnough(DateTime(2008, 11, 8), today), isTrue);
      expect(DriverAgeRule.isOldEnough(DateTime(2008, 11, 9), today), isFalse);
    });

    test('29 February today maps to 28 February', () {
      expect(DriverAgeRule.latestBirthDate(DateTime(2028, 2, 29)), DateTime(2010, 2, 28));
    });

    test('date of birth display and ISO round trip (item 2)', () {
      expect(DriverAgeRule.display('1990-04-07'), '07-04-1990');
      expect(DriverAgeRule.display(null), isNull);
      expect(DriverAgeRule.display('nope'), isNull);
      expect(DriverAgeRule.toIso(DateTime(1990, 4, 7)), '1990-04-07');
    });
  });

  group('SingleFlight (item 6)', () {
    test('a second verify while the first is in flight does not start another request', () async {
      final flight = SingleFlight();
      var calls = 0;
      final gate = Completer<void>();
      Future<void> verify() async {
        calls++;
        await gate.future;
      }

      final first = flight.run(verify);
      final second = flight.run(verify);
      expect(flight.isRunning, isTrue);
      gate.complete();
      await Future.wait([first, second]);

      expect(calls, 1);
      expect(flight.isRunning, isFalse);
      await flight.run(() async => calls++);
      expect(calls, 2);
    });
  });
}
