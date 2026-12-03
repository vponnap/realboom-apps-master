import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/config/app_config.dart';
import 'package:pasupu_kunkuma_matrimony/core/network/api_exception.dart';
import 'package:pasupu_kunkuma_matrimony/core/storage/secure_storage.dart';
import 'package:pasupu_kunkuma_matrimony/core/theme/app_theme.dart';
import 'package:pasupu_kunkuma_matrimony/features/auth/presentation/screens/register_screen.dart';
import 'package:pasupu_kunkuma_matrimony/features/onboarding/data/onboarding_repository.dart';
import 'package:pasupu_kunkuma_matrimony/features/onboarding/data/signup_organization_repository.dart';
import 'package:pasupu_kunkuma_matrimony/features/onboarding/domain/signup_organization.dart';
import 'package:pasupu_kunkuma_matrimony/features/onboarding/presentation/widgets/organization_picker.dart';
import 'package:pasupu_kunkuma_matrimony/features/onboarding/providers/registration_controller.dart';
import 'package:pasupu_kunkuma_matrimony/l10n/generated/app_localizations.dart';

import 'support/fake_http.dart';

const _acme = SignupOrganization(code: 'ACME', name: 'Acme Corp');
const _beta = SignupOrganization(code: 'BETA', name: 'Beta Trust');

Map<String, Object?> _orgs(List<SignupOrganization> list) => {
  'success': true,
  'responseObject': [
    for (final o in list) {'code': o.code, 'name': o.name},
  ],
};

(int, Object?) _submission(String id) => (
  201,
  {
    'status': true,
    'data': {'id': id, 'status': 'IN_PROGRESS'},
  },
);

(int, Object?) _stored(String id, String status) => (
  200,
  {
    'status': true,
    'data': {'id': id, 'status': status},
  },
);

ProviderContainer _container({
  required FakeAdapter uam,
  required FakeAdapter onboarding,
  FakeSecureStorage? storage,
}) {
  return ProviderContainer(
    overrides: [
      secureStorageProvider.overrideWithValue(storage ?? FakeSecureStorage()),
      signupOrganizationRepositoryProvider.overrideWithValue(
        SignupOrganizationRepository(fakeDio(uam)),
      ),
      onboardingRepositoryProvider.overrideWithValue(
        OnboardingRepository(fakeDio(onboarding)),
      ),
    ],
  );
}

Widget _app(Widget home) => MaterialApp(
  theme: AppTheme.light(),
  localizationsDelegates: const [
    AppLocalizations.delegate,
    GlobalMaterialLocalizations.delegate,
    GlobalWidgetsLocalizations.delegate,
  ],
  supportedLocales: AppLocalizations.supportedLocales,
  home: home,
);

