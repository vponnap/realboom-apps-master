import 'dart:typed_data';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/network/api_exception.dart';
import 'package:pasupu_kunkuma_matrimony/core/storage/secure_storage.dart';
import 'package:pasupu_kunkuma_matrimony/features/onboarding/data/onboarding_repository.dart';
import 'package:pasupu_kunkuma_matrimony/features/onboarding/domain/onboarding_models.dart';
import 'package:pasupu_kunkuma_matrimony/features/onboarding/providers/registration_controller.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/domain/profile.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/domain/profile_enums.dart';

import 'support/fake_http.dart';

Map<String, Object?> _data(Object? data) => {'status': true, 'data': data};

ApplicantAnswers _answers() => ApplicantAnswers(
  mobile: '9876543210',
  email: ' asha@example.com ',
  referralCode: 'abc123',
  profile: ProfileInput(
    fullName: 'Asha Rao',
    gender: Gender.female,
    dateOfBirth: DateTime(1996, 5, 20),
    maritalStatus: MaritalStatus.neverMarried,
    heightCm: 160,
    diet: Diet.vegetarian,
  ),
);

void main() {
  group('ApplicantAnswers', () {
    test('uses the onboarding form field keys and +91 mobile', () {
      final json = _answers().toAnswers();

      expect(json['mobile'], '+919876543210');
      expect(json['email'], 'asha@example.com');
      expect(json['referralCode'], 'ABC123');
      expect(json['acceptTerms'], true);
      expect(json['fullName'], 'Asha Rao');
      expect(json['gender'], 'FEMALE');
      expect(json['dateOfBirth'], '1996-05-20');
      expect(json['maritalStatus'], 'NEVER_MARRIED');
      expect(json['heightCm'], 160);
      expect(json['diet'], 'VEGETARIAN');
    });

    test('leaves unanswered optional fields out', () {
      final json = _answers().toAnswers();

      expect(json.containsKey('community'), isFalse);
      expect(json.containsKey('aboutMe'), isFalse);
    });

    test('omits a blank referral code', () {
      final json = ApplicantAnswers(
        mobile: '9876543210',
        email: 'a@b.co',
        referralCode: '  ',
        profile: _answers().profile,
      ).toAnswers();

      expect(json.containsKey('referralCode'), isFalse);
    });
  });

  group('OnboardingRepository.submitApplication', () {
    test('saves answers, uploads the selfie, then submits', () async {
      final adapter = FakeAdapter((request) {
        if (request.path.endsWith('/documents')) {
          return (201, _data({'documentId': 'doc-1'}));
        }
        if (request.path.endsWith('/submit')) {
          return (200, _data({'id': 's1', 'status': 'APPROVED'}));
        }
        return (200, _data({'id': 's1', 'status': 'IN_PROGRESS'}));
      });
      final repository = OnboardingRepository(fakeDio(adapter));

      final result = await repository.submitApplication(
        submissionId: 's1',
        answers: _answers(),
        selfie: Uint8List.fromList([1, 2, 3]),
      );

      expect(result.status, SubmissionStatuses.approved);
      expect(adapter.requests.map((r) => '${r.method} ${r.path}'), [
        'PATCH /MATRIMONY_MEMBER/submissions/s1',
        'POST /MATRIMONY_MEMBER/submissions/s1/documents',
        'POST /MATRIMONY_MEMBER/submissions/s1/submit',
      ]);
      final patch = adapter.requests.first.body as Map;
      expect((patch['answers'] as Map)['mobile'], '+919876543210');
      // Anonymous applicant: no Bearer header is ever attached.
      expect(
        adapter.requests.any((r) => r.headers.containsKey('Authorization')),
        isFalse,
      );
    });

    test('stops at the first failing call', () async {
      final adapter = FakeAdapter(
        (request) => request.path.endsWith('/documents')
            ? (400, {'status': false, 'message': 'Unsupported file'})
            : (200, _data({'id': 's1', 'status': 'IN_PROGRESS'})),
      );

      await expectLater(
        OnboardingRepository(fakeDio(adapter)).submitApplication(
          submissionId: 's1',
          answers: _answers(),
          selfie: Uint8List(1),
        ),
        throwsA(
          isA<ApiException>().having(
            (e) => e.message,
            'message',
            'Unsupported file',
          ),
        ),
      );
      expect(adapter.requests.any((r) => r.path.endsWith('/submit')), isFalse);
    });
  });

  group('RegistrationController.resumeOrStart', () {
    ProviderContainer containerFor(
      FakeAdapter adapter,
      FakeSecureStorage storage,
    ) {
      return ProviderContainer(
        overrides: [
          secureStorageProvider.overrideWithValue(storage),
          onboardingRepositoryProvider.overrideWithValue(
            OnboardingRepository(fakeDio(adapter)),
          ),
        ],
      );
    }

    test('creates and remembers a submission when none is stored', () async {
      final storage = FakeSecureStorage();
      final adapter = FakeAdapter(
        (_) => (201, _data({'id': 'new-1', 'status': 'IN_PROGRESS'})),
      );
      final container = containerFor(adapter, storage);
      addTearDown(container.dispose);

      final submission = await container
          .read(registrationControllerProvider.notifier)
          .resumeOrStart();

      expect(submission!.id, 'new-1');
      expect(storage.pendingSubmissionId, 'new-1');
      expect(adapter.requests.single.method, 'POST');
    });

    test('resumes the stored submission', () async {
      final storage = FakeSecureStorage()..pendingSubmissionId = 'old-1';
      final adapter = FakeAdapter(
        (_) => (200, _data({'id': 'old-1', 'status': 'UNDER_REVIEW'})),
      );
      final container = containerFor(adapter, storage);
      addTearDown(container.dispose);

      final submission = await container
          .read(registrationControllerProvider.notifier)
          .resumeOrStart();

      expect(submission!.status, SubmissionStatuses.underReview);
      expect(adapter.requests.single.path, endsWith('/submissions/old-1'));
    });

    test('drops a stored id the server no longer knows', () async {
      final storage = FakeSecureStorage()..pendingSubmissionId = 'gone';
      final adapter = FakeAdapter(
        (request) => request.method == 'GET'
            ? (404, {'status': false, 'message': 'not found'})
            : (201, _data({'id': 'fresh', 'status': 'IN_PROGRESS'})),
      );
      final container = containerFor(adapter, storage);
      addTearDown(container.dispose);

      final submission = await container
          .read(registrationControllerProvider.notifier)
          .resumeOrStart();

      expect(submission!.id, 'fresh');
      expect(storage.pendingSubmissionId, 'fresh');
    });

    test(
      'keeps the stored id and reports an error when the server fails',
      () async {
        final storage = FakeSecureStorage()..pendingSubmissionId = 'keep';
        final adapter = FakeAdapter((_) => (503, {'message': 'down'}));
        final container = containerFor(adapter, storage);
        addTearDown(container.dispose);
        // AutoDispose: the register screen watches it, so the test must too.
        container.listen(registrationControllerProvider, (_, _) {});

        final submission = await container
            .read(registrationControllerProvider.notifier)
            .resumeOrStart();

        expect(submission, isNull);
        expect(storage.pendingSubmissionId, 'keep');
        expect(
          container.read(registrationControllerProvider).errorMessage,
          'down',
        );
      },
    );
  });
}
