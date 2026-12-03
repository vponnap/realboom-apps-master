import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/theme/app_theme.dart';
import 'package:pasupu_kunkuma_matrimony/features/platform_config/domain/platform_config_option.dart';
import 'package:pasupu_kunkuma_matrimony/features/platform_config/domain/platform_config_option.helpers.dart';
import 'package:pasupu_kunkuma_matrimony/features/platform_config/providers/platform_config_provider.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/presentation/widgets/platform_config_multi_picker.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/presentation/widgets/platform_config_text_field.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/presentation/widgets/tag_input_field.dart';
import 'package:pasupu_kunkuma_matrimony/l10n/generated/app_localizations.dart';

PlatformConfigOption _option(
  String value, {
  String? parent,
  bool active = true,
}) => PlatformConfigOption(
  id: value,
  category: 'X',
  value: value,
  active: active,
  displayOrder: 0,
  parentValue: parent,
);

Widget _host(Widget child, {List<Override> overrides = const []}) =>
    ProviderScope(
      overrides: overrides,
      child: MaterialApp(
        theme: AppTheme.light(),
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        home: Scaffold(body: SingleChildScrollView(child: child)),
      ),
    );

void main() {
  group('optionsUnder', () {
    final cities = [
      _option('Guntur', parent: 'Andhra Pradesh'),
      _option('Pune', parent: 'Maharashtra'),
      _option('Nagpur', parent: 'maharashtra '),
    ];

    test('narrows a list to what sits under the parent, ignoring case', () {
      expect(optionsUnder(cities, 'Maharashtra').map((o) => o.value), [
        'Pune',
        'Nagpur',
      ]);
    });

    test('offers everything when no parent is chosen', () {
      expect(optionsUnder(cities, null), hasLength(3));
      expect(optionsUnder(cities, '  '), hasLength(3));
    });

    test('offers everything when nothing is listed under a typed parent', () {
      expect(optionsUnder(cities, 'Atlantis'), hasLength(3));
    });
  });

  test('mergedValues joins lists in order, once each, active only', () {
    final states = [_option('Goa'), _option('Kerala')];
    final more = [
      _option('goa'),
      _option('Panaji'),
      _option('Old', active: false),
    ];
    expect(mergedValues([states, more]), ['Goa', 'Kerala', 'Panaji']);
  });

  test('pickedInListOrder keeps list order and hand-typed values', () {
    expect(pickedInListOrder(['A', 'B', 'C'], {'C', 'typed', 'A'}), [
      'A',
      'C',
      'typed',
    ]);
  });

  testWidgets('a tag field picks several values from its reference list', (
    tester,
  ) async {
    var values = <String>['Reddy'];
    await tester.pumpWidget(
      StatefulBuilder(
        builder: (context, setState) => _host(
          TagInputField(
            label: 'Communities',
            values: values,
            categories: const [PlatformConfigCategory.community],
            onChanged: (v) => setState(() => values = v),
          ),
          overrides: [
            platformConfigOptionsProvider(PlatformConfigCategory.community)
                .overrideWith(
                  (ref) async => [
                    _option('Brahmin'),
                    _option('Reddy'),
                    _option('Kamma'),
                  ],
                ),
          ],
        ),
      ),
    );

    await tester.tap(find.byType(IconButton).first);
    await tester.pumpAndSettle();

    expect(find.text('Brahmin'), findsOneWidget);
    expect(find.text('Kamma'), findsOneWidget);

    await tester.tap(find.text('Kamma'));
    await tester.pump();
    await tester.tap(find.text('Done'));
    await tester.pumpAndSettle();

    expect(values, ['Reddy', 'Kamma']);
    expect(find.byType(Chip), findsNWidgets(2));
  });

  testWidgets('a tag field without lists stays typing-only', (tester) async {
    await tester.pumpWidget(
      _host(TagInputField(label: 'X', values: const [], onChanged: (_) {})),
    );
    expect(find.byType(IconButton), findsNothing);
  });

  testWidgets('the multi picker filters by the search text', (tester) async {
    List<String>? result;
    await tester.pumpWidget(
      _host(
        Builder(
          builder: (context) => TextButton(
            onPressed: () async => result = await showMultiOptionPicker(
              context,
              label: 'Cities',
              options: const ['Guntur', 'Pune', 'Nagpur'],
              selected: const [],
            ),
            child: const Text('open'),
          ),
        ),
      ),
    );
    await tester.tap(find.text('open'));
    await tester.pumpAndSettle();

    await tester.enterText(find.byType(TextField), 'pu');
    await tester.pump();
    expect(find.text('Guntur'), findsNothing);
    expect(find.text('Pune'), findsOneWidget);
    expect(find.text('Nagpur'), findsOneWidget);

    await tester.tap(find.text('Pune'));
    await tester.tap(find.text('Done'));
    await tester.pumpAndSettle();
    expect(result, ['Pune']);
  });

  testWidgets('the city picker only offers cities of the chosen state', (
    tester,
  ) async {
    final state = TextEditingController(text: 'Maharashtra');
    final city = TextEditingController();
    await tester.pumpWidget(
      _host(
        PlatformConfigTextField(
          controller: city,
          category: PlatformConfigCategory.city,
          label: 'City',
          parentController: state,
        ),
        overrides: [
          platformConfigOptionsProvider(PlatformConfigCategory.city)
              .overrideWith(
                (ref) async => [
                  _option('Guntur', parent: 'Andhra Pradesh'),
                  _option('Pune', parent: 'Maharashtra'),
                ],
              ),
        ],
      ),
    );

    await tester.tap(find.byType(IconButton));
    await tester.pumpAndSettle();

    expect(find.text('Pune'), findsOneWidget);
    expect(find.text('Guntur'), findsNothing);

    await tester.tap(find.text('Pune'));
    await tester.pumpAndSettle();
    expect(city.text, 'Pune');
  });

  testWidgets('a place field keeps its validator and icon', (tester) async {
    final formKey = GlobalKey<FormState>();
    final country = TextEditingController();
    await tester.pumpWidget(
      _host(
        Form(
          key: formKey,
          child: PlatformConfigTextField(
            controller: country,
            category: PlatformConfigCategory.country,
            label: 'Country',
            prefixIcon: Icons.public,
            validator: (v) => (v ?? '').trim().isEmpty ? 'Required' : null,
          ),
        ),
      ),
    );

    expect(find.byIcon(Icons.public), findsOneWidget);
    expect(formKey.currentState!.validate(), isFalse);
    await tester.pump();
    expect(find.text('Required'), findsOneWidget);

    country.text = 'India';
    expect(formKey.currentState!.validate(), isTrue);
  });

  testWidgets('the state picker offers the states of the chosen country', (
    tester,
  ) async {
    final country = TextEditingController(text: 'India');
    final state = TextEditingController();
    await tester.pumpWidget(
      _host(
        PlatformConfigTextField(
          controller: state,
          category: PlatformConfigCategory.state,
          label: 'State',
          parentController: country,
        ),
        overrides: [
          platformConfigOptionsProvider(PlatformConfigCategory.state)
              .overrideWith(
                (ref) async => [
                  _option('Kerala', parent: 'India'),
                  _option('Texas', parent: 'United States'),
                ],
              ),
        ],
      ),
    );

    await tester.tap(find.byType(IconButton));
    await tester.pumpAndSettle();

    expect(find.text('Kerala'), findsOneWidget);
    expect(find.text('Texas'), findsNothing);
  });
}
