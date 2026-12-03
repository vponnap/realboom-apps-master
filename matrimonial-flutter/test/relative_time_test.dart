import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/util/relative_time.dart';
import 'package:pasupu_kunkuma_matrimony/l10n/generated/app_localizations_en.dart';

final _l10n = AppLocalizationsEn();

void main() {
  final now = DateTime(2026, 9, 3, 14, 0);
  DateTime ago(Duration d) => now.subtract(d);

  group('relativeTime', () {
    test('collapses the last minute to "Just now"', () {
      expect(
        relativeTime(ago(const Duration(seconds: 20)), _l10n, now: now),
        'Just now',
      );
    });

    /// Server/device clock skew can date a fresh row in the future; claiming
    /// "in 3 minutes" would look broken.
    test('a future timestamp reads as "Just now", not a negative age', () {
      expect(
        relativeTime(now.add(const Duration(minutes: 3)), _l10n, now: now),
        'Just now',
      );
    });

    test('singular and plural are both handled', () {
      expect(
        relativeTime(ago(const Duration(minutes: 1)), _l10n, now: now),
        '1 minute ago',
      );
      expect(
        relativeTime(ago(const Duration(minutes: 5)), _l10n, now: now),
        '5 minutes ago',
      );
      expect(
        relativeTime(ago(const Duration(hours: 1)), _l10n, now: now),
        '1 hour ago',
      );
      expect(
        relativeTime(ago(const Duration(hours: 6)), _l10n, now: now),
        '6 hours ago',
      );
    });

    test('yesterday is named, not counted', () {
      expect(
        relativeTime(ago(const Duration(days: 1)), _l10n, now: now),
        'Yesterday',
      );
    });

    /// Past a week "37 days ago" is arithmetic nobody wants; a date is kinder.
    test('switches to a date once the elapsed time stops being useful', () {
      expect(
        relativeTime(ago(const Duration(days: 3)), _l10n, now: now),
        '3 days ago',
      );
      expect(
        relativeTime(ago(const Duration(days: 40)), _l10n, now: now),
        '25 Jul',
      );
    });
  });

  group('dayBucketLabel', () {
    test('groups by calendar day, not by elapsed hours', () {
      // 01:00 today and 23:00 yesterday are two hours apart but different days.
      final earlyToday = DateTime(2026, 9, 3, 1);
      final lateYesterday = DateTime(2026, 9, 2, 23);
      expect(
        dayBucketLabel(earlyToday, DateTime(2026, 9, 3, 3), _l10n),
        'Today',
      );
      expect(
        dayBucketLabel(lateYesterday, DateTime(2026, 9, 3, 3), _l10n),
        'Yesterday',
      );
    });

    test('names the weekday inside the last week', () {
      expect(dayBucketLabel(DateTime(2026, 8, 31), now, _l10n), 'Monday');
    });

    test('falls back to a full date beyond a week', () {
      expect(
        dayBucketLabel(DateTime(2026, 7, 25), now, _l10n),
        '25 July 2026',
      );
    });
  });
}
