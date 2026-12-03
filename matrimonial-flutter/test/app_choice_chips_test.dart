import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/theme/app_theme.dart';
import 'package:pasupu_kunkuma_matrimony/core/widgets/app_choice_chips.dart';

enum _Diet { veg, nonVeg, vegan }

Widget _host({
  required _Diet? value,
  required ValueChanged<_Diet?> onChanged,
  bool allowClear = false,
  String? Function(_Diet?)? validator,
}) => MaterialApp(
  theme: AppTheme.light(),
  home: Scaffold(
    body: Form(
      child: AppChoiceChips<_Diet>(
        items: _Diet.values,
        itemLabel: (v) => v.name,
        labelText: 'Diet',
        value: value,
        allowClear: allowClear,
        validator: validator,
        onChanged: onChanged,
      ),
    ),
  ),
);

void main() {
  testWidgets('shows every option at once and marks the selected one', (
    tester,
  ) async {
    await tester.pumpWidget(_host(value: _Diet.nonVeg, onChanged: (_) {}));

    expect(find.text('Diet'), findsOneWidget);
    for (final v in _Diet.values) {
      expect(find.text(v.name), findsOneWidget);
    }
    final selected = tester
        .widgetList<ChoiceChip>(find.byType(ChoiceChip))
        .where((c) => c.selected)
        .toList();
    expect(selected, hasLength(1));
    expect((selected.single.label as Text).data, 'nonVeg');
  });

  testWidgets('one tap picks an option', (tester) async {
    _Diet? picked;
    await tester.pumpWidget(_host(value: null, onChanged: (v) => picked = v));

    await tester.tap(find.text('vegan'));
    expect(picked, _Diet.vegan);
  });

  testWidgets('a required field cannot be cleared by tapping the selection', (
    tester,
  ) async {
    _Diet? latest = _Diet.veg;
    await tester.pumpWidget(
      _host(value: _Diet.veg, onChanged: (v) => latest = v),
    );

    await tester.tap(find.text('veg'));
    expect(latest, _Diet.veg);
  });

  testWidgets('an optional field is cleared by tapping the selection', (
    tester,
  ) async {
    _Diet? latest = _Diet.veg;
    await tester.pumpWidget(
      _host(value: _Diet.veg, allowClear: true, onChanged: (v) => latest = v),
    );

    await tester.tap(find.text('veg'));
    expect(latest, isNull);
  });

  testWidgets('every chip is a comfortable touch target', (tester) async {
    await tester.pumpWidget(_host(value: null, onChanged: (_) {}));
    for (final chip in tester.widgetList(find.byType(ChoiceChip))) {
      final size = tester.getSize(find.byWidget(chip));
      expect(size.height, greaterThanOrEqualTo(AppChoiceChips.chipHeight - 1));
    }
  });

  testWidgets('shows the validator message when nothing is chosen', (
    tester,
  ) async {
    final formKey = GlobalKey<FormState>();
    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(
          body: Form(
            key: formKey,
            child: AppChoiceChips<_Diet>(
              items: _Diet.values,
              itemLabel: (v) => v.name,
              validator: (v) => v == null ? 'Pick one' : null,
              onChanged: (_) {},
            ),
          ),
        ),
      ),
    );

    expect(formKey.currentState!.validate(), isFalse);
    await tester.pump();
    expect(find.text('Pick one'), findsOneWidget);
  });
}
