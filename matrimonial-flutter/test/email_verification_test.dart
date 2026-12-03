import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/config/app_config.dart';
import 'package:pasupu_kunkuma_matrimony/core/network/api_exception.dart';
import 'package:pasupu_kunkuma_matrimony/core/network/dio_client.dart';
import 'package:pasupu_kunkuma_matrimony/core/theme/app_theme.dart';
import 'package:pasupu_kunkuma_matrimony/features/onboarding/data/email_verification_repository.dart';
import 'package:pasupu_kunkuma_matrimony/features/onboarding/data/onboarding_repository.dart';
import 'package:pasupu_kunkuma_matrimony/features/onboarding/domain/onboarding_models.dart';
import 'package:pasupu_kunkuma_matrimony/features/onboarding/presentation/widgets/email_verification_sheet.dart';
import 'package:pasupu_kunkuma_matrimony/features/onboarding/providers/registration_controller.dart';
import 'package:pasupu_kunkuma_matrimony/l10n/generated/app_localizations.dart';

import 'support/fake_http.dart';

Map<String, Object?> _uam(
  Object? payload, {
  bool success = true,
  String? message,
}) => {
  'success': success,
  'message': message ?? (success ? 'Success' : 'Failed'),
  'responseObject': payload,
};

/// The resend countdown keeps scheduling frames, so pumpAndSettle would never return.
Future<void> settle(WidgetTester tester) async {
  await tester.pump();
  await tester.pump(const Duration(milliseconds: 300));
}

