import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/analytics/analytics_constants.dart';
import 'package:rider_driverapp/core/analytics/screen_key_resolver.dart';
import 'package:rider_driverapp/core/analytics/screen_keys.dart';
import 'package:rider_driverapp/features/support/presentation/support_strings.dart';

void main() {
  test('the support ticket screens report their own audit keys', () {
    final expected = {
      SupportRoutes.tickets: ScreenKeys.supportTickets,
      SupportRoutes.newTicket: ScreenKeys.supportTicketNew,
      SupportRoutes.ticketTemplate: ScreenKeys.supportTicketThread,
    };
    expected.forEach((route, key) {
      expect(screenKeyByRoute[route], key, reason: route);
      expect(AnalyticsConstants.screenKeyPattern.hasMatch(key), isTrue, reason: key);
    });
    // A concrete thread location resolves through its template, not the ticket id.
    expect(
      ScreenKeyResolver.resolve(routeTemplate: SupportRoutes.ticketTemplate, path: SupportRoutes.ticket('abc123')),
      ScreenKeys.supportTicketThread,
    );
  });
}
