import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/core/money/money.dart';
import 'package:rider_customerapp/core/theme/app_theme.dart';
import 'package:rider_customerapp/features/cab_booking/cab_booking_constants.dart';
import 'package:rider_customerapp/features/cab_booking/domain/map_models.dart';
import 'package:rider_customerapp/features/cab_booking/domain/service_area.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/fare_format.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/widgets/service_area_widgets.dart';

Widget _host(Widget child) => MaterialApp(
      theme: ThemeData(
        extensions: [
          AppTheme.paletteFor(AppThemeStyle.railConnect, Brightness.light),
        ],
      ),
      home: Scaffold(body: child),
    );

void main() {
  group('FareAreaChargeLines', () {
    testWidgets('renders nothing without fees or long-pickup cap',
        (tester) async {
      await tester.pumpWidget(
          _host(const FareAreaChargeLines(area: FareAreaInfo())));
      expect(find.byType(Row), findsNothing);
      expect(find.textContaining('₹'), findsNothing);
    });

    testWidgets('zero fees are hidden', (tester) async {
      await tester.pumpWidget(_host(const FareAreaChargeLines(
        area: FareAreaInfo(
          zonePickupFee: Money('INR', 0),
          zoneDropFee: Money('INR', 0),
          outsideAreaFee: Money('INR', 0),
          longPickupFeeMax: Money('INR', 0),
        ),
      )));
      expect(find.textContaining('₹'), findsNothing);
    });

    testWidgets('shows each fee line with the backend zone name as-is',
        (tester) async {
      await tester.pumpWidget(_host(const FareAreaChargeLines(
        area: FareAreaInfo(
          pickupZoneName: 'Airport',
          zonePickupFee: Money('INR', 75),
          dropZoneName: 'Central Mall',
          zoneDropFee: Money('INR', 20),
          outsideAreaKm: 3.24,
          outsideAreaFee: Money('INR', 48.6),
        ),
      )));
      expect(find.text('Airport pickup fee'), findsOneWidget);
      expect(find.text('₹75'), findsOneWidget);
      expect(find.text('Central Mall drop fee'), findsOneWidget);
      expect(find.text('₹20'), findsOneWidget);
      expect(find.text('Outside service area fee (3.2 km)'), findsOneWidget);
      expect(find.text('₹49'), findsOneWidget);
      expect(find.textContaining('nearest driver is far'), findsNothing);
    });

    testWidgets('generic labels when the zone name or distance is missing',
        (tester) async {
      await tester.pumpWidget(_host(const FareAreaChargeLines(
        area: FareAreaInfo(zonePickupFee: Money('INR', 10), zoneDropFee: Money('INR', 5), outsideAreaFee: Money('INR', 30)),
      )));
      expect(find.text(ServiceAreaStrings.zonePickupFee(null)), findsOneWidget);
      expect(find.text(ServiceAreaStrings.zoneDropFee(null)), findsOneWidget);
      expect(find.text(ServiceAreaStrings.outsideAreaFee(null)), findsOneWidget);
    });

    testWidgets('long-pickup notice shows the formatted cap', (tester) async {
      await tester.pumpWidget(_host(
          const FareAreaChargeLines(area: FareAreaInfo(longPickupFeeMax: Money('INR', 60)))));
      expect(
          find.text(
              'May include a pickup fee of up to ₹60 if the nearest driver is far'),
          findsOneWidget);
    });
  });

  group('ServiceAreaNotice', () {
    final expected = {
      ServiceAreaIssue.notServiceable: ServiceAreaStrings.notServiceableTitle,
      ServiceAreaIssue.pickupRestricted:
          ServiceAreaStrings.pickupRestrictedTitle,
      ServiceAreaIssue.dropOutsideArea: ServiceAreaStrings.dropOutsideAreaTitle,
    };
    for (final entry in expected.entries) {
      testWidgets('${entry.key.name} shows its title and body',
          (tester) async {
        await tester.pumpWidget(_host(ServiceAreaNotice(issue: entry.key)));
        expect(find.text(entry.value), findsOneWidget);
        expect(find.text(ServiceAreaNotice.contentFor(entry.key).body),
            findsOneWidget);
      });
    }

    test('copy matches the agreed wording', () {
      expect(ServiceAreaStrings.notServiceableTitle,
          'We are not available in this area yet');
      expect(ServiceAreaStrings.pickupRestrictedTitle,
          'Pickups are not allowed at this spot');
      expect(ServiceAreaStrings.dropOutsideAreaTitle,
          'Drop is outside our service area');
      expect(ServiceAreaStrings.longPickupFeeIncluded(formatFare(35)),
          'Includes a long pickup fee of ₹35');
    });
  });
}
