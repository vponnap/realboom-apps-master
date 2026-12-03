import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/theme/app_theme.dart';
import 'package:rider_driverapp/features/trips/presentation/trip_action_strings.dart';
import 'package:rider_driverapp/features/trips/presentation/widgets/distance_hint.dart';
import 'package:rider_driverapp/features/trips/presentation/widgets/location_reason_picker.dart';

/// Smoke test of a shared trip widget (replaces the stock counter template, which tested a widget this app never had).
void main() {
  Future<void> pump(WidgetTester tester, double? meters, TripTarget target) => tester.pumpWidget(MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(body: DistanceHint(meters: meters, target: target)),
      ));

  testWidgets('distance hint: unknown, far from and at the target', (tester) async {
    await pump(tester, null, TripTarget.pickup);
    expect(find.text(TripActionStrings.distanceUnknown), findsOneWidget);

    await pump(tester, 1200, TripTarget.pickup);
    expect(find.text('You are 1.2 km from the pickup'), findsOneWidget);

    await pump(tester, 80, TripTarget.drop);
    expect(find.text(TripActionStrings.nearDrop), findsOneWidget);
  });
}
