import 'package:flutter_test/flutter_test.dart';
import 'package:intl/intl.dart';
import 'package:pasupu_kunkuma_matrimony/core/timezone/app_date_time.dart';

// Same file (apart from the package import) in all three Flutter apps.

const _patterns = <String>[
  'd MMM yyyy, h:mm a',
  'dd MMM yyyy • hh:mm a',
  'EEE, dd MMM · hh:mm a',
  'dd-MM-yyyy',
  'yyyy-MM-dd',
  'HH:mm',
  'Hm',
  'yMMMd',
  'jm',
  'MMMM yyyy',
  'EEEE',
];

const _wallClockInputs = <String>[
  '2026-10-18T10:00:00',
  '2026-10-18T10:00:00.123',
  '2026-03-08T02:30:00',
  '2026-11-01T01:30:00',
  '2026-12-31T23:59:59',
  '2026-10-18 07:05:00',
];

const _momentInputs = <String>[
  '2026-10-18T10:00:00Z',
  '2026-10-18T10:00:00.250Z',
  '2026-10-18T10:00:00+05:30',
  '2026-01-15T23:45:00-08:00',
  '2026-03-08T07:00:00Z',
];

AppTimezone _zone(String? name) {
  final zone = AppTimezone.forTest();
  zone.setUserTimezone(name);
  return zone;
}

String _at(String iso, String zoneName, String pattern) =>
    formatInZone(iso, pattern, zone: _zone(zoneName));

