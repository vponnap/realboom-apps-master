import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:pasupu_kunkuma_matrimony/main.dart';

void main() {
  testWidgets('App boots to the splash screen', (WidgetTester tester) async {
    await tester.pumpWidget(const ProviderScope(child: PasupuKunkumaApp()));
    await tester.pump();

    expect(find.text('Pasupu Kumkuma'), findsOneWidget);

    // Let the splash's fade/scale AnimationController and the router's
    // minimum-splash-duration timer both resolve before the test tears
    // down the widget tree — otherwise flutter_test's dangling-timer
    // check fails even though nothing is actually wrong with the app.
    await tester.pump(const Duration(seconds: 3));
  });
}
