import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/theme/app_theme.dart';
import 'package:rider_driverapp/features/onboarding/data/onboarding_models.dart';
import 'package:rider_driverapp/features/onboarding/data/onboarding_repository.dart';
import 'package:rider_driverapp/features/onboarding/presentation/screens/onboarding_form_screen.dart';

/// The DRIVER schema's optional `upiId` field on the bank_details step (pattern, not required).
const _upiPattern = r'^[a-zA-Z0-9._-]{2,256}@[a-zA-Z]{2,64}$';

final _schema = OnboardingSchema.fromJson({
  'id': 'sc1',
  'typeCode': 'DRIVER',
  'version': 3,
  'status': 'PUBLISHED',
  'definition': {
    'steps': [
      {
        'key': 'bank_details',
        'title': 'Bank details',
        'fields': [
          {'key': 'upiId', 'label': 'UPI ID (optional)', 'type': 'TEXT', 'required': false, 'pattern': _upiPattern},
        ],
      },
    ],
  },
});

/// A vehicleType SELECT whose options are codes, with display names in optionLabels (one missing).
final _vehicleSchema = OnboardingSchema.fromJson({
  'id': 'sc2',
  'typeCode': 'DRIVER',
  'version': 4,
  'status': 'PUBLISHED',
  'definition': {
    'steps': [
      {
        'key': 'vehicle',
        'title': 'Vehicle',
        'fields': [
          {
            'key': 'vehicleType',
            'label': 'Vehicle type',
            'type': 'SELECT',
            'required': true,
            'options': ['AUTO', 'SEDAN', 'BIKE'],
            'optionLabels': {'AUTO': 'Auto rickshaw', 'SEDAN': 'Sedan car'},
          },
        ],
      },
    ],
  },
});

class _FakeOnboardingRepo extends Fake implements OnboardingRepository {
  _FakeOnboardingRepo([OnboardingSchema? schema]) : schema = schema ?? _schema;

  final OnboardingSchema schema;
  final List<Map<String, dynamic>> patched = [];
  final List<(String?, String?)> schemaAskedFor = [];

  @override
  Future<OnboardingSchema> getActiveSchema(String type, {String? organizationCode, String? city}) async {
    schemaAskedFor.add((organizationCode, city));
    return schema;
  }

  @override
  Future<OnboardingSubmission> patchAnswers({
    required String type,
    required String submissionId,
    required Map<String, dynamic> answers,
  }) async {
    patched.add(Map.of(answers));
    return OnboardingSubmission(
        id: submissionId, typeCode: type, schemaVersion: 3, subjectId: null, status: 'IN_PROGRESS', answers: answers);
  }

  @override
  Future<OnboardingSubmission> submit({required String type, required String submissionId}) async =>
      OnboardingSubmission(
          id: submissionId, typeCode: type, schemaVersion: 3, subjectId: null, status: 'SUBMITTED', answers: const {});
}

Future<List<OnboardingSubmission>> _pump(
  WidgetTester tester,
  _FakeOnboardingRepo repo, {
  String? organizationCode,
  String? city,
}) async {
  final finished = <OnboardingSubmission>[];
  await tester.pumpWidget(ProviderScope(
    overrides: [onboardingRepositoryProvider.overrideWithValue(repo)],
    child: MaterialApp(
      theme: AppTheme.light(),
      home: OnboardingFormScreen(
        onboardingType: 'DRIVER',
        submissionId: 's1',
        organizationCode: organizationCode,
        city: city,
        onFinished: finished.add,
      ),
    ),
  ));
  await tester.pumpAndSettle();
  return finished;
}

void main() {
  test('optionLabels is parsed when present and empty when absent', () {
    final field = _vehicleSchema.steps.single.fields.single;
    expect(field.optionLabels, {'AUTO': 'Auto rickshaw', 'SEDAN': 'Sedan car'});
    expect(field.optionLabel('AUTO'), 'Auto rickshaw');
    expect(field.optionLabel('BIKE'), 'BIKE');
    expect(_schema.steps.single.fields.single.optionLabels, isEmpty);
  });

  testWidgets('the schema is loaded for the chosen organization and city', (tester) async {
    final repo = _FakeOnboardingRepo();
    await _pump(tester, repo, organizationCode: 'ACME', city: 'Bengaluru');
    expect(repo.schemaAskedFor, [('ACME', 'Bengaluru')]);
  });

  testWidgets('a resumed form loads the schema without organization or city', (tester) async {
    final repo = _FakeOnboardingRepo();
    await _pump(tester, repo);
    expect(repo.schemaAskedFor, [(null, null)]);
  });

  testWidgets('SELECT shows option labels but stores the code', (tester) async {
    final repo = _FakeOnboardingRepo(_vehicleSchema);
    await _pump(tester, repo);

    await tester.tap(find.byType(DropdownButtonFormField<String>));
    await tester.pumpAndSettle();
    expect(find.text('Auto rickshaw'), findsWidgets);
    expect(find.text('Sedan car'), findsWidgets);
    expect(find.text('BIKE'), findsWidgets);
    expect(find.text('SEDAN'), findsNothing);

    await tester.tap(find.text('Sedan car').last);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Submit'));
    await tester.pumpAndSettle();

    expect(repo.patched.single['vehicleType'], 'SEDAN');
  });

  testWidgets('an empty optional UPI id passes validation and the form submits', (tester) async {
    final repo = _FakeOnboardingRepo();
    final finished = await _pump(tester, repo);

    expect(find.text('UPI ID (optional)'), findsOneWidget);
    await tester.tap(find.text('Submit'));
    await tester.pumpAndSettle();

    expect(find.text('UPI ID (optional) is invalid.'), findsNothing);
    expect(repo.patched, hasLength(1));
    expect(finished.single.status, 'SUBMITTED');
  });

  testWidgets('a malformed UPI id is rejected on the step; a valid one is saved', (tester) async {
    final repo = _FakeOnboardingRepo();
    final finished = await _pump(tester, repo);

    await tester.enterText(find.byType(TextFormField), 'not-a-upi');
    await tester.tap(find.text('Submit'));
    await tester.pumpAndSettle();
    expect(find.text('UPI ID (optional) is invalid.'), findsOneWidget);
    expect(repo.patched, isEmpty);

    await tester.enterText(find.byType(TextFormField), 'driver.one@okbank');
    await tester.tap(find.text('Submit'));
    await tester.pumpAndSettle();
    expect(repo.patched.single['upiId'], 'driver.one@okbank');
    expect(finished, hasLength(1));
  });
}
