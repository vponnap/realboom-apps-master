import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/theme/app_theme.dart';
import 'package:pasupu_kunkuma_matrimony/core/widgets/premium_dialog.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

void main() {
  Future<bool?> open(WidgetTester tester) async {
    bool? result;
    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(
          body: Builder(
            builder: (context) => ElevatedButton(
              onPressed: () async {
                result = await showPremiumConfirmDialog(
                  context,
                  icon: PhosphorIconsBold.trash,
                  title: 'Delete this photo?',
                  message: 'This cannot be undone.',
                  confirmLabel: 'Delete',
                  destructive: true,
                );
              },
              child: const Text('open'),
            ),
          ),
        ),
      ),
    );
    await tester.tap(find.text('open'));
    await tester.pumpAndSettle();
    return result;
  }

  testWidgets('renders its content, not just a barrier', (tester) async {
    await open(tester);

    expect(find.text('Delete this photo?'), findsOneWidget);
    expect(find.text('This cannot be undone.'), findsOneWidget);
    expect(find.text('Delete'), findsOneWidget);
    expect(find.text('Cancel'), findsOneWidget);
  });

  testWidgets('confirm returns true', (tester) async {
    await open(tester);
    await tester.tap(find.text('Delete'));
    await tester.pumpAndSettle();

    expect(find.text('Delete this photo?'), findsNothing);
  });

  /// Narrow phone widths are where an unbounded-constraint bug shows up first.
  testWidgets('lays out on a small screen without throwing', (tester) async {
    tester.view.physicalSize = const Size(320, 560);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    await open(tester);

    expect(tester.takeException(), isNull);
    expect(find.text('Delete this photo?'), findsOneWidget);
  });
}