void main() {
  group('SignupOrganizationRepository', () {
    test('loads code and name from the signup-organizations path', () async {
      final adapter = FakeAdapter((_) => (200, _orgs([_acme, _beta])));
      final list = await SignupOrganizationRepository(fakeDio(adapter)).list();

      expect(list, [_acme, _beta]);
      expect(adapter.requests.single.method, 'GET');
      expect(
        adapter.requests.single.path,
        '/identity/auth/signup-organizations',
      );
    });

    test('sends the application code as a query parameter', () async {
      Map<String, dynamic>? query;
      final dio = fakeDio(FakeAdapter((_) => (200, _orgs([]))));
      dio.interceptors.add(
        InterceptorsWrapper(
          onRequest: (o, h) {
            query = o.queryParameters;
            h.next(o);
          },
        ),
      );
      final list = await SignupOrganizationRepository(dio).list();

      expect(list, isEmpty);
      expect(query, {'applicationCode': AppConfig.applicationCode});
    });

    test('drops entries without a code and tolerates a bad body', () async {
      final list = await SignupOrganizationRepository(
        fakeDio(
          FakeAdapter(
            (_) => (
              200,
              {
                'responseObject': [
                  {'code': '', 'name': 'x'},
                  {'code': 'ZED'},
                ],
              },
            ),
          ),
        ),
      ).list();
      expect(list.single.code, 'ZED');
      expect(list.single.name, 'ZED');

      final empty = await SignupOrganizationRepository(
        fakeDio(FakeAdapter((_) => (200, {'responseObject': null}))),
      ).list();
      expect(empty, isEmpty);
    });

    test('surfaces a server failure as ApiException', () async {
      final repo = SignupOrganizationRepository(
        fakeDio(FakeAdapter((_) => (503, {'message': 'down'}))),
      );
      await expectLater(repo.list(), throwsA(isA<ApiException>()));
    });
  });

  group('createSubmission payload', () {
    test('contains organizationCode only, never a tenant id', () async {
      final adapter = FakeAdapter((_) => _submission('s1'));
      await OnboardingRepository(fakeDio(adapter))
          .createSubmission(organizationCode: 'ACME');

      expect(adapter.requests.single.body, {'organizationCode': 'ACME'});
    });

    test('is an empty body without a code', () async {
      final adapter = FakeAdapter((_) => _submission('s1'));
      await OnboardingRepository(fakeDio(adapter)).createSubmission();

      expect(adapter.requests.single.body, isEmpty);
    });
  });

  group('RegistrationController', () {
    test('forwards the chosen code when creating a submission', () async {
      final onboarding = FakeAdapter((_) => _submission('n1'));
      final c = _container(
        uam: FakeAdapter((_) => (200, _orgs([]))),
        onboarding: onboarding,
      );
      addTearDown(c.dispose);

      final s = await c
          .read(registrationControllerProvider.notifier)
          .resumeOrStart(organizationCode: 'BETA');

      expect(s!.id, 'n1');
      expect(onboarding.requests.single.body, {'organizationCode': 'BETA'});
    });

    test('resuming a stored submission sends no code', () async {
      final onboarding = FakeAdapter((_) => _stored('old', 'IN_PROGRESS'));
      final c = _container(
        uam: FakeAdapter((_) => (200, _orgs([]))),
        onboarding: onboarding,
        storage: FakeSecureStorage()..pendingSubmissionId = 'old',
      );
      addTearDown(c.dispose);
      final notifier = c.read(registrationControllerProvider.notifier);

      expect(await notifier.hasPendingSubmission(), isTrue);
      await notifier.resumeOrStart(organizationCode: 'BETA');
      expect(onboarding.requests.single.method, 'GET');
    });

    test('flags the 400 "organizationCode is required" case', () async {
      final c = _container(
        uam: FakeAdapter((_) => (200, _orgs([]))),
        onboarding: FakeAdapter(
          (_) => (
            400,
            {
              'status': false,
              'message': 'organizationCode is required: choose one',
            },
          ),
        ),
      );
      addTearDown(c.dispose);
      c.listen(registrationControllerProvider, (_, _) {});

      final s = await c
          .read(registrationControllerProvider.notifier)
          .resumeOrStart();

      expect(s, isNull);
      expect(
        c.read(registrationControllerProvider).organizationRequired,
        isTrue,
      );
    });

    test('another failure is not flagged as code required', () async {
      final c = _container(
        uam: FakeAdapter((_) => (200, _orgs([]))),
        onboarding: FakeAdapter((_) => (503, {'message': 'down'})),
      );
      addTearDown(c.dispose);
      c.listen(registrationControllerProvider, (_, _) {});

      await c.read(registrationControllerProvider.notifier).resumeOrStart();

      expect(
        c.read(registrationControllerProvider).organizationRequired,
        isFalse,
      );
    });
  });

  group('OrganizationPicker', () {
    testWidgets('requires a choice before continuing', (tester) async {
      SignupOrganization? chosen;
      await tester.pumpWidget(
        _app(
          OrganizationPicker(
            organizations: const [_acme, _beta],
            onContinue: (o) => chosen = o,
          ),
        ),
      );

      await tester.tap(find.text('Continue'));
      await tester.pump();

      expect(chosen, isNull);
      expect(
        find.text('Please select an organization to continue.'),
        findsOneWidget,
      );
    });

    testWidgets('returns the picked organization', (tester) async {
      SignupOrganization? chosen;
      await tester.pumpWidget(
        _app(
          OrganizationPicker(
            organizations: const [_acme, _beta],
            onContinue: (o) => chosen = o,
          ),
        ),
      );

      await tester.tap(find.byKey(const Key('organization-BETA')));
      await tester.pump();
      await tester.tap(find.text('Continue'));
      await tester.pump();

      expect(chosen, _beta);
    });

    testWidgets('shows a server message', (tester) async {
      await tester.pumpWidget(
        _app(
          OrganizationPicker(
            organizations: const [_acme, _beta],
            onContinue: (_) {},
            errorMessage: 'organizationCode is required',
          ),
        ),
      );
      expect(find.text('organizationCode is required'), findsOneWidget);
    });
  });

  group('RegisterScreen organization step', () {
    Future<void> pumpScreen(WidgetTester tester, ProviderContainer c) {
      return tester.pumpWidget(
        UncontrolledProviderScope(
          container: c,
          child: _app(const RegisterScreen()),
        ),
      );
    }

    testWidgets('more than one: picker, then the code is sent', (tester) async {
      final onboarding = FakeAdapter((_) => _stored('n1', 'UNDER_REVIEW'));
      final c = _container(
        uam: FakeAdapter((_) => (200, _orgs([_acme, _beta]))),
        onboarding: onboarding,
      );
      addTearDown(c.dispose);

      await pumpScreen(tester, c);
      await tester.pumpAndSettle();
      expect(find.byType(OrganizationPicker), findsOneWidget);
      expect(onboarding.requests, isEmpty);

      await tester.tap(find.byKey(const Key('organization-ACME')));
      await tester.pump();
      await tester.tap(find.text('Continue'));
      await tester.pumpAndSettle();

      expect(onboarding.requests.single.body, {'organizationCode': 'ACME'});
    });

    testWidgets('exactly one: no picker, its code is sent', (tester) async {
      final onboarding = FakeAdapter((_) => _stored('n1', 'UNDER_REVIEW'));
      final c = _container(
        uam: FakeAdapter((_) => (200, _orgs([_acme]))),
        onboarding: onboarding,
      );
      addTearDown(c.dispose);

      await pumpScreen(tester, c);
      await tester.pumpAndSettle();

      expect(find.byType(OrganizationPicker), findsNothing);
      expect(onboarding.requests.single.body, {'organizationCode': 'ACME'});
    });

    testWidgets('none: no picker and no code', (tester) async {
      final onboarding = FakeAdapter((_) => _stored('n1', 'UNDER_REVIEW'));
      final c = _container(
        uam: FakeAdapter((_) => (200, _orgs([]))),
        onboarding: onboarding,
      );
      addTearDown(c.dispose);

      await pumpScreen(tester, c);
      await tester.pumpAndSettle();

      expect(find.byType(OrganizationPicker), findsNothing);
      expect(onboarding.requests.single.body, isEmpty);
    });

    testWidgets('list error offers retry and then proceeds', (tester) async {
      var fail = true;
      final uam = FakeAdapter(
        (_) => fail ? (503, {'message': 'down'}) : (200, _orgs([_acme, _beta])),
      );
      final onboarding = FakeAdapter((_) => _stored('n1', 'UNDER_REVIEW'));
      final c = _container(uam: uam, onboarding: onboarding);
      addTearDown(c.dispose);

      await pumpScreen(tester, c);
      await tester.pumpAndSettle();
      expect(find.text("Couldn't load organizations"), findsOneWidget);
      expect(onboarding.requests, isEmpty);

      fail = false;
      await tester.tap(find.text('Try again'));
      await tester.pumpAndSettle();

      expect(find.byType(OrganizationPicker), findsOneWidget);
    });

    testWidgets('server says code required: shows the picker', (tester) async {
      var listCalls = 0;
      final uam = FakeAdapter((_) {
        listCalls++;
        // The first read looks empty (stale); the reload shows the real list.
        return (200, _orgs(listCalls == 1 ? [] : [_acme, _beta]));
      });
      final onboarding = FakeAdapter(
        (_) => (
          400,
          {
            'status': false,
            'message': 'organizationCode is required: pick one',
          },
        ),
      );
      final c = _container(uam: uam, onboarding: onboarding);
      addTearDown(c.dispose);

      await pumpScreen(tester, c);
      await tester.pumpAndSettle();

      expect(find.byType(OrganizationPicker), findsOneWidget);
      expect(
        find.text('organizationCode is required: pick one'),
        findsOneWidget,
      );
    });

    testWidgets('a stored submission skips the organization step', (
      tester,
    ) async {
      final uam = FakeAdapter((_) => (200, _orgs([_acme, _beta])));
      final c = _container(
        uam: uam,
        onboarding: FakeAdapter((_) => _stored('old', 'UNDER_REVIEW')),
        storage: FakeSecureStorage()..pendingSubmissionId = 'old',
      );
      addTearDown(c.dispose);

      await pumpScreen(tester, c);
      await tester.pumpAndSettle();

      expect(uam.requests, isEmpty);
      expect(find.text('Application received'), findsOneWidget);
    });
  });
}
