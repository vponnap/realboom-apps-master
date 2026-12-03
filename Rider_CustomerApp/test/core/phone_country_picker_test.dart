import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/core/theme/app_theme.dart';
import 'package:rider_customerapp/core/widgets/phone_country_picker.dart';

Widget _host(PhoneFieldController c, GlobalKey<FormState> key) => MaterialApp(
      theme: AppTheme.light(AppThemeStyle.railConnect),
      home: Scaffold(
        body: Form(
          key: key,
          child: PhoneNumberField(controller: c),
        ),
      ),
    );

void main() {
  testWidgets('prefills a bare Indian value and validates per country',
      (tester) async {
    final c = PhoneFieldController(initialValue: '9876543210');
    final key = GlobalKey<FormState>();
    await tester.pumpWidget(_host(c, key));

    expect(find.text('+91'), findsOneWidget);
    expect(c.e164, '+919876543210');
    expect(key.currentState!.validate(), isTrue);

    await tester.enterText(find.byType(TextFormField), '98765');
    expect(key.currentState!.validate(), isFalse);
    await tester.pump();
    expect(find.textContaining('India'), findsOneWidget);
    c.dispose();
  });

  testWidgets('prefills E.164 of another country and picker changes country',
      (tester) async {
    final c = PhoneFieldController(initialValue: '+12025550123');
    final key = GlobalKey<FormState>();
    await tester.pumpWidget(_host(c, key));
    expect(find.text('+1'), findsOneWidget);
    expect(c.e164, '+12025550123');

    await tester.tap(find.text('+1'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField).last, 'Emirates');
    await tester.pumpAndSettle();
    await tester.tap(find.text('United Arab Emirates'));
    await tester.pumpAndSettle();

    expect(c.country.code, '+971');
    c.dispose();
  });
}