void main() {
  group('EmailVerificationRepository', () {
    test(
      'asks UAM to email a code for this application and returns the wait',
      () async {
        final adapter = FakeAdapter(
          (request) => (200, _uam({'resendAfterSeconds': 45})),
        );
        final repository = EmailVerificationRepository(fakeDio(adapter));

        final wait = await repository.sendCode('  asha@example.com ');

        expect(wait, 45);
        final request = adapter.requests.single;
        expect(request.method, 'POST');
        expect(request.path, '/identity/auth/self-register/send-otp');
        final body = (request.body as Map)['requestObject'] as Map;
        expect(body['email'], 'asha@example.com');
        expect(body['applicationCode'], AppConfig.applicationCode);
      },
    );

    test('a send answer without a wait is fine', () async {
      final repository = EmailVerificationRepository(
        fakeDio(FakeAdapter((request) => (200, _uam(null)))),
      );
      expect(await repository.sendCode('a@b.co'), isNull);
    });

    test('returns the token for a correct code', () async {
      final adapter = FakeAdapter(
        (request) => (200, _uam({'verificationToken': 'tok-1'})),
      );
      final repository = EmailVerificationRepository(fakeDio(adapter));

      expect(await repository.verifyCode('a@b.co', ' 123456 '), 'tok-1');

      final request = adapter.requests.single;
      expect(request.path, '/identity/auth/self-register/verify-otp');
      final body = (request.body as Map)['requestObject'] as Map;
      expect(body['otp'], '123456');
    });

    test('a refused code fails with the server message, not a token', () async {
      final repository = EmailVerificationRepository(
        fakeDio(
          FakeAdapter(
            (request) =>
                (200, _uam(null, success: false, message: 'Code expired')),
          ),
        ),
      );

      await expectLater(
        repository.verifyCode('a@b.co', '000000'),
        throwsA(
          isA<ApiException>()
              .having((e) => e.message, 'message', 'Code expired')
              .having(
                (e) => e.errorCode,
                'code',
                EmailVerificationRepository.invalidCodeErrorCode,
              ),
        ),
      );
    });

    test('an HTTP failure surfaces as an ApiException', () async {
      final repository = EmailVerificationRepository(
        fakeDio(
          FakeAdapter(
            (request) =>
                (400, {'message': 'Bad code', 'errorCode': 'OTP_INVALID'}),
          ),
        ),
      );
      await expectLater(
        repository.verifyCode('a@b.co', '111111'),
        throwsA(isA<ApiException>()),
      );
    });
  });

  group('RegistrationController email verification', () {
    ProviderContainer container(FakeAdapter adapter) {
      final c = ProviderContainer(
        overrides: [
          onboardingRepositoryProvider.overrideWithValue(
            OnboardingRepository(fakeDio(adapter)),
          ),
        ],
      );
      addTearDown(c.dispose);
      // The controller is auto-disposed; keep it alive while a call is awaited.
      c.listen(registrationControllerProvider, (_, _) {});
      return c;
    }

    test('remembers a refusal for an unverified email', () async {
      final c = container(
        FakeAdapter(
          (request) => (
            400,
            {
              'status': false,
              'message': 'Please verify your email address',
              'errorCode': 'EMAIL_NOT_VERIFIED',
            },
          ),
        ),
      );
      final notifier = c.read(registrationControllerProvider.notifier);

      final result = await notifier.resubmit('s1');

      expect(result, isNull);
      expect(c.read(registrationControllerProvider).emailNotVerified, isTrue);
      expect(
        c.read(registrationControllerProvider).errorCode,
        kEmailNotVerifiedErrorCode,
      );
    });

    test('another failure is not an unverified email', () async {
      final c = container(
        FakeAdapter((request) => (500, {'status': false, 'message': 'Boom'})),
      );
      await c.read(registrationControllerProvider.notifier).resubmit('s1');
      expect(c.read(registrationControllerProvider).emailNotVerified, isFalse);
    });

    test('submits again with the token saved as an answer first', () async {
      final adapter = FakeAdapter((request) {
        if (request.path.endsWith('/submit')) {
          return (
            200,
            {
              'status': true,
              'data': {'id': 's1', 'status': 'APPROVED'},
            },
          );
        }
        return (
          200,
          {
            'status': true,
            'data': {'id': 's1', 'status': 'IN_PROGRESS'},
          },
        );
      });
      final c = container(adapter);

      final result = await c
          .read(registrationControllerProvider.notifier)
          .submitWithEmailToken(submissionId: 's1', verificationToken: 'tok-9');

      expect(result?.status, SubmissionStatuses.approved);
      expect(adapter.requests.map((r) => '${r.method} ${r.path}'), [
        'PATCH /MATRIMONY_MEMBER/submissions/s1',
        'POST /MATRIMONY_MEMBER/submissions/s1/submit',
      ]);
      final answers = (adapter.requests.first.body as Map)['answers'] as Map;
      expect(answers['emailVerificationToken'], 'tok-9');
    });

    test('a failure while resubmitting is reported, not thrown', () async {
      final c = container(
        FakeAdapter(
          (request) =>
              (400, {'status': false, 'message': 'No', 'errorCode': 'X'}),
        ),
      );
      final result = await c
          .read(registrationControllerProvider.notifier)
          .submitWithEmailToken(submissionId: 's1', verificationToken: 't');
      expect(result, isNull);
      expect(c.read(registrationControllerProvider).errorMessage, 'No');
    });
  });

  group('EmailVerificationSheet', () {
    Widget app(
      EmailVerificationRepository repository,
      ValueChanged<String?> onResult,
    ) => ProviderScope(
      overrides: [
        emailVerificationRepositoryProvider.overrideWithValue(repository),
        uamDioProvider.overrideWithValue(
          fakeDio(FakeAdapter((r) => (200, _uam(null)))),
        ),
      ],
      child: MaterialApp(
        theme: AppTheme.light(),
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        home: Builder(
          builder: (context) => Scaffold(
            body: TextButton(
              onPressed: () async => onResult(
                await showEmailVerificationSheet(
                  context,
                  email: 'asha@example.com',
                ),
              ),
              child: const Text('open'),
            ),
          ),
        ),
      ),
    );

    testWidgets(
      'sends the code when it opens and returns the token once the code is right',
      (tester) async {
        final adapter = FakeAdapter((request) {
          if (request.path.endsWith('send-otp'))
            return (200, _uam({'resendAfterSeconds': 30}));
          return (200, _uam({'verificationToken': 'tok-7'}));
        });
        String? token;
        await tester.pumpWidget(
          app(EmailVerificationRepository(fakeDio(adapter)), (t) => token = t),
        );

        await tester.tap(find.text('open'));
        await settle(tester);

        expect(adapter.requests.first.path, endsWith('send-otp'));
        expect(find.text('Verify your email'), findsOneWidget);
        expect(find.textContaining('asha@example.com'), findsOneWidget);
        expect(find.textContaining('Resend OTP in'), findsOneWidget);

        await tester.enterText(find.byType(EditableText), '123456');
        await settle(tester);

        expect(adapter.requests.last.path, endsWith('verify-otp'));
        expect(token, 'tok-7');
      },
    );

    testWidgets('shows the server message for a wrong code and stays open', (
      tester,
    ) async {
      final adapter = FakeAdapter((request) {
        if (request.path.endsWith('send-otp')) return (200, _uam(null));
        return (200, _uam(null, success: false, message: 'Wrong code'));
      });
      String? token = 'unset';
      await tester.pumpWidget(
        app(EmailVerificationRepository(fakeDio(adapter)), (t) => token = t),
      );
      await tester.tap(find.text('open'));
      await settle(tester);

      await tester.enterText(find.byType(EditableText), '000000');
      await settle(tester);

      expect(find.text('Wrong code'), findsOneWidget);
      expect(token, 'unset');
      expect(find.text('Verify your email'), findsOneWidget);
    });

    testWidgets('asks for all six digits before checking', (tester) async {
      final adapter = FakeAdapter((request) => (200, _uam(null)));
      await tester.pumpWidget(
        app(EmailVerificationRepository(fakeDio(adapter)), (_) {}),
      );
      await tester.tap(find.text('open'));
      await settle(tester);

      await tester.enterText(find.byType(EditableText), '123');
      await tester.tap(find.text('Verify & Continue'));
      await settle(tester);

      expect(find.text('Enter the 6-digit code'), findsOneWidget);
      expect(
        adapter.requests.where((r) => r.path.endsWith('verify-otp')),
        isEmpty,
      );
    });
  });
}
