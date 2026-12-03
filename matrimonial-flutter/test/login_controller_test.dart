import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/notifications/fcm_token_service.dart';
import 'package:pasupu_kunkuma_matrimony/core/storage/secure_storage.dart';
import 'package:pasupu_kunkuma_matrimony/features/auth/data/auth_repository.dart';
import 'package:pasupu_kunkuma_matrimony/features/auth/data/google_credential_service.dart';
import 'package:pasupu_kunkuma_matrimony/features/auth/domain/auth_models.dart';
import 'package:pasupu_kunkuma_matrimony/features/auth/providers/auth_session_provider.dart';
import 'package:pasupu_kunkuma_matrimony/features/auth/providers/login_controller.dart';

import 'support/fake_http.dart';

class _NoopFcm implements FcmTokenService {
  @override
  Future<void> registerToken() async {}

  @override
  Future<void> unregisterToken() async {}

  @override
  dynamic noSuchMethod(Invocation invocation) => null;
}

class _FakeGoogle implements GoogleCredentialService {
  _FakeGoogle({this.failure});

  final GoogleSignInFailure? failure;
  int calls = 0;
  bool signedOut = false;

  @override
  Future<String> obtainFirebaseIdToken() async {
    calls++;
    if (failure != null) throw GoogleSignInException(failure!);
    return 'firebase-token';
  }

  @override
  Future<void> signOut() async => signedOut = true;
}

Map<String, Object?> _ok(Object? payload) => {
  'success': true,
  'responseObject': payload,
};

