import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/features/help/presentation/screens/help.helpers.dart';
import 'package:pasupu_kunkuma_matrimony/core/money/money.dart';
import 'package:pasupu_kunkuma_matrimony/features/monetization/domain/monetization.dart';

void main() {
  group('PlanHistoryEntry.fromJson', () {
    test('reads the usage counters and status', () {
      final e = PlanHistoryEntry.fromJson({
        'id': 'h1',
        'planName': 'Gold',
        'startedAt': '2026-01-01T00:00:00Z',
        'expiresAt': '2026-04-01T00:00:00Z',
        'status': 'CANCELLED',
        'current': false,
        'amount': {'code': 'INR', 'value': 999},
        'contactViewsUsed': 4,
        'contactViewsIncluded': -1,
        'interestsSent': 7,
        'messagesSent': 12,
      });
      expect(e.status, SubscriptionStatus.cancelled);
      expect(e.amount, const Money('INR', 999));
      expect(e.currency, 'INR');
      expect(e.contactViewsUnlimited, isTrue);
      expect(e.interestsSent, 7);
      expect(e.messagesSent, 12);
      expect(e.premiumSearches, 0);
    });

    test(
      'an unknown status counts as expired, a missing amount stays null',
      () {
        final e = PlanHistoryEntry.fromJson({
          'id': 'h2',
          'startedAt': '2026-01-01T00:00:00Z',
          'expiresAt': '2026-02-01T00:00:00Z',
          'status': 'WEIRD',
        });
        expect(e.status, SubscriptionStatus.expired);
        expect(e.amount, isNull);
        expect(e.current, isFalse);
        expect(e.contactViewsUnlimited, isFalse);
      },
    );
  });

  group('legalUri', () {
    test('is null when the web address is not configured', () {
      expect(legalUri('', privacy: true), isNull);
    });

    test('points at the web app legal pages', () {
      expect(
        legalUri('https://m.example.com', privacy: false).toString(),
        'https://m.example.com/legal/terms',
      );
      expect(
        legalUri('https://m.example.com', privacy: true).toString(),
        'https://m.example.com/legal/privacy',
      );
    });
  });
}
