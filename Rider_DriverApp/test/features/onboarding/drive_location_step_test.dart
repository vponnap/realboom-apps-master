import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/theme/app_theme.dart';
import 'package:rider_driverapp/features/onboarding/data/drive_location_models.dart';
import 'package:rider_driverapp/features/onboarding/data/onboarding_repository.dart';
import 'package:rider_driverapp/features/onboarding/data/signup_organization_repository.dart';
import 'package:rider_driverapp/features/onboarding/presentation/drive_location_strings.dart';
import 'package:rider_driverapp/features/onboarding/presentation/widgets/drive_location_step.dart';

class _FakeOrgRepo extends Fake implements SignupOrganizationRepository {
  _FakeOrgRepo(this.orgs);

  List<SignupOrganization> orgs;
  int failuresLeft = 0;

  @override
  Future<List<SignupOrganization>> list() async {
    if (failuresLeft > 0) {
      failuresLeft--;
      throw Exception('offline');
    }
    return orgs;
  }
}

class _FakeOnboardingRepo extends Fake implements OnboardingRepository {
  _FakeOnboardingRepo(this.options);

  List<FranchiseOption> options;
  int failuresLeft = 0;
  final List<String?> askedFor = [];

  @override
  Future<List<FranchiseOption>> getFranchiseOptions({required String type, String? organizationCode}) async {
    askedFor.add(organizationCode);
    if (failuresLeft > 0) {
      failuresLeft--;
      throw Exception('franchise service down');
    }
    return options;
  }
}

const _blrNorth = FranchiseOption(franchiseId: 'f-n', code: 'N', name: 'North Fleet', cityId: 'blr', cityName: 'Bengaluru');
const _blrSouth = FranchiseOption(franchiseId: 'f-s', code: 'S', name: 'South Fleet', cityId: 'blr', cityName: 'Bengaluru');
const _hyd = FranchiseOption(franchiseId: 'f-h', code: 'H', name: 'Hyd Fleet', cityId: 'hyd', cityName: 'Hyderabad');

Future<List<DriveLocationChoice>> _pump(
  WidgetTester tester, {
  required _FakeOrgRepo orgs,
  required _FakeOnboardingRepo onboarding,
}) async {
  final chosen = <DriveLocationChoice>[];
  await tester.binding.setSurfaceSize(const Size(800, 1600));
  addTearDown(() => tester.binding.setSurfaceSize(null));
  await tester.pumpWidget(ProviderScope(
    overrides: [
      signupOrganizationRepositoryProvider.overrideWithValue(orgs),
      onboardingRepositoryProvider.overrideWithValue(onboarding),
    ],
    child: MaterialApp(
      theme: AppTheme.light(),
      home: DriveLocationStep(onboardingType: 'DRIVER', onConfirmed: chosen.add, onBack: () {}),
    ),
  ));
  await tester.pumpAndSettle();
  return chosen;
}