void main() {
  group('classifier', () {
    test('kinds', () {
      expect(TemporalValue.classify('2026-10-18T10:00:00Z').kind, TemporalKind.moment);
      expect(TemporalValue.classify('2026-10-18T10:00:00+05:30').kind, TemporalKind.moment);
      expect(TemporalValue.classify('2026-10-18T10:00:00-0800').kind, TemporalKind.moment);
      expect(TemporalValue.classify('2026-10-18T10:00:00').kind, TemporalKind.wallClock);
      expect(TemporalValue.classify('2026-10-18 10:00').kind, TemporalKind.wallClock);
      expect(TemporalValue.classify('2026-10-18').kind, TemporalKind.dateOnly);
      expect(TemporalValue.classify('2026-10').kind, TemporalKind.dateOnly);
      expect(TemporalValue.classify('2026').kind, TemporalKind.dateOnly);
      expect(TemporalValue.classify(1760781600000).kind, TemporalKind.moment);
      expect(TemporalValue.classify(DateTime.utc(2026, 10, 18)).kind, TemporalKind.moment);
      expect(TemporalValue.classify(DateTime(2026, 10, 18, 10)).kind, TemporalKind.wallClock);
    });

    test('null, empty and garbage are invalid and never throw', () {
      for (final v in <Object?>[null, '', '   ', 'garbage', '2026-13-45', 'not-a-date', double.nan, <int>[1], {}]) {
        expect(TemporalValue.classify(v).kind, TemporalKind.invalid, reason: '$v');
        expect(formatInZone(v, 'dd-MM-yyyy', fallback: '—'), '—', reason: '$v');
      }
    });

    test('epoch millis is the same instant as the Z string', () {
      final ms = DateTime.utc(2026, 10, 18, 10).millisecondsSinceEpoch;
      expect(
        formatInZone(ms, 'd MMM yyyy, h:mm a'),
        formatInZone('2026-10-18T10:00:00Z', 'd MMM yyyy, h:mm a'),
      );
    });
  });

  group('parity with intl when no user timezone is saved', () {
    final none = _zone(null);

    test('wall-clock strings print as written', () {
      for (final s in _wallClockInputs) {
        for (final p in _patterns) {
          expect(
            formatInZone(s, p, zone: none),
            DateFormat(p).format(DateTime.parse(s)),
            reason: '$s / $p',
          );
        }
      }
    });

    test('moment strings print in device local time', () {
      for (final s in _momentInputs) {
        for (final p in _patterns) {
          expect(
            formatInZone(s, p, zone: none),
            DateFormat(p).format(DateTime.parse(s).toLocal()),
            reason: '$s / $p',
          );
        }
      }
    });

    test('DateTime inputs and date-only', () {
      for (final p in _patterns) {
        final local = DateTime(2026, 10, 18, 10, 5);
        expect(formatInZone(local, p, zone: none), DateFormat(p).format(local));
        final utc = DateTime.utc(2026, 10, 18, 10, 5);
        expect(formatInZone(utc, p, zone: none), DateFormat(p).format(utc.toLocal()));
        expect(
          formatInZone('1990-05-04', p, zone: none),
          DateFormat(p).format(DateTime.parse('1990-05-04')),
        );
      }
    });

    test('explicit locale is passed through', () {
      expect(
        formatInZone('2026-10-18T10:00:00', 'yMMMd', locale: 'en_US', zone: none),
        DateFormat('yMMMd', 'en_US').format(DateTime(2026, 10, 18, 10)),
      );
    });
  });

  group('named zones', () {
    test('Kolkata, Dubai, UTC', () {
      expect(_at('2026-10-18T10:00:00Z', 'Asia/Kolkata', 'HH:mm'), '15:30');
      expect(_at('2026-10-18T10:00:00Z', 'Asia/Dubai', 'HH:mm'), '14:00');
      expect(_at('2026-10-18T10:00:00Z', 'UTC', 'HH:mm'), '10:00');
      expect(_at('2026-10-18T23:00:00Z', 'Asia/Kolkata', 'yyyy-MM-dd HH:mm'), '2026-10-19 04:30');
    });

    test('offset strings are instants too', () {
      expect(_at('2026-10-18T15:30:00+05:30', 'UTC', 'HH:mm'), '10:00');
    });

    test('New York across DST', () {
      expect(_at('2026-01-15T12:00:00Z', 'America/New_York', 'HH:mm'), '07:00');
      expect(_at('2026-10-18T10:00:00Z', 'America/New_York', 'HH:mm'), '06:00');
      expect(_at('2026-03-08T06:59:00Z', 'America/New_York', 'HH:mm'), '01:59');
      expect(_at('2026-03-08T07:00:00Z', 'America/New_York', 'HH:mm'), '03:00');
      expect(_at('2026-11-01T05:59:00Z', 'America/New_York', 'HH:mm'), '01:59');
      expect(_at('2026-11-01T06:00:00Z', 'America/New_York', 'HH:mm'), '01:00');
    });

    test('London across DST', () {
      expect(_at('2026-01-15T12:00:00Z', 'Europe/London', 'HH:mm'), '12:00');
      expect(_at('2026-07-15T12:00:00Z', 'Europe/London', 'HH:mm'), '13:00');
    });

    test('invalid zone is ignored (falls back to the device)', () {
      final bad = _zone('Not/AZone');
      expect(bad.userZoneName, isNull);
      expect(
        formatInZone('2026-10-18T10:00:00Z', 'HH:mm', zone: bad),
        formatInZone('2026-10-18T10:00:00Z', 'HH:mm', zone: _zone(null)),
      );
      expect(_zone('').userZoneName, isNull);
      expect(_zone('  ').userZoneName, isNull);
    });

    test('setUserTimezone, reset and notifications', () {
      final zone = AppTimezone.forTest();
      var calls = 0;
      zone.addListener(() => calls++);
      zone.setUserTimezone('Asia/Kolkata');
      zone.setUserTimezone('Asia/Kolkata');
      expect(calls, 1);
      expect(zone.effectiveZoneName, 'Asia/Kolkata');
      zone.reset();
      expect(calls, 2);
      expect(zone.userZoneName, isNull);
      expect(zone.effectiveZoneName, isNotEmpty);
    });
  });

  group('wall-clock and date-only never move', () {
    const zones = <String>[
      'Asia/Kolkata',
      'America/New_York',
      'Asia/Dubai',
      'Europe/London',
      'UTC',
      'Pacific/Kiritimati',
      'Pacific/Pago_Pago',
      'Australia/Lord_Howe',
    ];

    test('zone-less datetime is unchanged in every zone', () {
      for (final z in zones) {
        for (final s in _wallClockInputs) {
          for (final p in _patterns) {
            expect(
              formatInZone(s, p, zone: _zone(z)),
              formatInZone(s, p, zone: _zone(null)),
              reason: '$z $s $p',
            );
          }
        }
      }
    });

    test('date-only is unchanged in every zone', () {
      for (final z in zones) {
        for (final p in _patterns) {
          expect(
            formatInZone('1990-05-04', p, zone: _zone(z)),
            formatInZone('1990-05-04', p, zone: _zone(null)),
            reason: '$z $p',
          );
        }
        expect(formatInZone('1990-05-04', 'dd-MM-yyyy', zone: _zone(z)), '04-05-1990');
      }
    });

    test('local DateTime is a wall clock, UTC DateTime is a moment', () {
      final local = DateTime(2026, 10, 18, 10, 0);
      expect(formatInZone(local, 'HH:mm', zone: _zone('Pacific/Kiritimati')), '10:00');
      expect(
        formatInZone(DateTime.utc(2026, 10, 18, 10), 'HH:mm', zone: _zone('Pacific/Kiritimati')),
        '00:00',
      );
    });
  });

  group('future backend: zone-less today, Z tomorrow', () {
    test('same text for the same moment with the device zone', () {
      final none = _zone(null);
      for (final s in _wallClockInputs) {
        final local = DateTime.parse(s);
        final z = local.toUtc().toIso8601String();
        expect(z.endsWith('Z'), isTrue);
        for (final p in _patterns) {
          expect(
            formatInZone(z, p, zone: none),
            formatInZone(s, p, zone: none),
            reason: '$s -> $z / $p',
          );
        }
      }
    });
  });
}