void main() {
  late FakeSecureStorage storage;

  ProviderContainer containerFor(
    FakeAdapter adapter, {
    GoogleCredentialService? google,
  }) {
    final container = ProviderContainer(
      overrides: [
        secureStorageProvider.overrideWithValue(storage),
        authRepositoryProvider.overrideWithValue(
          AuthRepository(fakeDio(adapter)),
        ),
        fcmTokenServiceProvider.overrideWithValue(_NoopFcm()),
        googleCredentialServiceProvider.overrideWithValue(
          google ?? _FakeGoogle(),
        ),
      ],
    );
    addTearDown(container.dispose);
    // The controller is autoDispose; screens watch it, so tests must too.
    container.listen(loginControllerProvider, (_, _) {});
    return container;
  }

  setUp(() => storage = FakeSecureStorage());

  test(
    'verifying the OTP stores both tokens and signs the session in',
    () async {
      storage.pendingSubmissionId = 'stale';
      final container = containerFor(
        FakeAdapter(
          (_) => (200, _ok({'token': 'jwt', 'refreshToken': 'refresh'})),
        ),
      );
      await container.read(authSessionProvider.future);

      final ok = await container
          .read(loginControllerProvider.notifier)
          .verifyOtp(
            channel: SignInChannel.phone,
            destination: '9876543210',
            otp: '123456',
          );

      expect(ok, isTrue);
      expect(storage.token, 'jwt');
      expect(storage.refreshToken, 'refresh');
      expect(storage.pendingSubmissionId, isNull);
      expect(container.read(authSessionProvider).value, isTrue);
    },
  );

  test('an MFA challenge asks for the code instead of failing', () async {
    final container = containerFor(
      FakeAdapter((_) => (200, _ok({'mfaRequired': true}))),
    );
    await container.read(authSessionProvider.future);

    final ok = await container
        .read(loginControllerProvider.notifier)
        .verifyOtp(
          channel: SignInChannel.phone,
          destination: '9876543210',
          otp: '123456',
        );

    final state = container.read(loginControllerProvider);
    expect(ok, isFalse);
    expect(state.needsTotp, isTrue);
    expect(state.errorMessage, isNull);
    expect(storage.token, isNull);
  });

  test('a refused OTP shows the server message and stores nothing', () async {
    final container = containerFor(
      FakeAdapter((_) => (400, {'success': false, 'message': 'OTP incorrect'})),
    );
    await container.read(authSessionProvider.future);

    final ok = await container
        .read(loginControllerProvider.notifier)
        .verifyOtp(
          channel: SignInChannel.phone,
          destination: '9876543210',
          otp: '000000',
        );

    expect(ok, isFalse);
    expect(
      container.read(loginControllerProvider).errorMessage,
      'OTP incorrect',
    );
    expect(storage.token, isNull);
  });

  test('sendOtp keeps the masked number for the OTP screen', () async {
    final container = containerFor(
      FakeAdapter((_) => (200, _ok({'maskedPhone': '******3210'}))),
    );

    final sent = await container
        .read(loginControllerProvider.notifier)
        .sendOtp(SignInChannel.phone, '9876543210');

    expect(sent, isTrue);
    expect(
      container.read(loginControllerProvider).maskedDestination,
      '******3210',
    );
  });

  group('Google sign-in', () {
    test('stores the UAM session through the same path as OTP', () async {
      storage.pendingSubmissionId = 'stale';
      final adapter = FakeAdapter(
        (_) => (200, _ok({'token': 'jwt-g', 'refreshToken': 'refresh-g'})),
      );
      final container = containerFor(adapter);
      await container.read(authSessionProvider.future);

      final ok = await container
          .read(loginControllerProvider.notifier)
          .signInWithGoogle();

      expect(ok, isTrue);
      expect(storage.token, 'jwt-g');
      expect(storage.refreshToken, 'refresh-g');
      expect(storage.pendingSubmissionId, isNull);
      expect(container.read(authSessionProvider).value, isTrue);
      final body = adapter.requests.single.body as Map;
      expect((body['requestObject'] as Map)['idToken'], 'firebase-token');
    });

    test('cancelling the chooser is reported and never calls UAM', () async {
      final adapter = FakeAdapter((_) => (200, _ok({})));
      final container = containerFor(
        adapter,
        google: _FakeGoogle(failure: GoogleSignInFailure.cancelled),
      );

      final ok = await container
          .read(loginControllerProvider.notifier)
          .signInWithGoogle();

      expect(ok, isFalse);
      expect(
        container.read(loginControllerProvider).googleFailure,
        GoogleSignInFailure.cancelled,
      );
      expect(adapter.requests, isEmpty);
    });

    test('a UAM 403 becomes noAccess', () async {
      final container = containerFor(
        FakeAdapter((_) => (403, {'success': false, 'message': 'no access'})),
      );

      await container.read(loginControllerProvider.notifier).signInWithGoogle();

      final state = container.read(loginControllerProvider);
      expect(state.googleFailure, GoogleSignInFailure.noAccess);
      expect(state.googleLoading, isFalse);
      expect(storage.token, isNull);
    });

    test('another UAM error becomes failed', () async {
      final container = containerFor(
        FakeAdapter((_) => (401, {'success': false, 'message': 'bad token'})),
      );

      await container.read(loginControllerProvider.notifier).signInWithGoogle();

      expect(
        container.read(loginControllerProvider).googleFailure,
        GoogleSignInFailure.failed,
      );
    });

    test(
      'MFA keeps the token, then completes with the authenticator code',
      () async {
        final adapter = FakeAdapter(
          (request) => (
            200,
            _ok(
              ((request.body as Map)['requestObject'] as Map).containsKey(
                    'totpCode',
                  )
                  ? {'token': 'jwt-g', 'refreshToken': 'r'}
                  : {'mfaRequired': true},
            ),
          ),
        );
        final google = _FakeGoogle();
        final container = containerFor(adapter, google: google);
        await container.read(authSessionProvider.future);
        final controller = container.read(loginControllerProvider.notifier);

        final first = await controller.signInWithGoogle();
        expect(first, isFalse);
        expect(
          container.read(loginControllerProvider).googleMfaPending,
          isTrue,
        );
        expect(storage.token, isNull);

        final second = await controller.submitGoogleTotp('654321');
        expect(second, isTrue);
        expect(storage.token, 'jwt-g');
        // The Google chooser is not shown a second time.
        expect(google.calls, 1);
        final body = adapter.requests.last.body as Map;
        expect((body['requestObject'] as Map)['idToken'], 'firebase-token');
        expect((body['requestObject'] as Map)['totpCode'], '654321');
      },
    );
  });
}
