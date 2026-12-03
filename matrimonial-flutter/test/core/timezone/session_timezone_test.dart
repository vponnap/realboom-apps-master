import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/timezone/app_timezone.dart';
import 'package:pasupu_kunkuma_matrimony/core/timezone/session_timezone.dart';

// Same file (apart from the package import) in all three Flutter apps.

void main() {
  late AppTimezone zone;

  setUp(() => zone = AppTimezone.forTest());

  group('fromResponse', () {
    test('reads a valid IANA name and trims it', () {
      expect(SessionTimezone.fromResponse({'timezone': ' Asia/Dubai '}, target: zone), 'Asia/Dubai');
    });

    test('absent, null, blank, non-string, unknown and non-map input give null', () {
      expect(SessionTimezone.fromResponse(<String, dynamic>{}, target: zone), isNull);
      expect(SessionTimezone.fromResponse({'timezone': null}, target: zone), isNull);
      expect(SessionTimezone.fromResponse({'timezone': '  '}, target: zone), isNull);
      expect(SessionTimezone.fromResponse({'timezone': 42}, target: zone), isNull);
      expect(SessionTimezone.fromResponse({'timezone': 'Mars/Olympus_Mons'}, target: zone), isNull);
      expect(SessionTimezone.fromResponse(null, target: zone), isNull);
      expect(SessionTimezone.fromResponse('Asia/Dubai', target: zone), isNull);
    });
  });

  group('record', () {
    test('applies the zone and stores it', () async {
      String? saved;
      await SessionTimezone.record({'timezone': 'Asia/Dubai', 'token': 't'},
          save: (z) async => saved = z, target: zone);
      expect(zone.userZoneName, 'Asia/Dubai');
      expect(saved, 'Asia/Dubai');
    });

    test('absent or null leaves the device zone and stores nothing', () async {
      var saves = 0;
      await SessionTimezone.record(<String, dynamic>{'token': 't'}, save: (_) async => saves++, target: zone);
      await SessionTimezone.record({'timezone': null}, save: (_) async => saves++, target: zone);
      expect(zone.userZoneName, isNull);
      expect(saves, 0);
    });

    test('an unknown zone is ignored and keeps an earlier valid one', () async {
      zone.setUserTimezone('Europe/London');
      await SessionTimezone.record({'timezone': 'Not/AZone'}, save: (_) async {}, target: zone);
      expect(zone.userZoneName, 'Europe/London');
    });

    test('a failing store does not break sign-in and the zone stays applied', () async {
      await SessionTimezone.record({'timezone': 'Asia/Dubai'},
          save: (_) async => throw StateError('disk'), target: zone);
      expect(zone.userZoneName, 'Asia/Dubai');
    });
  });

  group('restore', () {
    test('re-applies the remembered zone', () async {
      await SessionTimezone.restore(read: () async => 'America/New_York', target: zone);
      expect(zone.userZoneName, 'America/New_York');
    });

    test('nothing stored, an invalid value or a failing read keeps the device zone', () async {
      await SessionTimezone.restore(read: () async => null, target: zone);
      await SessionTimezone.restore(read: () async => 'garbage', target: zone);
      await SessionTimezone.restore(read: () async => throw StateError('keystore'), target: zone);
      expect(zone.userZoneName, isNull);
    });
  });

  test('logout reset clears an applied zone', () async {
    await SessionTimezone.record({'timezone': 'Asia/Dubai'}, save: (_) async {}, target: zone);
    zone.reset();
    expect(zone.userZoneName, isNull);
  });
}