Future<void> _pick(WidgetTester tester, String label, String item) async {
  await tester.tap(find.widgetWithText(DropdownButtonFormField<String>, label));
  await tester.pumpAndSettle();
  await tester.tap(find.text(item).last);
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('no organizations and no franchises: no question asked, company-run is sent', (tester) async {
    final onboarding = _FakeOnboardingRepo([]);
    final chosen = await _pump(tester, orgs: _FakeOrgRepo([]), onboarding: onboarding);

    expect(find.text(DriveLocationStrings.organizationLabel), findsNothing);
    expect(find.text(DriveLocationStrings.noFranchises), findsOneWidget);
    expect(onboarding.askedFor, [null]);

    await tester.tap(find.text(DriveLocationStrings.continueLabel));
    expect(chosen.single.organizationCode, isNull);
    expect(chosen.single.franchiseId, isNull);
  });

  testWidgets('one organization is preselected silently and its code is sent', (tester) async {
    final onboarding = _FakeOnboardingRepo([]);
    final chosen = await _pump(
      tester,
      orgs: _FakeOrgRepo([const SignupOrganization(code: 'ACME', name: 'Acme')]),
      onboarding: onboarding,
    );

    expect(find.text(DriveLocationStrings.organizationLabel), findsNothing);
    expect(onboarding.askedFor, ['ACME']);
    await tester.tap(find.text(DriveLocationStrings.continueLabel));
    expect(chosen.single.organizationCode, 'ACME');
  });

  testWidgets('several organizations: one must be picked, then city and franchise', (tester) async {
    final onboarding = _FakeOnboardingRepo([_hyd, _blrSouth, _blrNorth]);
    final chosen = await _pump(
      tester,
      orgs: _FakeOrgRepo(const [SignupOrganization(code: 'A', name: 'Alpha'), SignupOrganization(code: 'B', name: 'Beta')]),
      onboarding: onboarding,
    );

    expect(onboarding.askedFor, isEmpty);
    await tester.tap(find.text(DriveLocationStrings.continueLabel));
    await tester.pump();
    expect(find.text(DriveLocationStrings.organizationRequired), findsOneWidget);
    expect(chosen, isEmpty);

    await _pick(tester, DriveLocationStrings.organizationLabel, 'Beta');
    expect(onboarding.askedFor, ['B']);

    // Two cities: no franchise listed until a city is chosen; nothing chosen yet blocks Continue.
    expect(find.text('North Fleet'), findsNothing);
    await tester.tap(find.text(DriveLocationStrings.continueLabel));
    await tester.pump();
    expect(find.text(DriveLocationStrings.chooseFranchise), findsOneWidget);
    expect(chosen, isEmpty);

    await _pick(tester, DriveLocationStrings.cityLabel, 'Bengaluru');
    expect(find.text('Hyd Fleet'), findsNothing);
    await tester.tap(find.text('South Fleet'));
    await tester.pump();
    await tester.tap(find.text(DriveLocationStrings.continueLabel));

    expect(chosen.single.organizationCode, 'B');
    expect(chosen.single.franchiseId, 'f-s');
    expect(chosen.single.cityName, 'Bengaluru');
  });

  testWidgets('company-run can be chosen even when franchises exist', (tester) async {
    final chosen = await _pump(
      tester,
      orgs: _FakeOrgRepo([]),
      onboarding: _FakeOnboardingRepo([_blrNorth]),
    );

    // Single city is preselected, so its franchise is listed.
    await tester.tap(find.text('North Fleet'));
    await tester.pump();
    await tester.tap(find.text(DriveLocationStrings.companyRun));
    await tester.pump();
    await tester.tap(find.text(DriveLocationStrings.continueLabel));

    expect(chosen.single.franchiseId, isNull);
  });

  testWidgets('franchises failing to load: error, company-run preselected and confirmable', (tester) async {
    final onboarding = _FakeOnboardingRepo([_blrNorth])..failuresLeft = 1;
    final chosen = await _pump(tester, orgs: _FakeOrgRepo([]), onboarding: onboarding);

    expect(find.textContaining(DriveLocationStrings.franchisesFailed), findsOneWidget);
    expect(find.textContaining('franchise service down'), findsOneWidget);

    await tester.tap(find.text(DriveLocationStrings.continueLabel));
    expect(chosen.single.franchiseId, isNull);
  });

  testWidgets('franchises failing to load can be retried', (tester) async {
    final onboarding = _FakeOnboardingRepo([_blrNorth])..failuresLeft = 1;
    await _pump(tester, orgs: _FakeOrgRepo([]), onboarding: onboarding);

    await tester.tap(find.text(DriveLocationStrings.retry));
    await tester.pumpAndSettle();

    expect(onboarding.askedFor, hasLength(2));
    expect(find.textContaining(DriveLocationStrings.franchisesFailed), findsNothing);
    expect(find.text('North Fleet'), findsOneWidget);
  });

  testWidgets('organizations failing to load show an error with retry', (tester) async {
    final orgRepo = _FakeOrgRepo([const SignupOrganization(code: 'ACME', name: 'Acme')])..failuresLeft = 1;
    final onboarding = _FakeOnboardingRepo([]);
    await _pump(tester, orgs: orgRepo, onboarding: onboarding);

    expect(find.textContaining(DriveLocationStrings.organizationsFailed), findsOneWidget);
    expect(onboarding.askedFor, isEmpty);

    await tester.tap(find.text(DriveLocationStrings.retry));
    await tester.pumpAndSettle();
    expect(find.textContaining(DriveLocationStrings.organizationsFailed), findsNothing);
    expect(onboarding.askedFor, ['ACME']);
  });
}
