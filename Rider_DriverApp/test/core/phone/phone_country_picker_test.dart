import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/theme/app_theme.dart';
import 'package:rider_driverapp/core/widgets/phone_country_picker.dart';

void main() {
  testWidgets('picker lists all countries, filters and returns the choice', (tester) async {
    PhoneCountry? result;
    await tester.pumpWidget(MaterialApp(
      theme: AppTheme.light(),
      home: Builder(
        builder: (context) => Scaffold(
          body: TextButton(
            onPressed: () async => result = await showPhoneCountryPicker(context, PhoneNumbers.defaultCountry),
            child: const Text('open'),
          ),
        ),
      ),
    ));
    await tester.tap(find.text('open'));
    await tester.pumpAndSettle();
    expect(find.text('India'), findsOneWidget);

    await tester.enterText(find.byType(TextField), 'united arab');
    await tester.pumpAndSettle();
    expect(find.text('United Arab Emirates'), findsOneWidget);
    expect(find.text('India'), findsNothing);

    await tester.tap(find.text('United Arab Emirates'));
    await tester.pumpAndSettle();
    expect(result?.isoCode, 'AE');
    expect(result?.dialCode, '+971');
  });
}
